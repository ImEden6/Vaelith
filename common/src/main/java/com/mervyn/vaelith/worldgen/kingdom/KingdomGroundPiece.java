package com.mervyn.vaelith.worldgen.kingdom;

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
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class KingdomGroundPiece extends StructurePiece implements Mendable {

    private static final int HEADROOM = 8;
    private static final Set<Kind> ROADWAY = EnumSet.of(Kind.AVENUE, Kind.BRIDGE, Kind.GATE, Kind.STEPS);
    private static final Set<Kind> KERBED = EnumSet.of(Kind.STREET, Kind.QUAY, Kind.PATH, Kind.AVENUE);
    private static final Set<Kind> SPANNED = EnumSet.of(Kind.CHASM, Kind.WATER);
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
    private static final double EMBERS = 0.38;
    private static final double ROOTED = 0.25;
    private static final double DEAD_BUSHES = 0.05;
    private static final double GRAVE_CANDLES = 0.06;
    private static final double FOOTINGS = 0.75;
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

    public record Contents(List<Lamp> lamps, List<Statue> statues, List<Fire> brackets, Optional<Integer> waterLevel, Optional<Market> market, Optional<HutPlot> hutPlot) {
        public static final Codec<Contents> CODEC = RecordCodecBuilder.create(i -> i.group(
                Lamp.CODEC.listOf().fieldOf("lamps").forGetter(Contents::lamps),
                Statue.CODEC.listOf().fieldOf("statues").forGetter(Contents::statues),
                Fire.CODEC.listOf().fieldOf("brackets").forGetter(Contents::brackets),
                Codec.INT.optionalFieldOf("water_level").forGetter(Contents::waterLevel),
                Market.CODEC.optionalFieldOf("market").forGetter(Contents::market),
                HutPlot.CODEC.optionalFieldOf("hut_plot").forGetter(Contents::hutPlot)
        ).apply(i, Contents::new));

        public static Contents of(KingdomLayout layout, int district) {
            KingdomGround ground = layout.ground();
            boolean landmark = district == KingdomGround.LANDMARK;
            return new Contents(
                    layout.lamps().stream().filter(lamp -> ground.quarter(lamp.at().x(), lamp.at().z()) == district).toList(),
                    layout.statues().stream().filter(statue -> ground.quarter(statue.at().x(), statue.at().z()) == district).toList(),
                    landmark ? layout.brackets() : List.of(),
                    layout.waterLevel(),
                    landmark ? Optional.of(layout.market()) : Optional.empty(),
                    landmark ? Optional.of(layout.hutPlot()) : Optional.empty()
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

    public KingdomGroundPiece(BlockPos origin, int district, String quarter, KingdomGround ground, Contents contents, Style style, String palette) {
        super(VaelithStructures.KINGDOM_GROUND.get(), 1, box(origin, ground, contents));
        this.origin = origin;
        this.district = district;
        this.quarter = quarter;
        this.ground = ground;
        this.contents = contents;
        this.style = style;
        this.palette = palette;
    }

    public KingdomGroundPiece(CompoundTag tag) {
        super(VaelithStructures.KINGDOM_GROUND.get(), tag);
        this.origin = BlockPos.of(tag.getLong("Origin"));
        this.district = tag.getInt("District");
        this.quarter = tag.getString("Quarter");
        this.ground = KingdomGround.load(tag.getCompound("Ground"));
        this.contents = Contents.CODEC.parse(NbtOps.INSTANCE, tag.get("Contents")).getOrThrow();
        this.style = Style.CODEC.parse(NbtOps.INSTANCE, tag.get("Style")).getOrThrow();
        this.palette = tag.getString("Palette");
    }

    public static KingdomGroundPiece of(BlockPos origin, KingdomLayout layout, int district, Style style, String palette) {
        Rect bounds = layout.ground().bounds(district).inflate(1);
        return new KingdomGroundPiece(origin, district, layout.quarter(district), layout.ground().crop(bounds), Contents.of(layout, district), style, palette);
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

    public String palette() {
        return palette;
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
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Origin", origin.asLong());
        tag.putInt("District", district);
        tag.putString("Quarter", quarter);
        tag.put("Ground", ground.save());
        tag.put("Contents", Contents.CODEC.encodeStart(NbtOps.INSTANCE, contents).getOrThrow());
        tag.put("Style", Style.CODEC.encodeStart(NbtOps.INSTANCE, style).getOrThrow());
        tag.putString("Palette", palette);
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
        draw(area, Brush.onto(level, origin, box, palette));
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
            case CHASM -> brush.put(x, y - 1, z, bed(x, z));
            case WATER -> {
                brush.put(x, y - 1, z, bed(x, z));
                flood(brush, x, z, y, surface());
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
            case PARAPET -> rail(brush, x, z, y, (x + z) % POST_EVERY == 0);
            case INFILL -> screen(brush, x, z, y, INFILL_HEIGHT, 2);
            case HIGH_WALL -> screen(brush, x, z, y, HIGH_WALL_HEIGHT, 1);
            case LOW_WALL -> screen(brush, x, z, y, 1, 0);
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
        brush.put(x, y - 3, z, beam);
        if (sides(x, z).allMatch(at -> ground.kind(at.x(), at.z()) == Kind.POOL)) {
            flood(brush, x, z, y - 2, y);
        } else {
            brush.put(x, y - 2, z, beam);
            brush.put(x, y - 1, z, VaelithBlocks.PLACEHOLDER_TRIM.get().defaultBlockState());
        }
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
            rail(brush, x, z, y, along % PIER_EVERY == 0);
        }
    }

    private void rail(Brush brush, int x, int z, int y, boolean post) {
        if (post) {
            brush.put(x, y, z, Brush.block(style.roads.beam()));
            brush.put(x, y + 1, z, VaelithBlocks.PLACEHOLDER_TRIM_SLAB.get().defaultBlockState());
        } else {
            brush.put(x, y, z, Brush.block(style.roads.parapet()));
        }
    }

    private void retain(Brush brush, int x, int z, int y, boolean plain) {
        int lowest = sides(x, z).filter(at -> ground.kind(at.x(), at.z()) != Kind.ROCK).mapToInt(at -> floor(ground, at.x(), at.z())).min().orElse(y);
        for (int down = 1; y - 1 - down >= lowest; down++) {
            BlockState face = down > FOOTED ? Brush.block(style.bed.getFirst())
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

    private boolean isDoorway(int x, int z) {
        return IntStream.of(0, 1).anyMatch(side -> meetsHighWall(x, z, side) && meetsHighWall(x, z, side + 2));
    }

    private boolean meetsHighWall(int x, int z, int side) {
        Point here = new Point(x, z);
        return IntStream.rangeClosed(1, WIDEST_DOOR).mapToObj(far -> here.step(side, far)).map(at -> ground.kind(at.x(), at.z()))
                .filter(kind -> kind != Kind.PATH).findFirst().filter(kind -> kind == Kind.HIGH_WALL).isPresent();
    }

    private void grave(Brush brush, int x, int z, int y) {
        for (int head = 1; head <= 2; head++) {
            if (isHeadOfGrave(x, z, head)) {
                double pick = roll(HEADSTONE_SALT, x, z);
                brush.put(x, y, z, VaelithBlocks.PLACEHOLDER_WALL.get().defaultBlockState());
                brush.put(x, y + 1, z, pick < 0.4 ? stair(VaelithBlocks.PLACEHOLDER_STAIRS.get().defaultBlockState(), head)
                        : pick < 0.7 ? VaelithBlocks.PLACEHOLDER_PARAPET.get().defaultBlockState() : VaelithBlocks.PLACEHOLDER_SLAB.get().defaultBlockState());
                return;
            }
        }
        if (roll(CANDLE_SALT, x, z) < GRAVE_CANDLES) {
            brush.put(x, y, z, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3));
        }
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
            brush.put(lamp.at().x() + off.getX(), foot + off.getY(), lamp.at().z() + off.getZ(), part.block().rotate(rotation).trySetValue(BlockStateProperties.LIT, lamp.lit()));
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
        return sides(x, z).anyMatch(at -> kinds.contains(ground.kind(at.x(), at.z())));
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
