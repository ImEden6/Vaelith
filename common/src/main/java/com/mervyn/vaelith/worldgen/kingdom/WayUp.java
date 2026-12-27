package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

public record WayUp(Ruin ruin, Optional<Approach> approach, Footings footings, Ground ground, List<Fallen> fallen, List<Glow> glows, Spiral spiral, Lamps lamps, Passage passage, Shift shift) {

    private static final Codec<Direction> SIDE = ExtraCodecs.validate(Direction.CODEC, side -> side.getAxis().isHorizontal() ? DataResult.success(side) : DataResult.error(() -> side + " is no side of a ruin"));
    private static final Codec<Integer> CELL = Codec.intRange(-16, 63);
    private static final Codec<Integer> HEIGHT = Codec.intRange(-16, 47);

    public enum Corner implements StringRepresentable {
        SOUTH_WEST, NORTH_WEST, NORTH_EAST, SOUTH_EAST;

        public static final Codec<Corner> CODEC = StringRepresentable.fromEnum(Corner::values);

        public static Corner after(int side) {
            return values()[side & 3];
        }

        public Corner turned(int by) {
            return after(ordinal() + by);
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Ruin(ResourceLocation template, Point shaft, List<Corner> landings, BlockPos entrance, Rect level, Direction falls) {
        public static final Codec<Ruin> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("template").forGetter(Ruin::template),
                Point.CODEC.fieldOf("shaft").forGetter(Ruin::shaft),
                ExtraCodecs.nonEmptyList(Corner.CODEC.listOf()).fieldOf("landings").forGetter(Ruin::landings),
                BlockPos.CODEC.fieldOf("entrance").forGetter(Ruin::entrance),
                Rect.CODEC.fieldOf("level").forGetter(Ruin::level),
                SIDE.fieldOf("falls").forGetter(Ruin::falls)
        ).apply(i, Ruin::new));
    }

    public record Approach(int from, int to, int first, int height, int rows, int clear, int underWater, ResourceLocation step, ResourceLocation fill, ResourceLocation turf) {
        public static final Codec<Approach> CODEC = RecordCodecBuilder.create(i -> i.group(
                CELL.fieldOf("from").forGetter(Approach::from),
                CELL.fieldOf("to").forGetter(Approach::to),
                CELL.fieldOf("first").forGetter(Approach::first),
                HEIGHT.fieldOf("height").forGetter(Approach::height),
                Codec.intRange(1, 16).fieldOf("rows").forGetter(Approach::rows),
                Codec.intRange(2, 16).fieldOf("clear").forGetter(Approach::clear),
                StrictCodecs.optional(Codec.intRange(0, 16), "under_water", 0).forGetter(Approach::underWater),
                ResourceLocation.CODEC.fieldOf("step").forGetter(Approach::step),
                ResourceLocation.CODEC.fieldOf("fill").forGetter(Approach::fill),
                ResourceLocation.CODEC.fieldOf("turf").forGetter(Approach::turf)
        ).apply(i, Approach::new));
    }

    public record Piers(List<Point> at, int top, BlockState cap) {
        public static final Codec<Piers> CODEC = RecordCodecBuilder.create(i -> i.group(
                Point.CODEC.listOf().fieldOf("at").forGetter(Piers::at),
                HEIGHT.fieldOf("top").forGetter(Piers::top),
                StrictCodecs.BLOCK_STATE.fieldOf("cap").forGetter(Piers::cap)
        ).apply(i, Piers::new));
    }

    public record Footings(int deepest, int deepestInWater, ResourceLocation stone, ResourceLocation earth, List<ResourceLocation> earthUnder, Optional<Piers> piers, List<Piers> inWater) {
        public static final Codec<Footings> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 64).fieldOf("deepest").forGetter(Footings::deepest),
                StrictCodecs.optional(Codec.intRange(0, 64), "deepest_in_water", 0).forGetter(Footings::deepestInWater),
                ResourceLocation.CODEC.fieldOf("stone").forGetter(Footings::stone),
                ResourceLocation.CODEC.fieldOf("earth").forGetter(Footings::earth),
                StrictCodecs.optional(ResourceLocation.CODEC.listOf(), "earth_under", List.of()).forGetter(Footings::earthUnder),
                StrictCodecs.optional(Piers.CODEC, "piers").forGetter(Footings::piers),
                StrictCodecs.optional(Piers.CODEC.listOf(), "in_water", List.of()).forGetter(Footings::inWater)
        ).apply(i, Footings::new));
    }

    public record Cut(Rect over, int highest) {
        public static final Codec<Cut> CODEC = RecordCodecBuilder.create(i -> i.group(
                Rect.CODEC.fieldOf("over").forGetter(Cut::over),
                HEIGHT.fieldOf("highest").forGetter(Cut::highest)
        ).apply(i, Cut::new));
    }

    public record Fallen(Rect over, Optional<Integer> highest, boolean digs, List<Part> parts) {
        public static final Codec<Fallen> CODEC = RecordCodecBuilder.create(i -> i.group(
                Rect.CODEC.fieldOf("over").forGetter(Fallen::over),
                StrictCodecs.optional(HEIGHT, "highest").forGetter(Fallen::highest),
                StrictCodecs.optional(Codec.BOOL, "digs", false).forGetter(Fallen::digs),
                ExtraCodecs.nonEmptyList(Part.CODEC.listOf()).fieldOf("parts").forGetter(Fallen::parts)
        ).apply(i, Fallen::new));
    }

    public record Spiral(int core, int lane, boolean caged, Masonry blocks) {
        public static final Codec<Spiral> CODEC = RecordCodecBuilder.create(i -> i.group(
                odd(1, 7).fieldOf("core").forGetter(Spiral::core),
                Codec.intRange(1, 5).fieldOf("lane").forGetter(Spiral::lane),
                StrictCodecs.optional(Codec.BOOL, "caged", false).forGetter(Spiral::caged),
                Masonry.CODEC.fieldOf("blocks").forGetter(Spiral::blocks)
        ).apply(i, Spiral::new));

        public int inside() {
            return core + 2 * lane;
        }

        public int rise() {
            return core;
        }
    }

    public record Masonry(ResourceLocation wall, ResourceLocation band, ResourceLocation pier, ResourceLocation step, ResourceLocation landing, ResourceLocation under, ResourceLocation rail) {
        public static final Codec<Masonry> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("wall").forGetter(Masonry::wall),
                ResourceLocation.CODEC.fieldOf("band").forGetter(Masonry::band),
                ResourceLocation.CODEC.fieldOf("pier").forGetter(Masonry::pier),
                ResourceLocation.CODEC.fieldOf("step").forGetter(Masonry::step),
                ResourceLocation.CODEC.fieldOf("landing").forGetter(Masonry::landing),
                ResourceLocation.CODEC.fieldOf("under").forGetter(Masonry::under),
                ResourceLocation.CODEC.fieldOf("rail").forGetter(Masonry::rail)
        ).apply(i, Masonry::new));

        Stream<ResourceLocation> ids() {
            return Stream.of(wall, band, pier, step, landing, under, rail);
        }
    }

    public record Lamps(ResourceLocation block, ResourceLocation chain, int apart, int passageApart, int litEvery, int wayLitEvery, int landingGlow) {
        public static final Codec<Lamps> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("block").forGetter(Lamps::block),
                ResourceLocation.CODEC.fieldOf("chain").forGetter(Lamps::chain),
                Codec.intRange(1, 16).fieldOf("apart").forGetter(Lamps::apart),
                Codec.intRange(1, 16).fieldOf("passage_apart").forGetter(Lamps::passageApart),
                Codec.intRange(1, 16).fieldOf("lit_every").forGetter(Lamps::litEvery),
                Codec.intRange(1, 16).fieldOf("way_lit_every").forGetter(Lamps::wayLitEvery),
                Glow.LEVEL.fieldOf("landing_glow").forGetter(Lamps::landingGlow)
        ).apply(i, Lamps::new));
    }

    public record Passage(int width, int height) {
        public static final Codec<Passage> CODEC = RecordCodecBuilder.create(i -> i.group(
                odd(1, 5).fieldOf("width").forGetter(Passage::width),
                Codec.intRange(2, 8).fieldOf("height").forGetter(Passage::height)
        ).apply(i, Passage::new));
    }

    public record Shift(int from, Optional<Integer> near, int farthest, int step) {
        private static final Codec<Integer> FAR = Codec.intRange(0, 120);

        public static final Codec<Shift> CODEC = RecordCodecBuilder.create(i -> i.group(
                FAR.fieldOf("from").forGetter(Shift::from),
                StrictCodecs.optional(FAR, "near").forGetter(Shift::near),
                FAR.fieldOf("farthest").forGetter(Shift::farthest),
                Codec.intRange(1, 16).fieldOf("step").forGetter(Shift::step)
        ).apply(i, Shift::new));
    }

    public record Ground(int slope, int steepest, int aboveSea, int deepest, int margin, int sample, Optional<Integer> uphill, List<Cut> cuts) {
        private static final Codec<Integer> SLOPE = Codec.intRange(0, 48);

        public static final Codec<Ground> CODEC = RecordCodecBuilder.create(i -> i.group(
                SLOPE.fieldOf("slope").forGetter(Ground::slope),
                SLOPE.fieldOf("steepest").forGetter(Ground::steepest),
                Codec.intRange(0, 64).fieldOf("above_sea").forGetter(Ground::aboveSea),
                Codec.intRange(16, 320).fieldOf("deepest").forGetter(Ground::deepest),
                Codec.intRange(0, 16).fieldOf("margin").forGetter(Ground::margin),
                Codec.intRange(1, 16).fieldOf("sample").forGetter(Ground::sample),
                StrictCodecs.optional(HEIGHT, "uphill").forGetter(Ground::uphill),
                StrictCodecs.optional(Cut.CODEC.listOf(), "cuts", List.of()).forGetter(Ground::cuts)
        ).apply(i, Ground::new));
    }

    public static final Codec<WayUp> CODEC = ExtraCodecs.validate(RecordCodecBuilder.create(i -> i.group(
            Ruin.CODEC.fieldOf("ruin").forGetter(WayUp::ruin),
            StrictCodecs.optional(Approach.CODEC, "approach").forGetter(WayUp::approach),
            Footings.CODEC.fieldOf("footings").forGetter(WayUp::footings),
            Ground.CODEC.fieldOf("ground").forGetter(WayUp::ground),
            StrictCodecs.optional(Fallen.CODEC.listOf(), "fallen", List.of()).forGetter(WayUp::fallen),
            StrictCodecs.optional(Glow.CODEC.listOf(), "glows", List.of()).forGetter(WayUp::glows),
            Spiral.CODEC.fieldOf("spiral").forGetter(WayUp::spiral),
            Lamps.CODEC.fieldOf("lamps").forGetter(WayUp::lamps),
            Passage.CODEC.fieldOf("passage").forGetter(WayUp::passage),
            Shift.CODEC.fieldOf("shift").forGetter(WayUp::shift)
    ).apply(i, WayUp::new)), WayUp::passageMeetsTheShaft);

    private static Codec<Integer> odd(int least, int most) {
        return ExtraCodecs.validate(Codec.intRange(least, most), size -> size % 2 == 1 ? DataResult.success(size) : DataResult.error(() -> size + " has no middle, it has to be odd"));
    }

    private static DataResult<WayUp> passageMeetsTheShaft(WayUp way) {
        if (way.passage.width > way.spiral.lane + way.spiral.core) {
            return DataResult.error(() -> "a passage " + way.passage.width + " wide cuts the next landing of the stairs");
        }
        int least = way.spiral.inside() / 2 + way.passage.width / 2 + 2;
        return way.shift.from < least ? DataResult.error(() -> "a shaft shifted by " + way.shift.from + " cuts the gate, " + least + " is the least") : DataResult.success(way);
    }

    public Stream<ResourceLocation> blocks() {
        return Stream.of(spiral.blocks.ids(), Stream.of(lamps.block, lamps.chain, footings.stone, footings.earth), footings.earthUnder.stream(),
                approach.stream().flatMap(way -> Stream.of(way.step, way.fill, way.turf))).flatMap(ids -> ids);
    }
}
