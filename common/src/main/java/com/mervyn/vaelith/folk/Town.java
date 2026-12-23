package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Town {

    private static final int PLAZA_MARGIN = 3;

    public record Place(String quarter, BlockPos door, List<Stop> homes, Map<String, List<Stop>> work, List<Stop> visit, @Nullable BlockPos yardAltar) {
    }

    private final Streets streets;
    private final BoundingBox square;
    private final List<Place> places;
    private final List<Stop> plaza = new ArrayList<>();
    private final List<Stop> errands = new ArrayList<>();
    private final Map<String, List<List<Stop>>> rounds = new HashMap<>();

    public Town(Streets streets, BoundingBox square, List<Place> places) {
        this.streets = streets;
        this.square = square;
        this.places = places.stream().sorted(Comparator.comparingDouble(p -> distance(square, p.door()))).toList();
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
    public static Town of(List<StructurePiece> pieces, FolkTheme theme) {
        List<StructurePiece> built = pieces.stream().filter(p -> p instanceof KingdomRoadPiece || p instanceof KingdomBuildingPiece).toList();
        BoundingBox square = null;
        List<Place> places = new ArrayList<>();
        for (StructurePiece piece : built) {
            if (piece instanceof KingdomRoadPiece road && road.kind() == KingdomLayout.RoadKind.PLAZA) {
                square = road.getBoundingBox();
            } else if (piece instanceof KingdomBuildingPiece building) {
                FolkTheme.Site site = theme.sites().get(ResourceLocation.parse(building.templateName()));
                if (site != null) {
                    places.add(place(building, site));
                }
            }
        }
        if (square == null) {
            return null;
        }
        Streets streets = Streets.of(built, StructurePiece.createBoundingBox(built.stream()), square.minY() + 1);
        Town town = new Town(streets, square, places);
        return town.plaza.isEmpty() ? null : town;
    }

    private static Place place(KingdomBuildingPiece building, FolkTheme.Site site) {
        BlockPos door = building.toWorld(site.door());
        Map<String, List<Stop>> work = new LinkedHashMap<>();
        site.work().forEach((job, spots) -> work.put(job, stops(building, door, spots)));
        return new Place(building.district(), door, stops(building, door, site.homes()), work, stops(building, door, site.visit()),
                building.hasYardAltar() ? building.altarPos() : null);
    }

    private static List<Stop> stops(KingdomBuildingPiece building, BlockPos door, List<FolkTheme.Spot> spots) {
        return spots.stream().map(s -> new Stop(building.toWorld(s.pos()), door, building.getRotation().rotate(s.facing()))).toList();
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

    public List<Stop> plaza() {
        return plaza;
    }

    public List<Stop> errands() {
        return errands;
    }

    public List<Stop> work(String job) {
        return places.stream().flatMap(p -> p.work().getOrDefault(job, List.of()).stream()).toList();
    }

    public List<List<Stop>> rounds(String job) {
        return rounds.computeIfAbsent(job, j -> {
            Map<String, Set<Stop>> byQuarter = new LinkedHashMap<>();
            for (Place place : places) {
                Set<Stop> round = byQuarter.computeIfAbsent(place.quarter(), q -> new LinkedHashSet<>());
                if (place.yardAltar() != null) {
                    round.add(new Stop(streets.nearestOpen(place.yardAltar()), null));
                }
                List<Stop> inside = place.work().getOrDefault(j, List.of());
                if (inside.isEmpty()) {
                    round.add(new Stop(streets.nearestOpen(place.door()), null));
                }
                round.addAll(inside);
            }
            return byQuarter.values().stream().map(List::copyOf).toList();
        });
    }
}
