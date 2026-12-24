package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class Town {

    private static final int PLAZA_MARGIN = 3;
    private static final int STALL = 5;
    private static final int STALL_GAP = 2;
    private static final int FROM_HALL = 4;
    private static final int FROM_AVENUE = 6;

    public record Place(String quarter, BlockPos door, List<Stop> homes, Map<String, List<Stop>> work, List<Stop> visit, @Nullable Stop yardStop) {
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
        this.places = places.stream().sorted(Comparator.comparingDouble(p -> distance(square, p.door()))).toList();
        this.stalls = stalls;
        this.market = new HashMap<>(standIns);
        for (Stall stall : stalls) {
            streets.set(stall.box(), false);
            market.put(stall.job(), stall.stand());
        }
        for (int x = square.minX() + PLAZA_MARGIN; x + 2 <= square.maxX() - PLAZA_MARGIN; x += 5) {
            for (int z = square.minZ() + PLAZA_MARGIN; z <= square.maxZ() - PLAZA_MARGIN; z += 3) {
                if (streets.isOpen(x, z) && streets.isOpen(x + 1, z) && streets.isOpen(x + 2, z)) {
                    plaza.add(new Stop(new BlockPos(x, square.minY() + 1, z), null, Direction.EAST));
                    plaza.add(new Stop(new BlockPos(x + 2, square.minY() + 1, z), null, Direction.WEST));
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
        List<StructurePiece> built = pieces.stream().filter(p -> p instanceof KingdomRoadPiece || p instanceof KingdomBuildingPiece).toList();
        BoundingBox square = null;
        List<Place> places = new ArrayList<>();
        List<Stall> planned = new ArrayList<>();
        for (StructurePiece piece : built) {
            if (piece instanceof KingdomRoadPiece road && road.kind() == KingdomLayout.RoadKind.PLAZA) {
                square = road.getBoundingBox();
            } else if (piece instanceof KingdomBuildingPiece building) {
                FolkTheme.Site site = theme.sites().get(ResourceLocation.parse(building.templateName()));
                if (site != null) {
                    places.add(place(building, site));
                    BlockPos door = building.toWorld(site.door());
                    site.benches().forEach((job, bench) -> planned.add(new Stall(job, bench.template(),
                            BoundingBox.fromCorners(building.toWorld(bench.from()), building.toWorld(bench.to())), building.getRotation(),
                            stops(building, door, List.of(bench.stand())).getFirst(), true)));
                }
            }
        }
        if (square == null) {
            return null;
        }
        Streets streets = Streets.of(built, StructurePiece.createBoundingBox(built.stream()), square.minY() + 1);
        List<Stall> stalls = new ArrayList<>();
        Map<String, Stop> standIns = new HashMap<>();
        planned.addAll(planStalls(built, streets, square, theme));
        for (Stall stall : planned) {
            laid.getOrDefault(stall.job(), Optional.empty()).ifPresentOrElse(
                    pos -> standIns.put(stall.job(), new Stop(pos, stall.indoors() ? stall.stand().door() : null, stall.stand().facing())), () -> stalls.add(stall));
        }
        Town town = new Town(streets, square, places, stalls, standIns);
        return town.plaza.isEmpty() ? null : town;
    }

    private static List<Stall> planStalls(List<StructurePiece> built, Streets streets, BoundingBox square, FolkTheme theme) {
        if (theme.market().isEmpty()) {
            return List.of();
        }
        BoundingBox hall = null;
        BlockPos near = square.getCenter();
        for (StructurePiece piece : built) {
            if (piece instanceof KingdomBuildingPiece building) {
                BlockPos middle = building.getBoundingBox().getCenter();
                if (square.isInside(middle.atY(square.minY()))) {
                    hall = building.getBoundingBox();
                } else if (building.templateName().equals(theme.market().get().near().toString())) {
                    near = middle;
                }
            }
        }
        return hall == null ? List.of() : planStalls(streets, hall, square.minY() + 1, near, theme.market().get(), theme.jobs());
    }

    public static List<Stall> planStalls(Streets streets, BoundingBox hall, int y, BlockPos near, FolkTheme.Market market, List<FolkTheme.Job> jobs) {
        boolean alongX = hall.getXSpan() > hall.getZSpan();
        BlockPos middle = hall.getCenter().atY(y);
        Direction east = near.getX() < middle.getX() ? Direction.WEST : Direction.EAST;
        Direction south = near.getZ() < middle.getZ() ? Direction.NORTH : Direction.SOUTH;
        Direction front = alongX ? south : east;
        Direction row = alongX ? east : south;
        Rotation rotation = Arrays.stream(Rotation.values()).filter(r -> r.rotate(Direction.SOUTH) == front).findFirst().orElseThrow();
        BlockPos first = middle.relative(front, Math.min(hall.getXSpan(), hall.getZSpan()) / 2 + FROM_HALL + 1 + STALL / 2)
                .relative(row, FROM_AVENUE + STALL / 2);
        List<Stall> stalls = new ArrayList<>();
        for (FolkTheme.Job job : jobs) {
            ResourceLocation template = market.stalls().get(job.id());
            if (template == null) {
                continue;
            }
            BlockPos at = first.relative(row, stalls.size() * (STALL + STALL_GAP));
            BoundingBox box = new BoundingBox(at).inflatedBy(STALL / 2).moved(0, STALL / 2, 0);
            if (streets.allOpen(box.inflatedBy(1))) {
                stalls.add(new Stall(job.id(), template, box, rotation,
                        new Stop(inStall(box, rotation, market.stand().pos()), inStall(box, rotation, market.door()), rotation.rotate(market.stand().facing())), false));
            }
        }
        return stalls;
    }

    private static BlockPos inStall(BoundingBox box, Rotation rotation, BlockPos pos) {
        BoundingBox turned = BoundingBox.fromCorners(BlockPos.ZERO, new BlockPos(STALL - 1, 0, STALL - 1).rotate(rotation));
        return pos.rotate(rotation).offset(box.minX() - turned.minX(), box.minY(), box.minZ() - turned.minZ());
    }

    private static Place place(KingdomBuildingPiece building, FolkTheme.Site site) {
        BlockPos door = building.toWorld(site.door());
        Map<String, List<Stop>> work = new LinkedHashMap<>();
        site.work().forEach((job, spots) -> work.put(job, stops(building, door, spots)));
        return new Place(building.district(), door, stops(building, door, site.homes()), work, stops(building, door, site.visit()),
                building.hasYardAltar() ? yardStop(building) : null);
    }

    public static Stop yardStop(KingdomBuildingPiece building) {
        Direction front = building.getRotation().rotate(Direction.SOUTH);
        return new Stop(building.altarPos().relative(front, 2), null, front.getOpposite());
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
                if (place.yardStop() != null) {
                    quarter.add(List.of(place.yardStop()));
                }
                List<Stop> inside = place.work().getOrDefault(j, List.of());
                quarter.add(inside.isEmpty() ? List.of(new Stop(streets.nearestOpen(place.door()), null)) : inside);
            }
            return byQuarter.values().stream().map(Town::nearestNext).toList();
        });
    }

    private static List<Stop> nearestNext(List<List<Stop>> buildings) {
        List<Stop> round = new ArrayList<>(buildings.removeFirst());
        while (!buildings.isEmpty()) {
            BlockPos from = round.getLast().spot();
            List<Stop> next = buildings.stream().min(Comparator.comparingDouble(b -> b.getFirst().spot().distSqr(from))).orElseThrow();
            buildings.remove(next);
            round.addAll(next);
        }
        return round.stream().distinct().toList();
    }
}
