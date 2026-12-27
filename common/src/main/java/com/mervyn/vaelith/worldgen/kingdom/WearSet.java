package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet.Slab;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record WearSet(Block paving, Block mendedPaving, List<Prop> roadsides, Prop fallenLamp, List<List<Part>> litter,
                      List<Prop> beds, List<Prop> smallBeds, List<Prop> trees, List<List<Prop>> rubble, List<Spots> sites, List<Span> spans, Optional<Yards> yards, Optional<TreeRoom> treeRoom, int pastRubble) {

    public WearSet(Block paving, Block mendedPaving, List<Prop> roadsides, Prop fallenLamp, List<List<Part>> litter,
                   List<Prop> beds, List<Prop> smallBeds, List<Prop> trees, List<List<Prop>> rubble, List<Spots> sites, List<Span> spans, Optional<Yards> yards) {
        this(paving, mendedPaving, roadsides, fallenLamp, litter, beds, smallBeds, trees, rubble, sites, spans, yards, Optional.empty(), 0);
    }

    public record Part(BlockPos pos, BlockState block, Optional<TagKey<Block>> from) {
        public static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Part::pos),
                StrictCodecs.BLOCK_STATE.fieldOf("block").forGetter(Part::block),
                StrictCodecs.optional(TagKey.codec(Registries.BLOCK), "from").forGetter(Part::from)
        ).apply(i, Part::new));

        public Part(BlockPos pos, BlockState block) {
            this(pos, block, Optional.empty());
        }
    }

    public record Paving(Block worn, Block mended) {
        public static final Codec<Paving> CODEC = RecordCodecBuilder.create(i -> i.group(
                StrictCodecs.BLOCK.fieldOf("worn").forGetter(Paving::worn),
                StrictCodecs.BLOCK.fieldOf("mended").forGetter(Paving::mended)
        ).apply(i, Paving::new));
    }

    public record Prop(List<Part> dead, List<Part> revived, List<Part> rebuilt, Optional<Paving> paving, List<Glow> glows, boolean joins) {
        public static final Codec<Prop> CODEC = RecordCodecBuilder.create(i -> i.group(
                Part.CODEC.listOf().fieldOf("dead").forGetter(Prop::dead),
                StrictCodecs.optional(Part.CODEC.listOf(), "revived", List.of()).forGetter(Prop::revived),
                StrictCodecs.optional(Part.CODEC.listOf(), "rebuilt", List.of()).forGetter(Prop::rebuilt),
                StrictCodecs.optional(Paving.CODEC, "paving").forGetter(Prop::paving),
                StrictCodecs.optional(Glow.CODEC.listOf(), "glows", List.of()).forGetter(Prop::glows),
                StrictCodecs.optional(Codec.BOOL, "joins", false).forGetter(Prop::joins)
        ).apply(i, Prop::new));

        public Prop(List<Part> dead, List<Part> revived, List<Part> rebuilt, Optional<Paving> paving) {
            this(dead, revived, rebuilt, paving, List.of(), false);
        }

        Prop painted(UnaryOperator<BlockState> paint) {
            return new Prop(painted(dead, paint), painted(revived, paint), painted(rebuilt, paint),
                    paving.map(old -> new Paving(paint.apply(old.worn.defaultBlockState()).getBlock(), paint.apply(old.mended.defaultBlockState()).getBlock())), glows, joins);
        }

        private static List<Part> painted(List<Part> parts, UnaryOperator<BlockState> paint) {
            return parts.stream().map(part -> new Part(part.pos, paint.apply(part.block), part.from)).toList();
        }

        List<Part> at(int stage) {
            return stage == 0 ? dead : stage == 1 ? revived : rebuilt;
        }

        public Set<BlockPos> cells() {
            return Stream.of(dead, revived, rebuilt).flatMap(List::stream).map(Part::pos).collect(Collectors.toSet());
        }

        public Set<BlockPos> footprint() {
            return Stream.of(dead, revived, rebuilt).flatMap(List::stream).filter(part -> !part.block.isAir()).map(Part::pos).filter(cell -> cell.getY() == 0 || cell.getY() == 1).collect(Collectors.toSet());
        }
    }

    public record Placed(BlockPos at, int turns, int district, Prop prop) {

        Set<Point> ground() {
            return columns(Stream.concat(Stream.of(BlockPos.ZERO), prop.cells().stream().filter(cell -> cell.getY() <= 1)));
        }

        Set<Point> standing() {
            return columns(prop.footprint().stream());
        }

        private Set<Point> columns(Stream<BlockPos> cells) {
            return cells.map(cell -> cell.rotate(KingdomStructure.rotation(turns))).map(cell -> new Point(at.getX() + cell.getX(), at.getZ() + cell.getZ())).collect(Collectors.toSet());
        }
    }

    public enum Where implements StringRepresentable {
        DOORSTEP, WALL, AVENUE, SQUARE, YARD, KERB, BED, GARDEN;

        public static final Codec<Where> CODEC = StringRepresentable.fromEnum(Where::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Size(int wide, int deep) {
        public static final Codec<Size> CODEC = StrictCodecs.sized(Codec.intRange(1, 16), 2, 2).xmap(size -> new Size(size.get(0), size.get(1)), size -> List.of(size.wide, size.deep));
    }

    public record Mixed(int looks, int apart) {
        public static final Codec<Mixed> CODEC = RecordCodecBuilder.create(i -> i.group(
                StrictCodecs.optional(Codec.intRange(1, 16), "looks", 1).forGetter(Mixed::looks),
                Codec.intRange(1, 64).fieldOf("apart").forGetter(Mixed::apart)
        ).apply(i, Mixed::new));

        int kind(int prop) {
            return prop / looks;
        }
    }

    public record Near(List<KingdomGround.Kind> kinds, int within) {
        public static final Codec<Near> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.nonEmptyList(KingdomGround.Kind.CODEC.listOf()).fieldOf("kinds").forGetter(Near::kinds),
                Codec.intRange(1, 16).fieldOf("within").forGetter(Near::within)
        ).apply(i, Near::new));
    }

    public record Growth(double trimmed, int fromWindows, Map<ResourceLocation, List<Point>> windows, Optional<Near> near) {
        public static final Codec<Growth> CODEC = RecordCodecBuilder.create(i -> i.group(
                StrictCodecs.optional(Codec.doubleRange(0, 1), "trimmed", 0.0).forGetter(Growth::trimmed),
                StrictCodecs.optional(Codec.intRange(0, 16), "from_windows", 0).forGetter(Growth::fromWindows),
                StrictCodecs.optional(TreeRoom.COLUMNS, "windows", Map.of()).forGetter(Growth::windows),
                StrictCodecs.optional(Near.CODEC, "near").forGetter(Growth::near)
        ).apply(i, Growth::new));
    }

    public record Spots(Where where, Size size, int apart, double share, int clear, Optional<Integer> most, List<Prop> props, int fromAltars, Optional<Mixed> mixed, Optional<Growth> growth) {
        public static final Codec<Spots> CODEC = ExtraCodecs.validate(RecordCodecBuilder.create(i -> i.group(
                Where.CODEC.fieldOf("where").forGetter(Spots::where),
                Size.CODEC.fieldOf("size").forGetter(Spots::size),
                StrictCodecs.optional(Codec.intRange(0, 64), "apart", 0).forGetter(Spots::apart),
                StrictCodecs.optional(Codec.doubleRange(0, 1), "share", 1.0).forGetter(Spots::share),
                StrictCodecs.optional(Codec.intRange(0, 8), "clear", 2).forGetter(Spots::clear),
                StrictCodecs.optional(Codec.intRange(1, 64), "most").forGetter(Spots::most),
                ExtraCodecs.nonEmptyList(Prop.CODEC.listOf()).fieldOf("props").forGetter(Spots::props),
                StrictCodecs.optional(Codec.intRange(0, 16), "from_altars", 0).forGetter(Spots::fromAltars),
                StrictCodecs.optional(Mixed.CODEC, "mixed").forGetter(Spots::mixed),
                StrictCodecs.optional(Growth.CODEC, "growth").forGetter(Spots::growth)
        ).apply(i, Spots::new)), spots -> (spots.where == Where.GARDEN) == spots.growth.isPresent() ? DataResult.success(spots) : DataResult.error(() -> "growth goes with garden, not with " + spots.where));

        public Spots(Where where, Size size, int apart, double share, int clear, Optional<Integer> most, List<Prop> props) {
            this(where, size, apart, share, clear, most, props, 0, Optional.empty(), Optional.empty());
        }
    }

    public record Stubs(List<Part> near, List<Part> far) {
        public static final Codec<Stubs> CODEC = RecordCodecBuilder.create(i -> i.group(
                Part.CODEC.listOf().fieldOf("near").forGetter(Stubs::near),
                Part.CODEC.listOf().fieldOf("far").forGetter(Stubs::far)
        ).apply(i, Stubs::new));
    }

    public record Span(int from, int to, int height, int wide, int apart, double share, int deadEnds, double ragged, List<Part> end, List<List<Part>> middle, List<Part> fallen,
                       List<Part> centre, Optional<Stubs> stubs, boolean overGardens, Map<ResourceLocation, List<Point>> rests) {
        public static final Codec<Span> CODEC = ExtraCodecs.validate(RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 32).fieldOf("from").forGetter(Span::from),
                Codec.intRange(1, 32).fieldOf("to").forGetter(Span::to),
                Codec.intRange(2, 48).fieldOf("height").forGetter(Span::height),
                Codec.intRange(1, 16).fieldOf("wide").forGetter(Span::wide),
                StrictCodecs.optional(Codec.intRange(0, 64), "apart", 0).forGetter(Span::apart),
                StrictCodecs.optional(Codec.doubleRange(0, 1), "share", 1.0).forGetter(Span::share),
                StrictCodecs.optional(Codec.intRange(0, 16), "dead_ends", 0).forGetter(Span::deadEnds),
                StrictCodecs.optional(Codec.doubleRange(0, 1), "ragged", 0.0).forGetter(Span::ragged),
                StrictCodecs.optional(Part.CODEC.listOf(), "end", List.of()).forGetter(Span::end),
                ExtraCodecs.nonEmptyList(Part.CODEC.listOf().listOf()).fieldOf("middle").forGetter(Span::middle),
                StrictCodecs.optional(Part.CODEC.listOf(), "fallen", List.of()).forGetter(Span::fallen),
                StrictCodecs.optional(Part.CODEC.listOf(), "centre", List.of()).forGetter(Span::centre),
                StrictCodecs.optional(Stubs.CODEC, "stubs").forGetter(Span::stubs),
                StrictCodecs.optional(Codec.BOOL, "over_gardens", false).forGetter(Span::overGardens),
                StrictCodecs.optional(TreeRoom.COLUMNS, "rests", Map.of()).forGetter(Span::rests)
        ).apply(i, Span::new)), span -> span.from <= span.to ? DataResult.success(span) : DataResult.error(() -> "span from " + span.from + " to " + span.to));
    }

    public record TreeRoom(int apart, int most, int fromWindows, Map<ResourceLocation, List<Point>> windows) {
        private static final Codec<Map<ResourceLocation, List<Point>>> COLUMNS = Codec.unboundedMap(ResourceLocation.CODEC, Point.CODEC.listOf());
        public static final Codec<TreeRoom> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 64).fieldOf("apart").forGetter(TreeRoom::apart),
                Codec.intRange(1, 64).fieldOf("most").forGetter(TreeRoom::most),
                Codec.intRange(0, 16).fieldOf("from_windows").forGetter(TreeRoom::fromWindows),
                COLUMNS.fieldOf("windows").forGetter(TreeRoom::windows)
        ).apply(i, TreeRoom::new));
    }

    public record Cover(List<Slab> dead, List<Slab> revived, List<Slab> rebuilt) {
        public static final Codec<Cover> CODEC = RecordCodecBuilder.create(i -> i.group(
                Slab.MIX.fieldOf("dead").forGetter(Cover::dead),
                Slab.MIX.fieldOf("revived").forGetter(Cover::revived),
                Slab.MIX.fieldOf("rebuilt").forGetter(Cover::rebuilt)
        ).apply(i, Cover::new));
    }

    public record Tufts(int clumps, int reach, double thick, double thinner, double loose, List<Prop> props) {
        public static final Codec<Tufts> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 16).fieldOf("clumps").forGetter(Tufts::clumps),
                Codec.intRange(0, 16).fieldOf("reach").forGetter(Tufts::reach),
                Codec.doubleRange(0, 1).fieldOf("thick").forGetter(Tufts::thick),
                Codec.doubleRange(0, 1).fieldOf("thinner").forGetter(Tufts::thinner),
                Codec.doubleRange(0, 1).fieldOf("loose").forGetter(Tufts::loose),
                ExtraCodecs.nonEmptyList(Prop.CODEC.listOf()).fieldOf("props").forGetter(Tufts::props)
        ).apply(i, Tufts::new));

        double share(int away) {
            return away <= reach ? thick - thinner * away : loose;
        }
    }

    public record Hedges(double share, List<Prop> props) {
        public static final Codec<Hedges> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, 1).fieldOf("share").forGetter(Hedges::share),
                ExtraCodecs.nonEmptyList(Prop.CODEC.listOf()).fieldOf("props").forGetter(Hedges::props)
        ).apply(i, Hedges::new));
    }

    public record Yards(int least, int reach, double bedRadius, double ragged, Cover path, Cover bed, Cover rest, Optional<Tufts> tufts, Optional<Hedges> hedges, double filled, List<List<Prop>> purposes) {
        public static final Codec<Yards> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 1000).fieldOf("least").forGetter(Yards::least),
                Codec.intRange(0, 16).fieldOf("reach").forGetter(Yards::reach),
                Codec.doubleRange(0, 16).fieldOf("bed_radius").forGetter(Yards::bedRadius),
                StrictCodecs.optional(Codec.doubleRange(0, 16), "ragged", 0.0).forGetter(Yards::ragged),
                Cover.CODEC.fieldOf("path").forGetter(Yards::path),
                Cover.CODEC.fieldOf("bed").forGetter(Yards::bed),
                Cover.CODEC.fieldOf("rest").forGetter(Yards::rest),
                StrictCodecs.optional(Tufts.CODEC, "tufts").forGetter(Yards::tufts),
                StrictCodecs.optional(Hedges.CODEC, "hedges").forGetter(Yards::hedges),
                StrictCodecs.optional(Codec.doubleRange(0, 1), "filled", 0.0).forGetter(Yards::filled),
                StrictCodecs.optional(ExtraCodecs.nonEmptyList(Prop.CODEC.listOf()).listOf(), "purposes", List.of()).forGetter(Yards::purposes)
        ).apply(i, Yards::new));
    }

    public static final Codec<WearSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            StrictCodecs.BLOCK.fieldOf("paving").forGetter(WearSet::paving),
            StrictCodecs.BLOCK.fieldOf("mended_paving").forGetter(WearSet::mendedPaving),
            ExtraCodecs.nonEmptyList(Prop.CODEC.listOf()).fieldOf("roadsides").forGetter(WearSet::roadsides),
            Prop.CODEC.fieldOf("fallen_lamp").forGetter(WearSet::fallenLamp),
            ExtraCodecs.nonEmptyList(Part.CODEC.listOf().listOf()).fieldOf("litter").forGetter(WearSet::litter),
            StrictCodecs.optional(Prop.CODEC.listOf(), "beds", List.of()).forGetter(WearSet::beds),
            StrictCodecs.optional(Prop.CODEC.listOf(), "small_beds", List.of()).forGetter(WearSet::smallBeds),
            StrictCodecs.optional(Prop.CODEC.listOf(), "trees", List.of()).forGetter(WearSet::trees),
            StrictCodecs.optional(ExtraCodecs.nonEmptyList(Prop.CODEC.listOf()).listOf(), "rubble", List.of()).forGetter(WearSet::rubble),
            StrictCodecs.optional(Spots.CODEC.listOf(), "sites", List.of()).forGetter(WearSet::sites),
            StrictCodecs.optional(Span.CODEC.listOf(), "spans", List.of()).forGetter(WearSet::spans),
            StrictCodecs.optional(Yards.CODEC, "yards").forGetter(WearSet::yards),
            StrictCodecs.optional(TreeRoom.CODEC, "tree_room").forGetter(WearSet::treeRoom),
            StrictCodecs.optional(Codec.intRange(0, 4), "past_rubble", 0).forGetter(WearSet::pastRubble)
    ).apply(i, WearSet::new));

    Prop prop(KingdomWear.Site site) {
        return switch (site.kind()) {
            case ROADSIDE -> {
                Prop prop = roadsides.get(site.pick());
                yield new Prop(prop.dead, prop.revived, prop.rebuilt, Optional.of(new Paving(paving, mendedPaving)), prop.glows, prop.joins);
            }
            case FALLEN_LAMP -> fallenLamp;
            case LITTER -> new Prop(litter.get(site.pick()), List.of(), List.of(), Optional.empty());
            case BED -> beds.get(site.pick());
            case SMALL_BED -> smallBeds.get(site.pick());
            case TREE -> trees.get(site.pick());
        };
    }

    public Set<Integer> heights() {
        Stream<Integer> walls = sites.isEmpty() ? Stream.of() : SpotPlanner.WALL_HEIGHTS.stream();
        return Stream.concat(walls, spans.stream().map(Span::height)).collect(Collectors.toSet());
    }

    KingdomWear.Choices choices() {
        return new KingdomWear.Choices(Map.of(KingdomWear.Kind.ROADSIDE, roadsides.size(), KingdomWear.Kind.FALLEN_LAMP, 1, KingdomWear.Kind.LITTER, litter.size(),
                KingdomWear.Kind.BED, beds.size(), KingdomWear.Kind.SMALL_BED, smallBeds.size(), KingdomWear.Kind.TREE, trees.size()),
                trees.stream().map(tree -> tree.cells().stream().map(cell -> new Point(cell.getX(), cell.getZ())).collect(Collectors.toSet())).toList(), treeRoom);
    }

    Stream<ResourceLocation> blocks() {
        return yards.stream().flatMap(yard -> Stream.of(yard.path, yard.bed, yard.rest)).flatMap(cover -> Stream.of(cover.dead, cover.revived, cover.rebuilt)).flatMap(List::stream).map(Slab::block);
    }
}
