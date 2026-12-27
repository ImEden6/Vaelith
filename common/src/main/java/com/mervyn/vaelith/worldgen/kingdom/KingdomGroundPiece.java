package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.block.StatueBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.HutPlot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Market;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Stall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Statue;
import com.mervyn.vaelith.worldgen.kingdom.WaterLights.BedStars;
import com.mervyn.vaelith.worldgen.kingdom.WaterLights.Star;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class KingdomGroundPiece extends StructurePiece implements Mendable {

    private static final int HEADROOM = 8;
    private static final int SAFE_FROM_LAVA = 3;
    static final int MARGIN = SAFE_FROM_LAVA;
    static final int POOL_DEPTH = 2;
    private static final Set<Kind> ROADWAY = EnumSet.of(Kind.AVENUE, Kind.BRIDGE, Kind.GATE, Kind.STEPS);
    private static final Set<Kind> KERBED = EnumSet.of(Kind.STREET, Kind.QUAY, Kind.PATH, Kind.AVENUE);
    private static final Set<Kind> SPANNED = EnumSet.of(Kind.CHASM, Kind.WATER);
    private static final Set<Kind> CROSSINGS = EnumSet.of(Kind.BRIDGE, Kind.STEPS, Kind.PATH);
    private static final Set<Kind> BANKS = EnumSet.complementOf(EnumSet.of(Kind.CHASM));
    private static final Set<Kind> OFF_THE_PAVING = EnumSet.copyOf(Stream.of(Kind.values()).filter(kind -> !kind.is(Trait.WALKABLE)).toList());
    private static final Set<Kind> HOLDS_A_RAIL = EnumSet.of(Kind.LOW_WALL, Kind.HIGH_WALL, Kind.INFILL, Kind.BUILDING, Kind.WALL);
    private static final Set<Kind> HOLDS_STAIRS = EnumSet.of(Kind.BUILDING, Kind.STEPS, Kind.GRAVE);
    private static final Set<Kind> MOUTHS = EnumSet.of(Kind.BRIDGE, Kind.STEPS);
    private static final int ROADWAY_SCAN = 16;
    private static final int GRID = 8;
    private static final int PILLAR_EVERY = 6;
    private static final int POST_EVERY = 7;
    private static final int PIER_EVERY = 8;
    private static final int FACED = 3;
    private static final int FOOTED = 10;
    private static final int SPRING = 3;
    private static final int INFILL_HEIGHT = 6;
    private static final int HIGH_WALL_HEIGHT = 4;
    private static final int LINTEL_HEIGHT = 3;
    private static final int WIDEST_DOOR = 3;
    private static final int BED_CELL = 5;
    private static final int MAGMA = 2;
    private static final int LAVA = 3;
    private static final double MOLTEN = -0.15;
    private static final double GLOWING = -0.35;
    private static final int KERB_EVERY = 9;
    private static final int PICKLES_OUT = 3;
    private static final int NICHE_TALL = 4;
    private static final int ROW_OF_GRAVES = 8;
    private static final int HEADSTONE_REACH = 2;
    private static final double EMBERS = 0.38;
    private static final double ROOTED = 0.25;
    private static final double DEAD_BUSHES = 0.05;
    private static final double GRAVE_CANDLES = 0.06;
    private static final double FOOTINGS = 0.75;
    private static final double FOOT_BROKEN = 0.5;
    private static final int HEDGE_LONG = 3;
    private static final int STALL_POST = 3;
    private static final double POST_LEFT = 0.7;
    private static final double ROOF_LEFT = 0.3;
    private static final long STREET_SALT = 5;
    private static final long SOIL_SALT = 6;
    private static final long COURT_SALT = 7;
    private static final long PLANT_SALT = 10;
    private static final long HEADSTONE_SALT = 21;
    private static final long CANDLE_SALT = 22;
    private static final long FOOTING_SALT = 40;
    private static final long BED_SALT = 41;
    private static final long WORN_SALT = 45;
    private static final long RAIL_SALT = 46;
    private static final long FOOT_SALT = 47;
    private static final long HEDGE_SALT = 48;
    private static final long POST_SALT = 33;
    private static final long ROOF_SALT = 34;
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();

    public record Style(RoadSet roads, CavernSet.Ground ground, List<ResourceLocation> bed, List<Part> lamp) {
        public static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(
                RoadSet.CODEC.fieldOf("roads").forGetter(Style::roads),
                CavernSet.Ground.CODEC.fieldOf("ground").forGetter(Style::ground),
                ResourceLocation.CODEC.listOf().fieldOf("bed").forGetter(Style::bed),
                Part.CODEC.listOf().fieldOf("lamp").forGetter(Style::lamp)
        ).apply(i, Style::new));
    }

    public record Details(List<Niche> niches, List<Point> growth, Optional<BedStars> stars) {
        public static Details plan(KingdomLayout layout, RoadSet roads, Optional<BedStars> stars) {
            return new Details(Niche.plan(layout), roads.growth().map(growth -> StreetGrowth.plan(layout, growth)).orElse(List.of()), stars);
        }
    }

    public record Contents(List<Lamp> lamps, List<Statue> statues, List<Fire> brackets, Optional<Integer> waterLevel, Optional<Market> market, Optional<HutPlot> hutPlot,
                           List<Niche> niches, List<Point> growth, Optional<BedStars> stars) {
        public static final Codec<Contents> CODEC = RecordCodecBuilder.create(i -> i.group(
                Lamp.CODEC.listOf().fieldOf("lamps").forGetter(Contents::lamps),
                Statue.CODEC.listOf().fieldOf("statues").forGetter(Contents::statues),
                Fire.CODEC.listOf().fieldOf("brackets").forGetter(Contents::brackets),
                StrictCodecs.optional(Codec.INT, "water_level").forGetter(Contents::waterLevel),
                StrictCodecs.optional(Market.CODEC, "market").forGetter(Contents::market),
                StrictCodecs.optional(HutPlot.CODEC, "hut_plot").forGetter(Contents::hutPlot),
                StrictCodecs.optional(Niche.CODEC.listOf(), "niches", List.of()).forGetter(Contents::niches),
                StrictCodecs.optional(Point.CODEC.listOf(), "growth", List.of()).forGetter(Contents::growth),
                StrictCodecs.optional(BedStars.CODEC, "stars").forGetter(Contents::stars)
        ).apply(i, Contents::new));

        public Contents(List<Lamp> lamps, List<Statue> statues, List<Fire> brackets, Optional<Integer> waterLevel, Optional<Market> market, Optional<HutPlot> hutPlot) {
            this(lamps, statues, brackets, waterLevel, market, hutPlot, List.of(), List.of(), Optional.empty());
        }

        public static Contents of(KingdomLayout layout, Details details, int district) {
            KingdomGround ground = layout.ground();
            boolean landmark = district == KingdomGround.LANDMARK;
            return new Contents(
                    layout.lamps().stream().filter(lamp -> ground.quarter(lamp.at().x(), lamp.at().z()) == district).toList(),
                    layout.statues().stream().filter(statue -> ground.quarter(statue.at().x(), statue.at().z()) == district).toList(),
                    landmark ? layout.brackets() : List.of(),
                    layout.waterLevel(),
                    landmark ? Optional.of(layout.market()) : Optional.empty(),
                    landmark ? Optional.of(layout.hutPlot()) : Optional.empty(),
                    details.niches.stream().filter(niche -> ground.quarter(niche.at().x(), niche.at().z()) == district).toList(),
                    details.growth.stream().filter(at -> ground.quarter(at.x(), at.z()) == district).toList(),
                    landmark ? details.stars : Optional.empty()
            );
        }
    }

    public record Place(BoundingBox box, Rotation rotation) {
    }

    private final BlockPos origin;
    private final int district;
    private final String quarter;
    private final KingdomGround ground;
    private final Contents contents;
    private final Style style;
    private final String palette;
    private final String twins;

    public KingdomGroundPiece(BlockPos origin, int district, String quarter, KingdomGround ground, Contents contents, Style style, String palette) {
        this(origin, district, quarter, ground, contents, style, palette, "");
    }

    public KingdomGroundPiece(BlockPos origin, int district, String quarter, KingdomGround ground, Contents contents, Style style, String palette, String twins) {
        super(VaelithStructures.KINGDOM_GROUND.get(), 1, box(origin, ground, contents));
        this.origin = origin;
        this.district = district;
        this.quarter = quarter;
        this.ground = ground;
        this.contents = contents;
        this.style = style;
        this.palette = palette;
        this.twins = twins;
    }

    public KingdomGroundPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_GROUND.get(), tag);
        this.origin = BlockPos.of(tag.getLong("Origin"));
        this.district = tag.getInt("District");
        this.quarter = tag.getString("Quarter");
        this.ground = KingdomGround.load(tag.getCompound("Ground"));
        this.contents = Contents.CODEC.parse(NbtOps.INSTANCE, tag.get("Contents")).getOrThrow(false, Constants.LOG::error);
        this.style = Style.CODEC.parse(NbtOps.INSTANCE, tag.get("Style")).getOrThrow(false, Constants.LOG::error);
        this.palette = tag.getString("Palette");
        this.twins = tag.getString("Twins");
    }

    public static KingdomGroundPiece of(BlockPos origin, KingdomLayout layout, Details details, int district, Style style, String palette) {
        return of(origin, layout, details, district, style, palette, "");
    }

    static KingdomGroundPiece of(BlockPos origin, KingdomLayout layout, Details details, int district, Style style, String palette, String twins) {
        Rect bounds = layout.ground().bounds(district).inflate(MARGIN);
        return new KingdomGroundPiece(origin, district, layout.quarter(district), layout.ground().crop(bounds), Contents.of(layout, details, district), style, palette, twins);
    }

    private static BoundingBox box(BlockPos origin, KingdomGround ground, Contents contents) {
        BoundingBox box = flat(origin, ground.area(), 0)
                .encapsulate(flat(origin, ground.area(), ground.lowest() - KingdomCavern.FOUNDATION))
                .encapsulate(flat(origin, ground.area(), ground.highest() + HEADROOM));
        contents.hutPlot.ifPresent(plot -> box.encapsulate(flat(origin, plot.rect(), plot.level())));
        return box;
    }

    private static BoundingBox flat(BlockPos origin, Rect rect, int level) {
        return BoundingBox.fromCorners(origin.offset(rect.minX(), level, rect.minZ()), origin.offset(rect.maxX(), level, rect.maxZ()));
    }

    public BlockPos origin() {
        return origin;
    }

    public KingdomGround ground() {
        return ground;
    }

    public Contents contents() {
        return contents;
    }

    @Override
    public String palette() {
        return palette;
    }

    @Override
    public String twins() {
        return twins;
    }

    public boolean owns(int x, int z) {
        return ground.kind(x, z) != Kind.ROCK && ground.quarter(x, z) == district;
    }

    public Optional<BoundingBox> square() {
        return contents.market.map(market -> flat(origin, market.square(), market.level()));
    }

    public List<Place> stalls() {
        return contents.market.stream().flatMap(market -> market.stalls().stream()
                .map(stall -> new Place(flat(origin, stall.rect(), market.level()), KingdomStructure.rotation(stall.turns())))).toList();
    }

    public Optional<Place> hutPlot() {
        return contents.hutPlot.map(plot -> new Place(flat(origin, plot.rect(), plot.level()), KingdomStructure.rotation(plot.turns())));
    }

    public Map<BlockPos, BlockState> footings() {
        return Brush.record(origin, this::footings);
    }

    public Map<BlockPos, BlockState> stallRemains() {
        return Brush.record(origin, this::stallRemains);
    }

    @Override
    public String quarter() {
        return quarter;
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        return Brush.placeholders(origin, wanted, brush -> draw(ground.area(), brush));
    }

    @Override
    public List<BlockPos> deadLights() {
        return Brush.deadLights(origin, brush -> draw(ground.area(), brush));
    }

    @Override
    public Map<BlockPos, Gap> gaps() {
        Map<BlockPos, BlockState> dead = Brush.record(origin, brush -> gardenWalls(brush, false));
        Map<BlockPos, Gap> gaps = new HashMap<>();
        Brush.record(origin, brush -> gardenWalls(brush, true)).forEach((pos, whole) -> {
            BlockState left = dead.getOrDefault(pos, Blocks.AIR.defaultBlockState());
            if (left != whole) {
                gaps.put(pos, new Gap(left, whole));
            }
        });
        return gaps;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Origin", origin.asLong());
        tag.putInt("District", district);
        tag.putString("Quarter", quarter);
        tag.put("Ground", ground.save());
        tag.put("Contents", Contents.CODEC.encodeStart(NbtOps.INSTANCE, contents).getOrThrow(false, Constants.LOG::error));
        tag.put("Style", Style.CODEC.encodeStart(NbtOps.INSTANCE, style).getOrThrow(false, Constants.LOG::error));
        tag.putString("Palette", palette);
        tag.putString("Twins", twins);
    }

    @Override
    public void postProcess(
            WorldGenLevel level,
            StructureManager structureManager,
            ChunkGenerator generator,
            RandomSource random,
            BoundingBox box,
            ChunkPos chunkPos,
            BlockPos pivot
    ) {
        Rect area = new Rect(box.minX() - origin.getX(), box.minZ() - origin.getZ(), box.maxX() - origin.getX(), box.maxZ() - origin.getZ());
        draw(area, Brush.onto(level, origin, box, palette, twins));
    }

    private void draw(Rect area, Brush brush) {
        Rect all = ground.area();
        for (int x = Math.max(area.minX(), all.minX()); x <= Math.min(area.maxX(), all.maxX()); x++) {
            for (int z = Math.max(area.minZ(), all.minZ()); z <= Math.min(area.maxZ(), all.maxZ()); z++) {
                if (owns(x, z)) {
                    lay(brush, x, z, ground.kind(x, z), ground.level(x, z));
                }
            }
        }
        contents.stars.ifPresent(stars -> stars(brush, stars));
        headstones(area, brush);
        Rect near = area.inflate(Niche.BAY);
        contents.niches.stream().filter(niche -> near.contains(niche.at().x(), niche.at().z())).forEach(niche -> niche(brush, niche));
        style.roads.growth().map(growth -> Brush.block(growth.block()).setValue(BlockStateProperties.DOWN, true))
                .ifPresent(patch -> contents.growth.stream().filter(at -> area.contains(at.x(), at.z())).forEach(at -> brush.put(at.x(), ground.level(at.x(), at.z()), at.z(), patch)));
        footings(brush);
        stallRemains(brush);
        contents.statues.forEach(statue -> statue(brush, statue));
        contents.brackets.forEach(fire -> fire(brush, fire));
        contents.lamps.forEach(lamp -> lamp(brush, lamp));
    }

    private void lay(Brush brush, int x, int z, Kind kind, int y) {
        switch (kind) {
            case ROCK, BARE -> {
            }
            case CHASM -> {
                brush.put(x, y - 2, z, Brush.block(style.bed.get(0)));
                brush.put(x, y - 1, z, ember(x, z));
            }
            case WATER -> {
                brush.put(x, y - 1, z, bed(x, z));
                flood(brush, x, z, y, surface());
                style.roads.quay().filter(quay -> isUnderAPost(x, z)).ifPresent(quay -> brush.put(x, y, z, Brush.block(quay.light())));
            }
            case POOL -> pool(brush, x, z, y);
            case BRIDGE -> bridge(brush, x, z, y);
            default -> {
                retain(brush, x, z, y, kind == Kind.STEPS);
                brush.put(x, y - 1, z, Brush.block(paving(x, z, kind)));
                furnish(brush, x, z, kind, y);
            }
        }
    }

    private void furnish(Brush brush, int x, int z, Kind kind, int y) {
        switch (kind) {
            case STEPS -> ground.stairFacing(x, z).ifPresent(side -> brush.put(x, y, z, stair(Brush.block(style.roads.stair()), side)));
            case PARAPET -> rail(brush, x, z, y, (x + z) % POST_EVERY == 0, isOpen(x, z) ? style.roads.railing() : Optional.empty());
            case QUAY -> style.roads.quay().ifPresent(quay -> kerb(brush, x, z, y, quay));
            case INFILL -> screen(brush, x, z, y, INFILL_HEIGHT, 2);
            case HIGH_WALL -> screen(brush, x, z, y, HIGH_WALL_HEIGHT, 1);
            case LOW_WALL -> style.roads.gardenWall().ifPresentOrElse(wall -> gardenWall(brush, x, z, y, wall, false), () -> screen(brush, x, z, y, 1, 0));
            case PATH -> {
                if (isDoorway(x, z)) {
                    brush.put(x, y + LINTEL_HEIGHT, z, VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState());
                    brush.put(x, y + LINTEL_HEIGHT + 1, z, VaelithBlocks.PLACEHOLDER_TRIM_SLAB.get().defaultBlockState());
                }
            }
            case GARDEN -> {
                if (touches(x, z, KERBED)) {
                    brush.put(x, y, z, VaelithBlocks.PLACEHOLDER_SLAB.get().defaultBlockState());
                } else if (roll(PLANT_SALT, x, z) < DEAD_BUSHES) {
                    brush.put(x, y, z, Blocks.DEAD_BUSH.defaultBlockState());
                }
            }
            case GRAVE -> grave(brush, x, z, y);
            default -> {
            }
        }
    }

    private ResourceLocation paving(int x, int z, Kind kind) {
        ResourceLocation laid = laid(x, z, kind);
        return style.roads.worn().filter(worn -> worn.from().equals(laid) && kind.is(Trait.WALKABLE) && roll(WORN_SALT, x, z) < wear(x, z, worn.shares())).map(RoadSet.Worn::to).orElse(laid);
    }

    private double wear(int x, int z, List<Double> shares) {
        return shares.get(IntStream.range(0, shares.size() - 1).filter(in -> isNear(x, z, in + 1, OFF_THE_PAVING)).findFirst().orElse(shares.size() - 1));
    }

    private ResourceLocation laid(int x, int z, Kind kind) {
        RoadSet roads = style.roads;
        return switch (kind) {
            case AVENUE, BRIDGE, GATE -> avenue(x, z);
            case PLAZA -> contents.market.stream().flatMap(market -> market.stalls().stream()).anyMatch(stall -> stall.rect().contains(x, z)) ? street(x, z) : plaza(x, z);
            case ARCADE -> x % 2 == 0 && (x + z) % 4 == 0 ? roads.plaza().line() : roads.plaza().floor();
            case STREET, PATH, QUAY -> street(x, z);
            case PORTAL -> roads.plaza().floor();
            case GARDEN, GRAVE -> BuiltInRegistries.BLOCK.getKey(patch(SOIL_SALT, x, z) < ROOTED ? Blocks.ROOTED_DIRT : Blocks.COARSE_DIRT);
            case STEPS, WALL, PARAPET -> roads.beam();
            default -> RoadSet.pick(roads.court(), patch(COURT_SALT, x, z));
        };
    }

    private ResourceLocation street(int x, int z) {
        return RoadSet.pick(style.roads.street(), patch(STREET_SALT, x, z));
    }

    private ResourceLocation plaza(int x, int z) {
        Point from = contents.market.stream().flatMap(market -> contents.lamps.stream().map(Lamp::at).filter(lamp -> market.square().contains(lamp.x(), lamp.z())))
                .filter(lamp -> ground.level(x, z) == ground.level(lamp.x(), lamp.z())).findFirst().orElse(new Point(0, 0));
        return (x - from.x()) % GRID == 0 || (z - from.z()) % GRID == 0 ? style.roads.plaza().line() : style.roads.plaza().floor();
    }

    private ResourceLocation avenue(int x, int z) {
        int[] far = IntStream.range(0, 4).map(side -> roadway(x, z, side)).toArray();
        boolean alongX = far[1] + far[3] > far[0] + far[2];
        int before = far[alongX ? 2 : 1];
        return style.roads.avenue().block(before, before + far[alongX ? 0 : 3] + 1);
    }

    private int roadway(int x, int z, int side) {
        Point here = new Point(x, z);
        return (int) IntStream.rangeClosed(1, ROADWAY_SCAN).mapToObj(far -> here.step(side, far)).takeWhile(at -> ROADWAY.contains(ground.kind(at.x(), at.z()))).count();
    }

    private BlockState bed(int x, int z) {
        double noise = KingdomCavern.noise(BED_SALT, origin.getX() + x, origin.getZ() + z, BED_CELL);
        int pick = noise > EMBERS ? 2 : noise > 0 ? 1 : 0;
        return Brush.block(style.bed.get(Math.min(pick, style.bed.size() - 1)));
    }

    private BlockState ember(int x, int z) {
        if (style.bed.size() <= LAVA) {
            return bed(x, z);
        }
        double noise = KingdomCavern.noise(BED_SALT, origin.getX() + x, origin.getZ() + z, BED_CELL);
        int pick = noise <= GLOWING || isNear(x, z, SAFE_FROM_LAVA, CROSSINGS) ? noise > 0 ? 1 : 0
                : noise > MOLTEN && !isNear(x, z, 1, BANKS) ? LAVA : MAGMA;
        return Brush.block(style.bed.get(pick));
    }

    private boolean isNear(int x, int z, int far, Set<Kind> kinds) {
        for (int dx = -far; dx <= far; dx++) {
            for (int dz = -far; dz <= far; dz++) {
                if (kinds.contains(ground.kind(x + dx, z + dz))) {
                    return true;
                }
            }
        }
        return false;
    }

    private int surface() {
        return contents.waterLevel.orElseThrow();
    }

    private static void flood(Brush brush, int x, int z, int bottom, int top) {
        for (int y = top - 1; y >= bottom; y--) {
            brush.put(x, y, z, WATER);
        }
    }

    private void pool(Brush brush, int x, int z, int y) {
        BlockState beam = Brush.block(style.roads.beam());
        brush.put(x, y - POOL_DEPTH - 1, z, beam);
        if (sides(x, z).allMatch(at -> ground.kind(at.x(), at.z()) == Kind.POOL)) {
            flood(brush, x, z, y - POOL_DEPTH, y);
        } else {
            brush.put(x, y - 2, z, beam);
            brush.put(x, y - 1, z, VaelithBlocks.PLACEHOLDER_TRIM.get().defaultBlockState());
        }
    }

    private void stars(Brush brush, BedStars stars) {
        BlockState dark = Brush.block(style.bed.get(0));
        int disc = stars.darkens() * stars.darkens() + 1;
        stars.all().stream().map(Star::at).flatMap(star -> CityGlow.around(star, stars.darkens()).filter(at -> Mth.square(at.x() - star.x()) + Mth.square(at.z() - star.z()) <= disc))
                .filter(at -> ground.kind(at.x(), at.z()) == Kind.WATER).forEach(at -> brush.put(at.x(), ground.level(at.x(), at.z()) - 1, at.z(), dark));
        stars.all().forEach(star -> {
            Point at = star.at();
            int bed = ground.level(at.x(), at.z()) - (ground.kind(at.x(), at.z()) == Kind.POOL ? POOL_DEPTH : 0) - 1;
            brush.put(at.x(), bed, at.z(), Brush.block(stars.block()).trySetValue(BlockStateProperties.LIT, star.lit()));
        });
    }

    private void bridge(Brush brush, int x, int z, int y) {
        BlockState beam = Brush.block(style.roads.beam());
        int bottom = floor(ground, x, z);
        int toEnd = IntStream.range(0, 4).filter(side -> !SPANNED.contains(beyond(x, z, side))).map(side -> span(ground, x, z, side) - 1).min().orElse(SPRING);
        int along = SPANNED.contains(beyond(x, z, 1)) || SPANNED.contains(beyond(x, z, 3)) ? z : x;
        brush.put(x, bottom - 1, z, bed(x, z));
        brush.put(x, y - 1, z, Brush.block(paving(x, z, Kind.BRIDGE)));
        brush.put(x, y - 2, z, beam);
        if (!wet(ground, x, z)) {
            for (int down = 0; down < SPRING - toEnd; down++) {
                brush.put(x, y - 3 - down, z, beam);
            }
            return;
        }
        if (Math.floorMod(along, PIER_EVERY) < 2) {
            for (int up = bottom; up < y - 2; up++) {
                brush.put(x, up, z, beam);
            }
        } else {
            flood(brush, x, z, bottom, Math.min(surface(), y - 2));
        }
        if (touches(x, z, SPANNED)) {
            rail(brush, x, z, y, along % PIER_EVERY == 0, Optional.empty());
        }
    }

    private boolean isOpen(int x, int z) {
        return Math.floorDiv(x + z, POST_EVERY) % 2 != 0 && touches(x, z, Set.of(Kind.CHASM));
    }

    private void rail(Brush brush, int x, int z, int y, boolean post, Optional<ResourceLocation> railing) {
        if (isUnderALamp(x, z)) {
            return;
        }
        if (post) {
            brush.put(x, y, z, Brush.block(style.roads.beam()));
            brush.put(x, y + 1, z, VaelithBlocks.PLACEHOLDER_TRIM_SLAB.get().defaultBlockState());
        } else {
            brush.put(x, y, z, Brush.block(railing.orElse(style.roads.parapet())));
        }
    }

    private boolean isUnderALamp(int x, int z) {
        return contents.lamps.stream().map(Lamp::at).anyMatch(new Point(x, z)::equals);
    }

    private void kerb(Brush brush, int x, int z, int y, RoadSet.Quay quay) {
        int along = Math.floorMod(x + z, KERB_EVERY);
        if (!isUnderALamp(x, z) && isKerb(x, z) && along != 1 && along != KERB_EVERY - 1) {
            brush.put(x, y, z, Brush.block(along == 0 ? quay.post() : quay.kerb()));
        }
    }

    private boolean isKerb(int x, int z) {
        return ground.kind(x, z) == Kind.QUAY && !ground.blocked(x, z) && touches(x, z, Set.of(Kind.WATER)) && !touches(x, z, MOUTHS);
    }

    private boolean isUnderAPost(int x, int z) {
        for (int dx = -PICKLES_OUT; dx <= PICKLES_OUT; dx++) {
            for (int dz = Math.abs(dx) - PICKLES_OUT; dz <= PICKLES_OUT - Math.abs(dx); dz++) {
                if ((dx + dz & 1) != 0 && Math.floorMod(x + dx + z + dz, KERB_EVERY) == 0 && isKerb(x + dx, z + dz)) {
                    return true;
                }
            }
        }
        return false;
    }

    private void retain(Brush brush, int x, int z, int y, boolean plain) {
        int lowest = sides(x, z).filter(at -> ground.kind(at.x(), at.z()) != Kind.ROCK).mapToInt(at -> floor(ground, at.x(), at.z())).min().orElse(y);
        for (int down = 1; y - 1 - down >= lowest; down++) {
            BlockState face = down > FOOTED ? Brush.block(style.bed.get(0))
                    : plain || down > FACED ? Brush.block(style.roads.beam())
                    : down == 1 ? VaelithBlocks.PLACEHOLDER_TRIM.get().defaultBlockState()
                    : (x + z) % PILLAR_EVERY == 0 ? VaelithBlocks.PLACEHOLDER_PILLAR.get().defaultBlockState()
                    : VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState();
            brush.put(x, y - 1 - down, z, face);
        }
    }

    private void screen(Brush brush, int x, int z, int y, int height, int footing) {
        for (int up = 0; up < height; up++) {
            brush.put(x, y + up, z, up < footing ? Brush.block(style.roads.beam()) : VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState());
        }
        brush.put(x, y + height, z, VaelithBlocks.PLACEHOLDER_TRIM_SLAB.get().defaultBlockState());
    }

    private void gardenWalls(Brush brush, boolean whole) {
        Rect all = ground.area();
        style.roads.gardenWall().ifPresent(wall -> CityBuilder.each(all, (x, z) -> {
            if (owns(x, z) && ground.kind(x, z) == Kind.LOW_WALL) {
                gardenWall(brush, x, z, ground.level(x, z), wall, whole);
            }
        }));
    }

    private void gardenWall(Brush brush, int x, int z, int y, RoadSet.GardenWall wall, boolean whole) {
        boolean post = Math.floorMod(x + z, wall.every()) == 0 || !isHeld(x, z, 0) && !isHeld(x, z, 1);
        boolean gone = !whole && !post && patch(RAIL_SALT, x, z) < wall.broken();
        int across = isHeld(x, z, 0) ? 1 : 0;
        brush.put(x, y, z, gone && isClear(x, z, across) && roll(FOOT_SALT, x, z) < FOOT_BROKEN ? stair(Brush.block(style.roads.stair()), across + 2 * (x + z)) : VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState());
        if (!gone) {
            brush.put(x, y + 1, z, post ? Brush.block(wall.post()) : wall.hedge().filter(hedge -> whole && hedge(x, z) < hedge.share()).map(hedge -> Brush.block(hedge.block())).orElseGet(() -> Brush.block(wall.rail())));
        }
    }

    private boolean isHeld(int x, int z, int side) {
        Point here = new Point(x, z);
        return IntStream.of(-1, 1).mapToObj(way -> here.step(side, way)).allMatch(at -> HOLDS_A_RAIL.contains(ground.kind(at.x(), at.z())));
    }

    private boolean isClear(int x, int z, int across) {
        Point here = new Point(x, z);
        return !touches(x, z, HOLDS_STAIRS) && IntStream.of(-1, 1).mapToObj(way -> here.step(across, way)).noneMatch(at -> ground.kind(at.x(), at.z()) == Kind.LOW_WALL);
    }

    private double hedge(int x, int z) {
        return KingdomCavern.hash01(HEDGE_SALT, Math.floorDiv(origin.getX() + x, HEDGE_LONG), Math.floorDiv(origin.getZ() + z, HEDGE_LONG));
    }

    private void niche(Brush brush, Niche niche) {
        int top = ground.level(niche.at().x(), niche.at().z()) - 3;
        int sill = Math.max(niche.foot() + 1, top - NICHE_TALL);
        BlockState wall = VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState();
        for (int far = 0; far <= Niche.BAY; far++) {
            Point at = niche.along(far);
            Point back = at.step(niche.side(), -1);
            boolean open = far >= Niche.OPEN_FROM && far <= Niche.OPEN_TO;
            for (int y = sill; y <= top; y++) {
                if (open) {
                    brush.put(back.x(), y, back.z(), wall);
                }
                brush.put(at.x(), y, at.z(), far % Niche.BAY == 0 ? VaelithBlocks.PLACEHOLDER_PILLAR.get().defaultBlockState() : !open ? wall : y < top ? Blocks.CAVE_AIR.defaultBlockState() : arch(niche, far));
            }
        }
        Point middle = niche.along(Niche.BAY / 2);
        style.roads.nicheLight().filter(light -> niche.light() && sill < top)
                .ifPresent(light -> brush.put(middle.x(), sill, middle.z(), Brush.block(light).trySetValue(BlockStateProperties.LIT, false)));
    }

    private static BlockState arch(Niche niche, int far) {
        return far == Niche.OPEN_FROM || far == Niche.OPEN_TO
                ? stair(VaelithBlocks.PLACEHOLDER_STAIRS.get().defaultBlockState().setValue(BlockStateProperties.HALF, Half.TOP), niche.side() + (far == Niche.OPEN_FROM ? 3 : 1))
                : VaelithBlocks.PLACEHOLDER_SLAB.get().defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP);
    }

    private boolean isDoorway(int x, int z) {
        return IntStream.of(0, 1).anyMatch(side -> meetsHighWall(x, z, side) && meetsHighWall(x, z, side + 2));
    }

    private boolean meetsHighWall(int x, int z, int side) {
        Point here = new Point(x, z);
        return IntStream.rangeClosed(1, WIDEST_DOOR).mapToObj(far -> here.step(side, far)).map(at -> ground.kind(at.x(), at.z()))
                .filter(kind -> kind != Kind.PATH).findFirst().filter(kind -> kind == Kind.HIGH_WALL).isPresent();
    }

    private void grave(Brush brush, int x, int z, int y) {
        if (roll(CANDLE_SALT, x, z) < GRAVE_CANDLES) {
            brush.put(x, y, z, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3));
        }
    }

    private void headstones(Rect area, Brush brush) {
        Rect near = area.inflate(HEADSTONE_REACH);
        Rect all = ground.area();
        for (int x = Math.max(near.minX(), all.minX()); x <= Math.min(near.maxX(), all.maxX()); x++) {
            for (int z = Math.max(near.minZ(), all.minZ()); z <= Math.min(near.maxZ(), all.maxZ()); z++) {
                for (int head = 1; head <= 2 && ground.kind(x, z) == Kind.GRAVE && owns(x, z); head++) {
                    if (isHeadOfGrave(x, z, head)) {
                        headstone(brush, x, z, ground.level(x, z), head);
                        break;
                    }
                }
            }
        }
    }

    private void headstone(Brush brush, int x, int z, int y, int head) {
        Rotation rotation = KingdomStructure.rotation(head + 2);
        List<List<RoadSet.Stone>> stones = style.roads.headstones();
        if (stones.isEmpty()) {
            brush.put(x, y, z, VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState());
            return;
        }
        for (RoadSet.Stone part : stones.get(stone(new Point(x, z), head, stones.size()))) {
            BlockPos off = part.pos().rotate(rotation);
            brush.putLoose(x + off.getX(), y + off.getY(), z + off.getZ(), Brush.block(part.block()).rotate(rotation));
        }
    }

    private int stone(Point at, int head, int stones) {
        int own = (int) (roll(HEADSTONE_SALT, at.x(), at.z()) * stones);
        return IntStream.rangeClosed(1, ROW_OF_GRAVES).mapToObj(far -> at.step(head + 1, far)).filter(near -> isHeadOfGrave(near.x(), near.z(), head)).findFirst()
                .filter(before -> stone(before, head, stones) == own).map(before -> (own + 1) % stones).orElse(own);
    }

    private boolean isHeadOfGrave(int x, int z, int head) {
        Point here = new Point(x, z);
        return !isGrave(here.step(head, 1)) && isGrave(here.step(head, -1)) && IntStream.of(-1, 1).allMatch(side -> isGrave(here.step(head + 1, side)) && !isGrave(here.step(head + 1, 2 * side)));
    }

    private boolean isGrave(Point at) {
        return ground.kind(at.x(), at.z()) == Kind.GRAVE;
    }

    private void footings(Brush brush) {
        contents.hutPlot.ifPresent(plot -> footings(brush, plot));
    }

    private void footings(Brush brush, HutPlot plot) {
        Rect rect = plot.rect();
        boolean frontAlongX = (plot.turns() & 1) == 0;
        int wide = frontAlongX ? rect.sizeX() : rect.sizeZ();
        int deep = frontAlongX ? rect.sizeZ() : rect.sizeX();
        for (int x = rect.minX(); x <= rect.maxX(); x++) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                int in = behindFront(rect, plot.turns(), x, z);
                int across = frontAlongX ? x - rect.minX() : z - rect.minZ();
                boolean wall = in == 1 && Math.abs(across - wide / 2) > 1 || in > 0 && (in == deep - 1 || across == 0 || across == wide - 1);
                double pick = roll(FOOTING_SALT, x, z);
                if (!wall || pick > FOOTINGS) {
                    continue;
                }
                brush.put(x, plot.level(), z, pick < 0.5 ? Brush.block(style.roads.beam()) : stair(Brush.block(style.roads.stair()), x + z));
                if (pick < 0.12) {
                    brush.put(x, plot.level() + 1, z, Brush.block(style.roads.parapet()));
                }
            }
        }
    }

    private void stallRemains(Brush brush) {
        contents.market.ifPresent(market -> market.stalls().forEach(stall -> stallRemains(brush, stall, market.level())));
    }

    private void stallRemains(Brush brush, Stall stall, int y) {
        Rect rect = stall.rect();
        Set<Point> hanging = hanging(rect);
        BlockState slab = Blocks.DARK_OAK_SLAB.defaultBlockState();
        for (int x = rect.minX(); x <= rect.maxX(); x++) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                int in = behindFront(rect, stall.turns(), x, z);
                int along = (stall.turns() & 1) == 0 ? x - rect.minX() : z - rect.minZ();
                if (roll(ROOF_SALT, x, z) < ROOF_LEFT) {
                    brush.put(x, hanging.contains(new Point(x, z)) ? y + STALL_POST : y, z, slab);
                }
                if (in == 0 && along % 2 == 1 || in == rect.sizeX() - 1 && along == 1) {
                    brush.put(x, y, z, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
                } else if (in == 0 && along == rect.sizeX() / 2) {
                    brush.put(x, y, z, stair(Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HALF, Half.TOP), stall.turns()));
                }
                for (int up = 0; isCorner(rect, x, z) && up < postLeft(x, z); up++) {
                    brush.put(x, y + up, z, Blocks.DARK_OAK_FENCE.defaultBlockState());
                }
            }
        }
    }

    private Set<Point> hanging(Rect rect) {
        Set<Point> hanging = new HashSet<>();
        Deque<Point> next = new ArrayDeque<>();
        for (int x : new int[]{rect.minX(), rect.maxX()}) {
            for (int z : new int[]{rect.minZ(), rect.maxZ()}) {
                if (postLeft(x, z) == STALL_POST) {
                    next.add(new Point(x, z));
                }
            }
        }
        while (!next.isEmpty()) {
            Point at = next.poll();
            boolean edge = at.x() == rect.minX() || at.x() == rect.maxX() || at.z() == rect.minZ() || at.z() == rect.maxZ();
            if (edge && rect.contains(at.x(), at.z()) && roll(ROOF_SALT, at.x(), at.z()) < ROOF_LEFT && hanging.add(at)) {
                sides(at.x(), at.z()).forEach(next::add);
            }
        }
        return hanging;
    }

    private static boolean isCorner(Rect rect, int x, int z) {
        return (x == rect.minX() || x == rect.maxX()) && (z == rect.minZ() || z == rect.maxZ());
    }

    private int postLeft(int x, int z) {
        return (int) IntStream.range(0, STALL_POST).takeWhile(up -> roll(POST_SALT, x, z + up) < POST_LEFT).count();
    }

    private void statue(Brush brush, Statue statue) {
        int x = statue.at().x();
        int z = statue.at().z();
        int y = ground.level(x, z);
        BlockState lower = VaelithBlocks.PLACEHOLDER_STATUE.get().defaultBlockState().setValue(StatueBlock.FACING, Direction.from2DDataValue(statue.turns()));
        brush.put(x, y, z, Brush.block(style.roads.beam()));
        brush.put(x, y + 1, z, lower);
        brush.put(x, y + 2, z, lower.setValue(StatueBlock.HALF, DoubleBlockHalf.UPPER));
    }

    static void fire(Brush brush, Fire fire) {
        brush.put(fire.at().x(), fire.y(), fire.at().z(), VaelithBlocks.PLACEHOLDER_TRIM_SLAB.get().defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
        brush.put(fire.at().x(), fire.y() + 1, fire.at().z(), VaelithBlocks.PLACEHOLDER_BRAZIER.get().defaultBlockState().setValue(BlockStateProperties.LIT, fire.lit()));
    }

    private void lamp(Brush brush, Lamp lamp) {
        Rotation rotation = KingdomStructure.rotation(lamp.turns());
        int foot = ground.level(lamp.at().x(), lamp.at().z());
        for (Part part : style.lamp) {
            BlockPos off = part.pos().rotate(rotation);
            brush.putLoose(lamp.at().x() + off.getX(), foot + off.getY(), lamp.at().z() + off.getZ(), part.block().rotate(rotation).trySetValue(BlockStateProperties.LIT, lamp.lit()));
        }
    }

    static BlockState stair(BlockState state, int side) {
        return state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.from2DDataValue(side & 3));
    }

    static int behindFront(Rect rect, int side, int x, int z) {
        return switch (side & 3) {
            case 1 -> x - rect.minX();
            case 2 -> z - rect.minZ();
            case 3 -> rect.maxX() - x;
            default -> rect.maxZ() - z;
        };
    }

    static int floor(KingdomGround ground, int x, int z) {
        Point at = under(ground, x, z);
        return ground.level(at.x(), at.z());
    }

    static boolean wet(KingdomGround ground, int x, int z) {
        Point at = under(ground, x, z);
        return ground.kind(at.x(), at.z()).is(Trait.WET);
    }

    private static Point under(KingdomGround ground, int x, int z) {
        Point here = new Point(x, z);
        if (ground.kind(x, z) != Kind.BRIDGE) {
            return here;
        }
        return IntStream.range(0, 4).mapToObj(side -> here.step(side, span(ground, x, z, side)))
                .filter(at -> SPANNED.contains(ground.kind(at.x(), at.z()))).findFirst().orElse(here);
    }

    private static int span(KingdomGround ground, int x, int z, int side) {
        Point at = new Point(x, z);
        int far = 0;
        while (ground.kind(at.x(), at.z()) == Kind.BRIDGE) {
            at = at.step(side, 1);
            far++;
        }
        return far;
    }

    private Kind beyond(int x, int z, int side) {
        Point end = new Point(x, z).step(side, span(ground, x, z, side));
        return ground.kind(end.x(), end.z());
    }

    private boolean touches(int x, int z, Set<Kind> kinds) {
        return kinds.contains(ground.kind(x, z + 1)) || kinds.contains(ground.kind(x - 1, z)) || kinds.contains(ground.kind(x, z - 1)) || kinds.contains(ground.kind(x + 1, z));
    }

    private static Stream<Point> sides(int x, int z) {
        Point here = new Point(x, z);
        return IntStream.range(0, 4).mapToObj(side -> here.step(side, 1));
    }

    private double roll(long salt, int x, int z) {
        return KingdomCavern.hash01(salt, origin.getX() + x, origin.getZ() + z);
    }

    private double patch(long salt, int x, int z) {
        return KingdomCavern.hash01(salt, origin.getX() + x >> 1, origin.getZ() + z >> 1);
    }
}
