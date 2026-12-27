package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import com.google.common.collect.Iterables;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class Town {

    private static final int PLAZA_MARGIN = 3;
    private static final int STALL_HEIGHT = 5;

    public record Place(String quarter, BlockPos door, List<Stop> homes, Map<String, List<Stop>> work, List<Stop> visit) {
    }

    public record Stall(String job, ResourceLocation template, BoundingBox box, Rotation rotation, Stop stand, boolean indoors) {
    }

    private final Streets streets;
    private final BoundingBox square;
    private final List<Place> places;
    private final List<Stall> stalls;
    private final Map<String, Stop> market;
    private final List<Stop> plaza = new ArrayList<>();
    private final List<Stop> errands = new ArrayList<>();
    private final Map<String, List<List<Stop>>> rounds = new HashMap<>();

    public Town(Streets streets, BoundingBox square, List<Place> places, List<Stall> stalls, Map<String, Stop> standIns) {
        this.streets = streets;
        this.square = square;
        this.places = places.stream().sorted(Comparator.comparing((Place p) -> !p.quarter().equals(KingdomLayout.LANDMARK)).thenComparingDouble(p -> distance(square, p.door()))).toList();
        this.stalls = stalls;
        this.market = new HashMap<>(standIns);
        streets.close(stalls.stream().map(Stall::box).toList());
        for (Stall stall : stalls) {
            market.put(stall.job(), stall.stand());
        }
        for (int x = square.minX() + PLAZA_MARGIN; x + 2 <= square.maxX() - PLAZA_MARGIN; x += 5) {
            for (int z = square.minZ() + PLAZA_MARGIN; z <= square.maxZ() - PLAZA_MARGIN; z += 3) {
                if (streets.isOpen(x, z) && streets.isOpen(x + 1, z) && streets.isOpen(x + 2, z)) {
                    plaza.add(new Stop(new BlockPos(x, square.minY(), z), null, Direction.EAST));
                    plaza.add(new Stop(new BlockPos(x + 2, square.minY(), z), null, Direction.WEST));
                }
            }
        }
        int most = this.places.stream().mapToInt(p -> p.visit().size()).max().orElse(0);
        for (int i = 0; i < most; i++) {
            for (Place place : this.places) {
                if (i < place.visit().size()) {
                    errands.add(place.visit().get(i));
                }
            }
        }
    }

    @Nullable
    public static Town of(List<StructurePiece> pieces, FolkTheme theme, Map<String, Optional<BlockPos>> laid) {
        KingdomCavernPiece cavern = null;
        KingdomGroundPiece centre = null;
        List<Place> places = new ArrayList<>();
        List<Stall> planned = new ArrayList<>();
        List<BoundingBox> inTheWay = new ArrayList<>();
        for (StructurePiece piece : pieces) {
            if (piece instanceof KingdomCavernPiece whole) {
                cavern = whole;
            } else if (piece instanceof KingdomGroundPiece ground && ground.square().isPresent()) {
                centre = ground;
            } else if (piece instanceof KingdomWearPiece wear) {
                wear.footprint().forEach(cell -> inTheWay.add(new BoundingBox(cell)));
            } else if (piece instanceof KingdomBuildingPiece building) {
                FolkTheme.Site site = theme.sites().get(new ResourceLocation(building.templateName()));
                if (site != null) {
                    places.add(place(building, site));
                    BlockPos door = building.toWorld(site.door());
                    site.benches().forEach((job, bench) -> planned.add(new Stall(job, bench.template(),
                            BoundingBox.fromCorners(building.toWorld(bench.from()), building.toWorld(bench.to())), building.getRotation(),
                            stops(building, door, List.of(bench.stand())).get(0), true)));
                }
            }
        }
        if (cavern == null || centre == null) {
            return null;
        }
        Streets streets = new Streets(cavern.ground(), cavern.origin());
        centre.hutPlot().ifPresent(plot -> inTheWay.add(plot.box()));
        streets.close(inTheWay);
        planned.addAll(planStalls(centre.stalls(), theme));
        List<Stall> stalls = new ArrayList<>();
        Map<String, Stop> standIns = new HashMap<>();
        for (Stall stall : planned) {
            laid.getOrDefault(stall.job(), Optional.empty()).ifPresentOrElse(
                    pos -> standIns.put(stall.job(), new Stop(pos, stall.indoors() ? stall.stand().door() : null, stall.stand().facing())), () -> stalls.add(stall));
        }
        Town town = new Town(streets, centre.square().get(), places, stalls, standIns);
        return town.plaza.isEmpty() ? null : town;
    }

    public static List<Stall> planStalls(List<KingdomGroundPiece.Place> free, FolkTheme theme) {
        List<Stall> stalls = new ArrayList<>();
        FolkTheme.Market market = theme.market().orElse(null);
        for (FolkTheme.Job job : theme.jobs()) {
            if (market == null || !market.stalls().containsKey(job.id()) || stalls.size() == free.size()) {
                continue;
            }
            KingdomGroundPiece.Place place = free.get(stalls.size());
            BoundingBox flat = place.box();
            Hut stand = new Hut(new BoundingBox(flat.minX(), flat.minY(), flat.minZ(), flat.maxX(), flat.minY() + STALL_HEIGHT - 1, flat.maxZ()), place.rotation());
            stalls.add(new Stall(job.id(), market.stalls().get(job.id()), stand.box(), stand.rotation(),
                    new Stop(stand.toWorld(market.stand().pos()), stand.toWorld(market.door()), stand.rotation().rotate(market.stand().facing())), false));
        }
        return stalls;
    }

    private static Place place(KingdomBuildingPiece building, FolkTheme.Site site) {
        BlockPos door = building.toWorld(site.door());
        Map<String, List<Stop>> work = new LinkedHashMap<>();
        site.work().forEach((job, spots) -> work.put(job, stops(building, door, spots)));
        return new Place(building.district(), door, stops(building, door, site.homes()), work, stops(building, door, site.visit()));
    }

    private static List<Stop> stops(KingdomBuildingPiece building, BlockPos door, List<FolkTheme.Spot> spots) {
        return spots.stream().map(s -> new Stop(building.toWorld(s.pos()), s.outside() ? null : door, building.getRotation().rotate(s.facing()))).toList();
    }

    private static double distance(BoundingBox box, BlockPos pos) {
        double dx = Math.max(0, Math.max(box.minX() - pos.getX(), pos.getX() - box.maxX()));
        double dz = Math.max(0, Math.max(box.minZ() - pos.getZ(), pos.getZ() - box.maxZ()));
        return dx * dx + dz * dz;
    }

    public Streets streets() {
        return streets;
    }

    public BoundingBox square() {
        return square;
    }

    public List<Place> places() {
        return places;
    }

    public List<Stall> stalls() {
        return stalls;
    }

    public List<Stop> plaza() {
        return plaza;
    }

    public List<Stop> errands() {
        return errands;
    }

    public List<Stop> work(String job) {
        if (market.containsKey(job)) {
            return List.of(market.get(job));
        }
        return places.stream().flatMap(p -> p.work().getOrDefault(job, List.of()).stream()).toList();
    }

    public List<Stop> desks(Stop home, String job) {
        return places.stream().filter(p -> p.homes().contains(home)).flatMap(p -> p.work().getOrDefault(job, List.of()).stream()).toList();
    }

    public List<List<Stop>> rounds(String job) {
        return rounds.computeIfAbsent(job, j -> {
            Map<String, List<List<Stop>>> byQuarter = new LinkedHashMap<>();
            for (Place place : places) {
                List<List<Stop>> quarter = byQuarter.computeIfAbsent(place.quarter(), q -> new ArrayList<>());
                List<Stop> inside = place.work().getOrDefault(j, List.of());
                quarter.add(inside.isEmpty() ? List.of(new Stop(streets.nearestOpen(place.door()), null)) : inside);
            }
            return byQuarter.values().stream().map(Town::nearestNext).toList();
        });
    }

    private static List<Stop> nearestNext(List<List<Stop>> buildings) {
        List<Stop> round = new ArrayList<>(buildings.remove(0));
        while (!buildings.isEmpty()) {
            BlockPos from = Iterables.getLast(round).spot();
            List<Stop> next = buildings.stream().min(Comparator.comparingDouble(b -> b.get(0).spot().distSqr(from))).orElseThrow();
            buildings.remove(next);
            round.addAll(next);
        }
        return round.stream().distinct().toList();
    }
}
