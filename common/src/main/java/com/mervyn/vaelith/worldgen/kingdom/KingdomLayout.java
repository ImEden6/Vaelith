package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.vehicle.Boat;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public record KingdomLayout(
        KingdomCavern cavern,
        KingdomGround ground,
        Optional<Integer> waterLevel,
        Lot landmark,
        List<District> districts,
        List<Lot> lots,
        List<Fixture> fixtures,
        List<Wall> walls,
        List<Fire> brackets,
        List<Lamp> lamps,
        List<Point> trees,
        List<Statue> statues,
        List<Point> crowns,
        Market market,
        HutPlot hutPlot,
        Portal portal,
        List<Point> doors
) {

    public static final String LANDMARK = "landmark";

    private static final Codec<Integer> TURNS = Codec.intRange(0, 3);

    public enum Side implements StringRepresentable {
        LEFT, RIGHT;

        public static final Codec<Side> CODEC = StringRepresentable.fromEnum(Side::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Point(int x, int z) {

        public static final Codec<Point> CODEC = ints(2).xmap(at -> new Point(at.get(0), at.get(1)), at -> List.of(at.x, at.z));

        public Point turned(int turns) {
            return switch (turns & 3) {
                case 1 -> new Point(-z, x);
                case 2 -> new Point(-x, -z);
                case 3 -> new Point(z, -x);
                default -> this;
            };
        }

        public Point step(int side, int far) {
            return switch (side & 3) {
                case 1 -> new Point(x - far, z);
                case 2 -> new Point(x, z - far);
                case 3 -> new Point(x + far, z);
                default -> new Point(x, z + far);
            };
        }
    }

    public record Rect(int minX, int minZ, int maxX, int maxZ) {

        public static final Codec<Rect> CODEC = ints(4).xmap(at -> new Rect(at.get(0), at.get(1), at.get(2), at.get(3)), at -> List.of(at.minX, at.minZ, at.maxX, at.maxZ));

        public static Rect centered(int cx, int cz, int sizeX, int sizeZ) {
            int x0 = cx - sizeX / 2;
            int z0 = cz - sizeZ / 2;
            return new Rect(x0, z0, x0 + sizeX - 1, z0 + sizeZ - 1);
        }

        public static Rect between(Point a, Point b) {
            return new Rect(Math.min(a.x, b.x), Math.min(a.z, b.z), Math.max(a.x, b.x), Math.max(a.z, b.z));
        }

        public int sizeX() {
            return maxX - minX + 1;
        }

        public int sizeZ() {
            return maxZ - minZ + 1;
        }

        public Point middle() {
            return new Point(Math.floorDiv(minX + maxX, 2), Math.floorDiv(minZ + maxZ, 2));
        }

        public boolean intersects(Rect o) {
            return minX <= o.maxX && maxX >= o.minX && minZ <= o.maxZ && maxZ >= o.minZ;
        }

        public boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }

        public Stream<Point> cells() {
            return IntStream.rangeClosed(minX, maxX).boxed().flatMap(x -> IntStream.rangeClosed(minZ, maxZ).mapToObj(z -> new Point(x, z)));
        }

        public Rect inflate(int by) {
            return new Rect(minX - by, minZ - by, maxX + by, maxZ + by);
        }

        public Rect turned(int turns) {
            return between(new Point(minX, minZ).turned(turns), new Point(maxX, maxZ).turned(turns));
        }

        @Override
        public String toString() {
            return "[" + minX + "," + minZ + " .. " + maxX + "," + maxZ + "]";
        }
    }

    public record District(int index, String name) {

        public String label() {
            return name + "#" + index;
        }
    }

    public record Lot(int district, ResourceLocation template, Optional<ResourceLocation> palette, Rect rect, int turns, int level, Set<Side> flanks) {

        public Point inWorld(int x, int z) {
            int farX = rect.maxX - rect.minX;
            int farZ = rect.maxZ - rect.minZ;
            Point at = switch (turns & 3) {
                case 1 -> new Point(farX - z, x);
                case 2 -> new Point(farX - x, farZ - z);
                case 3 -> new Point(z, farZ - x);
                default -> new Point(x, z);
            };
            return new Point(rect.minX + at.x, rect.minZ + at.z);
        }

        Lot painted(ResourceLocation palette) {
            return new Lot(district, template, Optional.of(palette), rect, turns, level, flanks);
        }

        Lot turned(int by) {
            return new Lot(district, template, palette, rect.turned(by), turns + by & 3, level, flanks);
        }
    }

    public record Fixture(int district, ResourceLocation template, Rect rect, int turns, int level, boolean lit, Optional<Landing> landing) {

        public Fixture(int district, ResourceLocation template, Rect rect, int turns, int level, boolean lit) {
            this(district, template, rect, turns, level, lit, Optional.empty());
        }

        Fixture turned(int by) {
            return new Fixture(district, template, rect.turned(by), turns + by & 3, level, lit, landing);
        }

        Rect mouth() {
            return CityBuilder.shifted(CityBuilder.edge(rect, turns + 2 & 3), turns + 2, 1);
        }
    }

    public record Landing(ResourceLocation whole, int deep, Optional<BoatSpot> boat) {

        public static final Codec<Landing> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("whole").forGetter(Landing::whole),
                Codec.INT.fieldOf("deep").forGetter(Landing::deep),
                StrictCodecs.optional(BoatSpot.CODEC, "boat").forGetter(Landing::boat)
        ).apply(i, Landing::new));
    }

    public record BoatSpot(BlockPos at, Direction facing, Boat.Type wood) {

        public static final Codec<BoatSpot> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("at").forGetter(BoatSpot::at),
                StrictCodecs.optional(Direction.CODEC, "facing", Direction.SOUTH).forGetter(BoatSpot::facing),
                Mooring.WOOD.fieldOf("wood").forGetter(BoatSpot::wood)
        ).apply(i, BoatSpot::new));
    }

    public record Fire(Point at, int y, int side, boolean lit) {

        public static final Codec<Fire> CODEC = RecordCodecBuilder.create(i -> i.group(
                Point.CODEC.fieldOf("at").forGetter(Fire::at),
                Codec.INT.fieldOf("y").forGetter(Fire::y),
                TURNS.fieldOf("side").forGetter(Fire::side),
                Codec.BOOL.fieldOf("lit").forGetter(Fire::lit)
        ).apply(i, Fire::new));

        Fire turned(int by) {
            return new Fire(at.turned(by), y, side + by & 3, lit);
        }
    }

    public record Buttress(Point at, int side) {

        public static final Codec<Buttress> CODEC = RecordCodecBuilder.create(i -> i.group(
                Point.CODEC.fieldOf("at").forGetter(Buttress::at),
                TURNS.fieldOf("side").forGetter(Buttress::side)
        ).apply(i, Buttress::new));

        Buttress turned(int by) {
            return new Buttress(at.turned(by), side + by & 3);
        }
    }

    public record Wall(Rect rect, int level, int height, int outward, List<Buttress> buttresses, List<Fire> fires) {

        public static final Codec<Wall> CODEC = RecordCodecBuilder.create(i -> i.group(
                Rect.CODEC.fieldOf("rect").forGetter(Wall::rect),
                Codec.INT.fieldOf("level").forGetter(Wall::level),
                Codec.INT.fieldOf("height").forGetter(Wall::height),
                TURNS.fieldOf("outward").forGetter(Wall::outward),
                Buttress.CODEC.listOf().fieldOf("buttresses").forGetter(Wall::buttresses),
                Fire.CODEC.listOf().fieldOf("fires").forGetter(Wall::fires)
        ).apply(i, Wall::new));

        Wall turned(int by) {
            return new Wall(rect.turned(by), level, height, outward + by & 3,
                    buttresses.stream().map(post -> post.turned(by)).toList(), fires.stream().map(fire -> fire.turned(by)).toList());
        }
    }

    public record Lamp(Point at, int turns, boolean lit) {

        public static final Codec<Lamp> CODEC = RecordCodecBuilder.create(i -> i.group(
                Point.CODEC.fieldOf("at").forGetter(Lamp::at),
                TURNS.fieldOf("turns").forGetter(Lamp::turns),
                Codec.BOOL.fieldOf("lit").forGetter(Lamp::lit)
        ).apply(i, Lamp::new));

        Lamp turned(int by) {
            return new Lamp(at.turned(by), turns + by & 3, lit);
        }
    }

    public record Statue(Point at, int turns) {

        public static final Codec<Statue> CODEC = RecordCodecBuilder.create(i -> i.group(
                Point.CODEC.fieldOf("at").forGetter(Statue::at),
                TURNS.fieldOf("turns").forGetter(Statue::turns)
        ).apply(i, Statue::new));

        Statue turned(int by) {
            return new Statue(at.turned(by), turns + by & 3);
        }
    }

    public record Stall(Rect rect, int turns) {

        public static final Codec<Stall> CODEC = RecordCodecBuilder.create(i -> i.group(
                Rect.CODEC.fieldOf("rect").forGetter(Stall::rect),
                TURNS.fieldOf("turns").forGetter(Stall::turns)
        ).apply(i, Stall::new));

        Stall turned(int by) {
            return new Stall(rect.turned(by), turns + by & 3);
        }
    }

    public record Market(Rect square, int level, List<Stall> stalls) {

        public static final Codec<Market> CODEC = RecordCodecBuilder.create(i -> i.group(
                Rect.CODEC.fieldOf("square").forGetter(Market::square),
                Codec.INT.fieldOf("level").forGetter(Market::level),
                Stall.CODEC.listOf().fieldOf("stalls").forGetter(Market::stalls)
        ).apply(i, Market::new));

        Market turned(int by) {
            return new Market(square.turned(by), level, stalls.stream().map(stall -> stall.turned(by)).toList());
        }
    }

    public record HutPlot(int district, Rect rect, int turns, int level) {

        public static final Codec<HutPlot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("district").forGetter(HutPlot::district),
                Rect.CODEC.fieldOf("rect").forGetter(HutPlot::rect),
                TURNS.fieldOf("turns").forGetter(HutPlot::turns),
                Codec.INT.fieldOf("level").forGetter(HutPlot::level)
        ).apply(i, HutPlot::new));

        HutPlot turned(int by) {
            return new HutPlot(district, rect.turned(by), turns + by & 3, level);
        }
    }

    public record Portal(Point at, int level, int side, int tunnel) {

        public static final Codec<Portal> CODEC = RecordCodecBuilder.create(i -> i.group(
                Point.CODEC.fieldOf("at").forGetter(Portal::at),
                Codec.INT.fieldOf("level").forGetter(Portal::level),
                TURNS.fieldOf("side").forGetter(Portal::side),
                Codec.INT.fieldOf("tunnel").forGetter(Portal::tunnel)
        ).apply(i, Portal::new));

        public Point tunnelEnd() {
            return at.step(side, tunnel);
        }

        Portal turned(int by) {
            return new Portal(at.turned(by), level, side + by & 3, tunnel);
        }
    }

    private static Codec<List<Integer>> ints(int size) {
        return Codec.INT.listOf().comapFlatMap(list -> Util.fixedSize(list, size), list -> list);
    }

    public String quarter(int district) {
        return district == KingdomGround.LANDMARK ? LANDMARK : districts.get(district).label();
    }

    public int buildingCount() {
        return 1 + lots.size();
    }

    KingdomLayout withLots(List<Lot> lots) {
        return new KingdomLayout(cavern, ground, waterLevel, landmark, districts, lots, fixtures, walls, brackets, lamps, trees, statues, crowns, market, hutPlot, portal, doors);
    }

    public KingdomLayout turned(int by) {
        return new KingdomLayout(
                cavern.turned(by), ground.turned(by), waterLevel, landmark.turned(by), districts,
                lots.stream().map(lot -> lot.turned(by)).toList(),
                fixtures.stream().map(fixture -> fixture.turned(by)).toList(),
                walls.stream().map(wall -> wall.turned(by)).toList(),
                brackets.stream().map(fire -> fire.turned(by)).toList(),
                lamps.stream().map(lamp -> lamp.turned(by)).toList(),
                trees.stream().map(tree -> tree.turned(by)).toList(),
                statues.stream().map(statue -> statue.turned(by)).toList(),
                crowns.stream().map(crown -> crown.turned(by)).toList(),
                market.turned(by), hutPlot.turned(by), portal.turned(by),
                doors.stream().map(door -> door.turned(by)).toList()
        );
    }

    public String describe() {
        StringBuilder out = new StringBuilder("cavern ").append(cavern.radiusX()).append(" x ").append(cavern.radiusZ())
                .append(", ground ").append(ground.lowest()).append(" to ").append(ground.highest()).append(", portal ").append(portal).append('\n');
        IntStream.range(KingdomGround.LANDMARK, districts.size()).forEach(district -> {
            out.append(quarter(district)).append('\n');
            Stream.concat(Stream.of(landmark), lots.stream()).filter(lot -> lot.district() == district)
                    .sorted(Comparator.comparing(Lot::template)).forEach(lot -> out.append("  ").append(lot.template()).append(' ').append(lot.rect())
                            .append(" turns ").append(lot.turns()).append(" level ").append(lot.level()).append('\n'));
        });
        return out.toString();
    }
}
