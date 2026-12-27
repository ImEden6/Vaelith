package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Spot;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Step;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Approach;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Fallen;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Footings;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Ground;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Piers;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public class KingdomRuinPiece extends TemplateStructurePiece implements Mendable {

    private static final TagKey<Block> CLEARED = TagKey.create(Registries.BLOCK, new ResourceLocation(Constants.MOD_ID, "cleared_for_ruins"));
    private static final int SIZE = SectionPos.SECTION_SIZE;
    private static final int WIDEST_TREE = SIZE / 2;
    private static final int SIDES = 1;
    private static final int CORNERS = 3;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();

    private final Map<ChunkPos, int[]> grounds = new ConcurrentHashMap<>();
    private final String palette;
    private final Rect shaft;
    private final BlockPos entrance;
    private final Ground ground;
    private final Footings footings;
    private final Optional<Approach> approach;
    private final List<Step> steps;
    private final List<Fallen> fallen;
    private final List<Integer> lies;
    private final List<Glow> glows;
    private final Optional<Integer> surface;

    public KingdomRuinPiece(StructureTemplateManager templates, RegistryAccess access, WayUp way, Spot spot, BlockPos center, String palette) {
        super(VaelithStructures.KINGDOM_RUIN.get(), 6, templates, way.ruin().template(), way.ruin().template().toString(),
                settings(access, way.ruin().template(), KingdomStructure.rotation(spot.turns()), palette),
                KingdomBuildingPiece.anchor(templates, way.ruin().template(), KingdomStructure.rotation(spot.turns()),
                        center.getX() + spot.ruin().minX(), spot.floor(), center.getZ() + spot.ruin().minZ()));
        BlockPos foot = spot.stairs().foot();
        this.palette = palette;
        this.shaft = Rect.centered(foot.getX(), foot.getZ(), way.spiral().inside(), way.spiral().inside()).inflate(1);
        this.entrance = toWorld(way.ruin().entrance());
        this.ground = way.ground();
        this.footings = way.footings();
        this.approach = way.approach();
        this.steps = spot.approach();
        this.fallen = way.fallen();
        this.lies = spot.fallen();
        this.surface = spot.surface();
        this.glows = way.glows().stream().map(glow -> glow.moved(toWorld(glow.pos()))).toList();
        this.boundingBox = box();
    }

    public KingdomRuinPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(VaelithStructures.KINGDOM_RUIN.get(), tag, context.structureTemplateManager(),
                id -> settings(context.registryAccess(), id, Rotation.valueOf(tag.getString("Rot")), tag.getString("Palette")));
        this.palette = tag.getString("Palette");
        this.shaft = Rect.CODEC.parse(NbtOps.INSTANCE, tag.get("Shaft")).getOrThrow(false, Constants.LOG::error);
        this.entrance = BlockPos.of(tag.getLong("Entrance"));
        this.ground = Ground.CODEC.parse(NbtOps.INSTANCE, tag.get("Ground")).getOrThrow(false, Constants.LOG::error);
        this.footings = Footings.CODEC.parse(NbtOps.INSTANCE, tag.get("Footings")).getOrThrow(false, Constants.LOG::error);
        this.approach = StrictCodecs.optional(Approach.CODEC, "Approach").codec().parse(NbtOps.INSTANCE, tag).getOrThrow(false, Constants.LOG::error);
        this.steps = Step.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Steps")).getOrThrow(false, Constants.LOG::error);
        this.fallen = Fallen.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Fallen")).getOrThrow(false, Constants.LOG::error);
        this.lies = Arrays.stream(tag.getIntArray("Lies")).boxed().toList();
        this.glows = Glow.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("Glows")).getOrThrow(false, Constants.LOG::error);
        this.surface = tag.contains("Surface") ? Optional.of(tag.getInt("Surface")) : Optional.empty();
        CompoundTag read = tag.getCompound("Grounds");
        read.getAllKeys().forEach(chunk -> grounds.put(new ChunkPos(Long.parseLong(chunk)), read.getIntArray(chunk)));
        this.boundingBox = box();
    }

    private static StructurePlaceSettings settings(RegistryAccess access, ResourceLocation template, Rotation rotation, String palette) {
        return KingdomBuildingPiece.dead(access, template, rotation, palette).setKnownShape(true);
    }

    private BoundingBox box() {
        BoundingBox stone = stone();
        BoundingBox all = BoundingBox.encapsulatingPositions(Stream.concat(Stream.of(new BlockPos(stone.minX(), stone.minY(), stone.minZ()), new BlockPos(stone.maxX(), stone.maxY(), stone.maxZ())), steps.stream().map(Step::at)).toList()).orElseThrow();
        int lowest = Math.min(all.minY() - footings.deepest(), surface.map(water -> water - footings.deepestInWater()).orElse(Integer.MAX_VALUE));
        return new BoundingBox(all.minX() - KingdomStairPiece.NEIGHBOURS, lowest, all.minZ() - KingdomStairPiece.NEIGHBOURS,
                all.maxX() + KingdomStairPiece.NEIGHBOURS, all.maxY(), all.maxZ() + KingdomStairPiece.NEIGHBOURS);
    }

    private BlockPos toWorld(BlockPos at) {
        return StructureTemplate.calculateRelativePosition(placeSettings, at).offset(templatePosition);
    }

    private BlockPos toCell(BlockPos at) {
        return at.subtract(templatePosition).rotate(KingdomStructure.rotation(-getRotation().ordinal()));
    }

    private int floor() {
        return templatePosition.getY();
    }

    private Rect site() {
        return new Rect(boundingBox.minX(), boundingBox.minZ(), boundingBox.maxX(), boundingBox.maxZ()).inflate(-KingdomStairPiece.NEIGHBOURS);
    }

    public BoundingBox stone() {
        return template.getBoundingBox(placeSettings, templatePosition);
    }

    public BlockPos entrance() {
        return entrance;
    }

    @Override
    public String quarter() {
        return KingdomLayout.LANDMARK;
    }

    @Override
    public String palette() {
        return palette;
    }

    @Override
    public Map<BlockPos, Block> placeholders(Set<Block> wanted) {
        return Map.of();
    }

    @Override
    public List<BlockPos> deadLights() {
        Set<BlockPos> burning = placeSettings.getProcessors().stream().filter(LightsOutProcessor.class::isInstance).map(LightsOutProcessor.class::cast).flatMap(out -> out.staysLit().stream()).collect(Collectors.toSet());
        Stream<BlockPos> standing = KingdomBuildingPiece.blocks(template).entrySet().stream().filter(cell -> cell.getValue().hasProperty(BlockStateProperties.LIT) && !burning.contains(cell.getKey())).map(Map.Entry::getKey);
        Stream<BlockPos> lying = IntStream.range(0, fallen.size()).boxed().flatMap(group -> fallen.get(group).parts().stream()
                .filter(part -> part.block().hasProperty(BlockStateProperties.LIT)).map(part -> part.pos().above(lies.get(group) - floor())));
        return Stream.concat(standing, lying).map(this::toWorld).sorted().toList();
    }

    @Override
    public List<Glow> glows() {
        return glows;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        super.addAdditionalSaveData(context, tag);
        tag.putString("Rot", placeSettings.getRotation().name());
        tag.putString("Palette", palette);
        tag.put("Shaft", Rect.CODEC.encodeStart(NbtOps.INSTANCE, shaft).getOrThrow(false, Constants.LOG::error));
        tag.putLong("Entrance", entrance.asLong());
        tag.put("Ground", Ground.CODEC.encodeStart(NbtOps.INSTANCE, ground).getOrThrow(false, Constants.LOG::error));
        tag.put("Footings", Footings.CODEC.encodeStart(NbtOps.INSTANCE, footings).getOrThrow(false, Constants.LOG::error));
        approach.ifPresent(strip -> tag.put("Approach", Approach.CODEC.encodeStart(NbtOps.INSTANCE, strip).getOrThrow(false, Constants.LOG::error)));
        tag.put("Steps", Step.CODEC.listOf().encodeStart(NbtOps.INSTANCE, steps).getOrThrow(false, Constants.LOG::error));
        tag.put("Fallen", Fallen.CODEC.listOf().encodeStart(NbtOps.INSTANCE, fallen).getOrThrow(false, Constants.LOG::error));
        tag.putIntArray("Lies", lies);
        surface.ifPresent(water -> tag.putInt("Surface", water));
        tag.put("Glows", Glow.CODEC.listOf().encodeStart(NbtOps.INSTANCE, glows).getOrThrow(false, Constants.LOG::error));
        CompoundTag read = new CompoundTag();
        grounds.forEach((chunk, heights) -> read.putIntArray(Long.toString(chunk.toLong()), heights));
        tag.put("Grounds", read);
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
        Map<BlockPos, BlockState> walls = KingdomBuildingPiece.blocks(template);
        List<ChunkPos> here = ChunkPos.rangeClosed(
                new ChunkPos(new BlockPos(Math.max(box.minX(), boundingBox.minX()), 0, Math.max(box.minZ(), boundingBox.minZ()))),
                new ChunkPos(new BlockPos(Math.min(box.maxX(), boundingBox.maxX()), 0, Math.min(box.maxZ(), boundingBox.maxZ())))).toList();
        here.forEach(chunk -> {
            grounds.put(chunk, grounds(level, chunk));
            new Drawing(level, chunk, walls, true).place(box);
        });
        ChunkPos.rangeClosed(chunkPos, 1)
                .filter(chunk -> !here.contains(chunk) && grounds.containsKey(chunk) && level.getChunk(chunk.x, chunk.z).getStatus().isOrAfter(ChunkStatus.FEATURES))
                .forEach(chunk -> new Drawing(level, chunk, walls, false).place(around(level, chunk)));
    }

    private static BoundingBox around(WorldGenLevel level, ChunkPos chunk) {
        return new BoundingBox(chunk.getMinBlockX(), level.getMinBuildHeight(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), level.getMaxBuildHeight() - 1, chunk.getMaxBlockZ());
    }

    private int[] grounds(WorldGenLevel level, ChunkPos chunk) {
        return IntStream.range(0, SIZE * SIZE).map(at -> ground(level, chunk.getBlockX(at % SIZE), chunk.getBlockZ(at / SIZE))).toArray();
    }

    private int ground(WorldGenLevel level, int x, int z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
        boolean isNear = site().inflate(ground.margin()).contains(x, z);
        while (at.getY() > level.getMinBuildHeight() && !isGround(level.getBlockState(at))) {
            if (isNear && at.getY() >= floor() && !level.getFluidState(at).isEmpty()) {
                return dammed(level, at);
            }
            at.move(Direction.DOWN);
        }
        return at.getY();
    }

    private int dammed(WorldGenLevel level, BlockPos.MutableBlockPos at) {
        int top = at.getY();
        while (!level.getFluidState(at).isEmpty()) {
            level.setBlock(at, Brush.block(footings.earth()), Brush.IN_PLACE);
            at.move(Direction.DOWN);
        }
        return top;
    }

    private static boolean isGround(BlockState state) {
        return state.blocksMotion() && !state.is(CLEARED);
    }

    private final class Drawing {

        private final WorldGenLevel level;
        private final ChunkPos chunk;
        private final Map<BlockPos, BlockState> walls;
        private final boolean isFirst;
        private final int sea = surface.map(water -> water - floor()).orElse(Integer.MIN_VALUE);
        private final Map<Point, Integer> tops = new HashMap<>();
        private final Map<BlockPos, BlockState> turf = new HashMap<>();
        private final Map<BlockPos, BlockState> cells = new HashMap<>();
        private final Set<BlockPos> own;
        private final BoundingBox near;
        private final Set<BlockPos> changed = new HashSet<>();

        private Drawing(WorldGenLevel level, ChunkPos chunk, Map<BlockPos, BlockState> walls, boolean isFirst) {
            this.level = level;
            this.chunk = chunk;
            this.walls = walls;
            this.isFirst = isFirst;
            this.near = around(level, chunk).inflatedBy(SIZE - 1);
            shape();
            clear();
            walls.forEach(this::put);
            footings();
            Map<Point, Integer> raised = surface.isPresent() ? shallows() : Map.of();
            approach.ifPresent(this::approach);
            IntStream.range(0, fallen.size()).forEach(group -> lay(fallen.get(group), lies.get(group) - floor(), raised));
            this.own = Stream.concat(walls.entrySet().stream().filter(cell -> !cell.getValue().isAir()).map(Map.Entry::getKey), cells.keySet().stream()).map(KingdomRuinPiece.this::toWorld).collect(Collectors.toSet());
        }

        private void put(BlockPos cell, BlockState state) {
            if (tops.containsKey(column(cell))) {
                boolean wet = cell.getY() <= sea;
                cells.put(cell, !wet ? state : state.isAir() ? WATER : state.trySetValue(BlockStateProperties.WATERLOGGED, true));
            }
        }

        private void fill(Point at, int from, int to, BlockState state) {
            for (int y = from; y <= to; y++) {
                put(new BlockPos(at.x(), y, at.z()), state);
            }
        }

        private static Point column(BlockPos cell) {
            return new Point(cell.getX(), cell.getZ());
        }

        private void shape() {
            List<Point> feet = walls.entrySet().stream().filter(cell -> cell.getKey().getY() == 0 && !cell.getValue().isAir()).map(cell -> column(cell.getKey())).toList();
            int[] heights = grounds.get(chunk);
            for (int at = 0; at < heights.length; at++) {
                BlockPos pos = new BlockPos(chunk.getBlockX(at % SIZE), heights[at], chunk.getBlockZ(at / SIZE));
                if (boundingBox.intersects(pos.getX(), pos.getZ(), pos.getX(), pos.getZ())) {
                    BlockPos land = toCell(pos);
                    Point column = column(land);
                    int top = Math.min(land.getY(), highest(column, feet));
                    tops.put(column, top);
                    if (top < land.getY()) {
                        fill(column, top + 1, land.getY(), AIR);
                        turf.put(pos.atY(top + floor()), level.getBlockState(pos));
                    }
                }
            }
        }

        private int highest(Point at, List<Point> feet) {
            int away = feet.stream().mapToInt(foot -> Math.max(Math.abs(foot.x() - at.x()), Math.abs(foot.z() - at.z()))).min().orElse(0);
            int bank = away == 0 ? Integer.MAX_VALUE : ground.uphill().map(first -> first + away - 1).orElse(Integer.MAX_VALUE);
            return ground.cuts().stream().filter(cut -> cut.over().contains(at.x(), at.z())).mapToInt(WayUp.Cut::highest).reduce(bank, Math::min);
        }

        private Stream<Map.Entry<BlockPos, BlockState>> base() {
            return walls.entrySet().stream().filter(cell -> cell.getKey().getY() == 0 && tops.containsKey(column(cell.getKey())));
        }

        private void clear() {
            base().map(cell -> column(cell.getKey())).forEach(at -> fill(at, 1, tops.get(at) + 1, AIR));
        }

        private void footings() {
            base().filter(cell -> !cell.getValue().isAir() && !shaft.contains(toWorld(cell.getKey()).getX(), toWorld(cell.getKey()).getZ())).forEach(cell -> {
                Point at = column(cell.getKey());
                boolean isEarth = tops.get(at) >= sea && isEarthy(cell.getValue());
                fill(at, tops.get(at) - 1, -1, Brush.block(isEarth ? footings.earth() : footings.stone()));
            });
            footings.piers().ifPresent(piers -> stand(piers, piers.top()));
        }

        private boolean isEarthy(BlockState state) {
            return footings.earthUnder().contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        }

        private List<Point> stand(Piers piers, int top) {
            List<Point> standing = piers.at().stream().filter(at -> tops.getOrDefault(at, Integer.MAX_VALUE) <= top).toList();
            standing.forEach(at -> {
                fill(at, tops.get(at), top, Brush.block(footings.stone()));
                fill(at, top + 1, top + 1, piers.cap());
            });
            return standing;
        }

        private Map<Point, Integer> shallows() {
            Map<Point, Integer> raised = new HashMap<>();
            footings.inWater().forEach(piers -> stand(piers, sea + piers.top()).forEach(at -> raised.put(at, sea + piers.top() + 1)));
            return raised;
        }

        private void approach(Approach strip) {
            Map<Point, Integer> levels = steps.stream().map(Step::at).map(KingdomRuinPiece.this::toCell).collect(Collectors.toMap(Drawing::column, BlockPos::getY));
            Set<Point> dug = steps.stream().filter(Step::dug).map(step -> column(toCell(step.at()))).collect(Collectors.toSet());
            for (int x = strip.from(); x <= strip.to(); x++) {
                boolean goesOn = true;
                for (int row = 0; goesOn && row < strip.rows(); row++) {
                    Point at = new Point(x, strip.first() + row);
                    goesOn = levels.containsKey(at);
                    if (tops.containsKey(at)) {
                        int land = tops.get(at);
                        int step = levels.getOrDefault(at, land);
                        fill(at, step + 1, Math.max(step, land) + strip.clear(), AIR);
                        if (goesOn) {
                            fill(at, land - 1, step - 1, Brush.block(strip.fill()));
                            fill(at, step, step, dug.contains(at) ? Brush.block(step >= sea ? strip.turf() : strip.fill()) : Brush.block(strip.step()));
                        }
                    }
                }
            }
        }

        private void lay(Fallen group, int lies, Map<Point, Integer> raised) {
            Point first = new Point(group.over().minX(), group.over().minZ());
            boolean isAlone = group.over().sizeX() * group.over().sizeZ() == 1;
            int ground = isAlone && tops.containsKey(first) ? raised.getOrDefault(first, Math.min(tops.get(first), group.highest().orElse(Integer.MAX_VALUE))) : lies;
            for (Part part : group.parts()) {
                BlockPos at = part.pos().above(ground);
                boolean drowns = at.getY() <= sea && (part.block().getBlock() instanceof BushBlock || isEarthy(part.block()));
                if (drowns || !group.digs() && isTaken(at)) {
                    return;
                }
                put(at, part.block().trySetValue(BlockStateProperties.LIT, false));
            }
        }

        private boolean isTaken(BlockPos at) {
            BlockState there = cells.getOrDefault(at, AIR);
            return at.getY() <= tops.getOrDefault(column(at), Integer.MIN_VALUE) || !there.isAir() && !there.is(Blocks.WATER) && !(there.getBlock() instanceof BushBlock);
        }

        private void place(BoundingBox box) {
            fell();
            if (isFirst) {
                turf.forEach(this::set);
            }
            cells.forEach((cell, state) -> {
                BlockPos pos = toWorld(cell);
                if (box.isInside(pos)) {
                    draw(pos, painted(cell, pos, state));
                }
            });
            cells.keySet().stream().map(KingdomRuinPiece.this::toWorld).filter(box::isInside).forEach(pos -> Brush.join(level, pos));
            loosen();
        }

        private BlockState painted(BlockPos cell, BlockPos pos, BlockState state) {
            StructureTemplate.StructureBlockInfo original = new StructureTemplate.StructureBlockInfo(cell, state, null);
            StructureTemplate.StructureBlockInfo current = new StructureTemplate.StructureBlockInfo(pos, state, null);
            for (StructureProcessor processor : placeSettings.getProcessors()) {
                current = processor.processBlock(level, templatePosition, templatePosition, original, current, placeSettings);
            }
            return current.state().rotate(getRotation());
        }

        private void draw(BlockPos pos, BlockState state) {
            BlockState now = level.getBlockState(pos);
            boolean isFrozen = !state.blocksMotion() && (now.is(BlockTags.SNOW) || now.is(BlockTags.ICE));
            if (isFirst ? now != state : !now.is(state.getBlock()) && !isFrozen) {
                set(pos, state);
            }
        }

        private void set(BlockPos pos, BlockState state) {
            level.setBlock(pos, state, Brush.IN_PLACE);
            changed.add(pos);
        }

        private void remove(BlockPos pos) {
            set(pos, level.getFluidState(pos).createLegacyBlock());
        }

        private void fell() {
            Rect site = site();
            Rect margin = site.inflate(ground.margin());
            Set<Point> dug = turf.keySet().stream().map(Drawing::column).collect(Collectors.toSet());
            Set<BlockPos> trunks = new HashSet<>();
            Set<BlockPos> felled = new HashSet<>();
            int[] heights = grounds.get(chunk);
            for (int at = 0; at < heights.length; at++) {
                Point column = new Point(chunk.getBlockX(at % SIZE), chunk.getBlockZ(at / SIZE));
                if (margin.contains(column.x(), column.z()) || dug.contains(column)) {
                    int highest = level.getHeight(Heightmap.Types.WORLD_SURFACE, column.x(), column.z());
                    for (int y = heights[at] + 1; y < highest; y++) {
                        BlockPos pos = new BlockPos(column.x(), y, column.z());
                        if (isTrunk(pos)) {
                            trunks.add(pos);
                        } else if (isLeaf(pos) && site.contains(column.x(), column.z()) && y <= boundingBox.maxY()) {
                            felled.add(pos);
                        }
                    }
                }
            }
            Rect widest = margin.inflate(WIDEST_TREE);
            trunks.addAll(spread(trunks, Integer.MAX_VALUE, CORNERS, pos -> widest.contains(pos.getX(), pos.getZ()) && isTrunk(pos)));
            Set<BlockPos> crown = spread(trunks, LeavesBlock.DECAY_DISTANCE - 1, SIDES, this::isLeaf);
            Set<BlockPos> beyond = spread(crown, LeavesBlock.DECAY_DISTANCE - 1, SIDES, this::isLeaf);
            Set<BlockPos> standing = spread(Stream.concat(crown.stream(), beyond.stream()).toList(), 1, SIDES, pos -> level.getBlockState(pos).is(BlockTags.LOGS) && !own.contains(pos) && !trunks.contains(pos));
            crown.removeAll(spread(standing, LeavesBlock.DECAY_DISTANCE - 1, SIDES, this::isLeaf));
            felled.addAll(trunks);
            felled.addAll(crown);
            felled.forEach(this::remove);
        }

        private boolean isTrunk(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            return state.is(CLEARED) && state.blocksMotion() && !(state.getBlock() instanceof LeavesBlock) && !own.contains(pos);
        }

        private boolean isLeaf(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            return state.is(CLEARED) && state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT);
        }

        private Set<BlockPos> spread(Collection<BlockPos> from, int steps, int reach, Predicate<BlockPos> through) {
            Set<BlockPos> found = new HashSet<>();
            Collection<BlockPos> edge = from;
            for (int step = 0; step < steps && !edge.isEmpty(); step++) {
                edge = edge.stream().flatMap(at -> beside(at, reach)).filter(at -> !found.contains(at) && through.test(at)).filter(found::add).toList();
            }
            return found;
        }

        private Stream<BlockPos> beside(BlockPos at, int reach) {
            return BlockPos.betweenClosedStream(at.offset(-1, -1, -1), at.offset(1, 1, 1)).filter(to -> near.isInside(to) && to.distManhattan(at) <= reach).map(BlockPos::immutable);
        }

        private void loosen() {
            Deque<BlockPos> loose = new ArrayDeque<>(changed);
            while (!loose.isEmpty()) {
                beside(loose.poll(), SIDES).filter(pos -> !own.contains(pos) && !level.getBlockState(pos).canSurvive(level, pos)).forEach(pos -> {
                    remove(pos);
                    loose.add(pos);
                });
            }
        }
    }

    @Override
    protected void handleDataMarker(String name, BlockPos pos, ServerLevelAccessor level, RandomSource random, BoundingBox box) {
    }
}
