package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRuinPiece;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Land;
import com.mervyn.vaelith.worldgen.kingdom.StairPlanner.Spot;
import com.mervyn.vaelith.worldgen.kingdom.WayUp;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Corner;
import com.mervyn.vaelith.worldgen.kingdom.WayUp.Shift;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.kingdom;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class RuinGameTests {

    private static final int SEA = 40;
    private static final int LAND = 50;
    private static final int CAVERN = 10;
    private static final int TUNNEL = 21;
    private static final int DROP = 40;
    private static final int APART = 256;
    private static final int AWAY = -20_000;
    private static final int DEEP_PIT = 45;
    private static final int HEADROOM = 3;
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();

    private enum Shape {
        FLAT(false) {
            @Override
            int top(int x, int z) {
                return LAND;
            }
        },
        SLOPE(false) {
            @Override
            int top(int x, int z) {
                return LAND - Math.floorDiv(x * 6 + 10, 21);
            }
        },
        STEEP(false) {
            @Override
            int top(int x, int z) {
                return LAND - Math.floorDiv(z * 10 + 10, 21);
            }
        },
        BUMPS(false) {
            @Override
            int top(int x, int z) {
                return LAND + (int) Math.round(1.6 * Math.sin(x / 3.1) * Math.sin(z / 2.7));
            }
        },
        SHORE(true) {
            @Override
            int top(int x, int z) {
                return SEA + Math.max(-5, Math.min(4, (int) Math.floor(0.5 - 0.6 * (x + 4))));
            }
        },
        OPEN_SEA(true) {
            @Override
            int top(int x, int z) {
                return SEA - 24;
            }
        },
        PITS(true) {
            @Override
            int top(int x, int z) {
                boolean isUnsampled = x % 2 != 0 && z % 4 != 0 && Math.max(Math.abs(x), Math.abs(z)) < 9;
                return SEA - (isUnsampled ? DEEP_PIT : 12);
            }
        };

        private final boolean isWet;

        Shape(boolean isWet) {
            this.isWet = isWet;
        }

        abstract int top(int x, int z);
    }

    private record Site(ServerLevel level, String city, Shape shape, BlockPos middle, Spot spot, WayUp way, KingdomRuinPiece piece, CompoundTag undrawn) {

        KingdomRuinPiece loaded(CompoundTag saved) {
            return (KingdomRuinPiece) piece.getType().load(StructurePieceSerializationContext.fromLevel(level), saved);
        }

        int top(int x, int z) {
            return shape.top(x - middle.getX(), z - middle.getZ());
        }

        BoundingBox box() {
            BoundingBox box = piece.getBoundingBox();
            return new BoundingBox(box.minX(), SEA - DEEP_PIT - 2, box.minZ(), box.maxX(), box.maxY(), box.maxZ());
        }

        List<ChunkPos> chunks() {
            BoundingBox box = piece.getBoundingBox();
            return new ArrayList<>(ChunkPos.rangeClosed(new ChunkPos(new BlockPos(box.minX(), 0, box.minZ())), new ChunkPos(new BlockPos(box.maxX(), 0, box.maxZ()))).toList());
        }

        BlockPos toWorld(BlockPos cell) {
            return StructureTemplate.calculateRelativePosition(new StructurePlaceSettings().setRotation(piece.getRotation()), cell).offset(piece.templatePosition());
        }

        boolean isShaft(BlockPos pos, int reach) {
            BlockPos foot = spot.stairs().foot();
            return Math.max(Math.abs(pos.getX() - foot.getX()), Math.abs(pos.getZ() - foot.getZ())) <= way.spiral().inside() / 2 + reach;
        }

        Map<BlockPos, BlockState> template() {
            StructureTemplate template = level.getStructureManager().getOrCreate(way.ruin().template());
            Map<BlockPos, BlockState> cells = new HashMap<>();
            for (Block block : BuiltInRegistries.BLOCK) {
                template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), block, false).forEach(info -> cells.put(info.pos(), info.state()));
            }
            return cells;
        }
    }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (String city : PALETTES) {
            for (Shape shape : Shape.values()) {
                int number = tests.size();
                tests.add(test("ruin_stands_" + city + "_" + shape.name().toLowerCase(), FLOOR, 200, helper -> {
                    stands(helper, site(helper, city, shape, number % 4, number));
                    helper.succeed();
                }));
            }
            add(tests, city, "ruin_lights_up", RuinGameTests::lightsUp);
            add(tests, city, "ruin_fells_whole_trees", RuinGameTests::fellsWholeTrees);
            add(tests, city, "ruin_mends_what_a_neighbour_spills", RuinGameTests::mendsWhatANeighbourSpills);
            add(tests, city, "ruin_dams_a_pond", RuinGameTests::damsAPond);
        }
        return tests;
    }

    private static void add(List<TestFunction> tests, String city, String name, BiConsumer<GameTestHelper, Site> body) {
        int number = tests.size();
        tests.add(test(name + "_" + city, FLOOR, 400, helper -> body.accept(helper, site(helper, city, Shape.FLAT, number % 4, number))));
    }

    private static Site site(GameTestHelper helper, String city, Shape shape, int side, int number) {
        ServerLevel level = helper.getLevel();
        WayUp all = kingdom(level, city).wayUp().orElseThrow();
        WayUp way = new WayUp(all.ruin(), all.approach(), all.footings(), all.ground(), all.fallen(), all.glows(), all.spiral(), all.lamps(), all.passage(), new Shift(1, Optional.empty(), 0, 1));
        Vec3i size = level.getStructureManager().getOrCreate(way.ruin().template()).getSize();
        KingdomCavern cavern = new KingdomCavern(kingdom(level, city).city().cavern(), CAVERN, CAVERN, CAVERN, 1, 0, 0, List.of());
        Portal portal = new Portal(new Point(0, 0).step(side, CAVERN), 0, side, TUNNEL);
        Point shaft = portal.at().step(side, TUNNEL + 2 + way.spiral().inside() / 2);
        for (int more = 0; more < 4 * way.spiral().rise(); more++) {
            BlockPos center = new BlockPos(number * APART, (shape.isWet ? SEA : LAND) - DROP - more, AWAY);
            BlockPos middle = center.offset(shaft.x(), 0, shaft.z());
            Land land = new Land() {
                @Override
                public int surface(int x, int z) {
                    return Math.max(bed(x, z), shape.isWet ? SEA + 1 : Integer.MIN_VALUE);
                }

                @Override
                public int bed(int x, int z) {
                    return shape.top(x - middle.getX(), z - middle.getZ()) + 1;
                }

                @Override
                public int seaLevel() {
                    return SEA + 1;
                }
            };
            Optional<Spot> spot = StairPlanner.plan(way, size, cavern, portal, center, land);
            if (spot.isPresent()) {
                KingdomRuinPiece piece = new KingdomRuinPiece(level.getStructureManager(), level.registryAccess(), way, spot.get(), center, Constants.MOD_ID + ":palette/" + city);
                Site site = new Site(level, city, shape, middle, spot.get(), way, piece, piece.createTag(StructurePieceSerializationContext.fromLevel(level)));
                lay(site);
                return site;
            }
        }
        throw new IllegalStateException("no spot for a ruin on " + shape);
    }

    private static void lay(Site site) {
        ServerLevel level = site.level;
        List<ChunkPos> chunks = site.chunks();
        ChunkPos.rangeClosed(new ChunkPos(chunks.get(0).x - 1, chunks.get(0).z - 1), new ChunkPos(chunks.get(chunks.size() - 1).x + 1, chunks.get(chunks.size() - 1).z + 1)).forEach(at -> {
            LevelChunk chunk = level.getChunk(at.x, at.z);
            chunk.clearAllBlockEntities();
            for (int i = 0; i < chunk.getSections().length; i++) {
                LevelChunkSection section = chunk.getSection(i);
                int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
                BlockPos.betweenClosedStream(0, 0, 0, 15, 15, 15).forEach(cell -> section.setBlockState(cell.getX(), cell.getY(), cell.getZ(), wild(site, at.getBlockX(cell.getX()), bottom + cell.getY(), at.getBlockZ(cell.getZ())), false));
                SectionPos where = SectionPos.of(at, chunk.getSectionYFromSectionIndex(i));
                level.getChunkSource().getLightEngine().updateSectionStatus(where, section.hasOnlyAir());
                level.getChunkSource().getLightEngine().queueSectionData(LightLayer.BLOCK, where, new DataLayer());
            }
            Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE));
        });
    }

    private static BlockState wild(Site site, int x, int y, int z) {
        int top = site.top(x, z);
        BlockPos at = new BlockPos(x, y, z);
        BlockPos foot = site.spot.stairs().foot();
        int floor = site.spot.floor();
        if (site.isShaft(at, 1) && y >= foot.getY() && y <= floor) {
            boolean isWall = !site.isShaft(at, 0) && y < floor;
            boolean isCore = site.isShaft(at, -site.way.spiral().lane());
            if (isWall || isCore || y == floor && isLastLanding(site, x - foot.getX(), z - foot.getZ())) {
                return Blocks.STONE_BRICKS.defaultBlockState();
            }
            if (y < floor) {
                return Blocks.CAVE_AIR.defaultBlockState();
            }
        }
        boolean isWet = site.shape.isWet && top < SEA;
        if (y > top) {
            return isWet && y <= SEA ? WATER : !isWet && y == top + 1 && Math.floorMod(x * 7 + z * 13, 5) == 0 ? Blocks.GRASS.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        return (y < top - 3 ? Blocks.STONE : isWet ? Blocks.SAND : y == top ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState();
    }

    private static boolean isLastLanding(Site site, int x, int z) {
        Corner corner = site.spot.stairs().landingAfter(site.spot.stairs().drop() / site.way.spiral().rise());
        Direction one = Direction.from2DDataValue(corner.ordinal());
        Direction other = one.getClockWise();
        int half = site.way.spiral().core() / 2;
        int along = x * one.getStepX() + z * one.getStepZ();
        int across = x * other.getStepX() + z * other.getStepZ();
        return Math.min(along, across) > half && Math.max(along, across) <= half + site.way.spiral().lane();
    }

    private static void draw(Site site, KingdomRuinPiece piece, List<ChunkPos> chunks) {
        ServerLevel level = site.level;
        for (ChunkPos at : chunks) {
            BoundingBox box = new BoundingBox(at.getMinBlockX(), level.getMinBuildHeight(), at.getMinBlockZ(), at.getMaxBlockX(), level.getMaxBuildHeight() - 1, at.getMaxBlockZ());
            piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(at.toLong()), box, at, box.getCenter());
        }
    }

    private static Map<BlockPos, BlockState> states(Site site) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos.betweenClosedStream(site.box()).forEach(pos -> {
            BlockState state = site.level.getBlockState(pos);
            if (!state.isAir()) {
                states.put(pos.immutable(), state);
            }
        });
        return states;
    }

    private static void stands(GameTestHelper helper, Site site) {
        List<ChunkPos> chunks = site.chunks();
        draw(site, site.piece, chunks);
        Map<BlockPos, BlockState> world = states(site);
        List<BlockPos> floating = floating(site, world);
        helper.assertTrue(floating.isEmpty(), floating.size() + " blocks float, " + named(site, world, floating));
        List<BlockPos> open = hollow(site, world);
        helper.assertTrue(open.isEmpty(), open.size() + " holes under the floor, " + named(site, world, open));
        List<BlockPos> leaks = leaks(site, world);
        helper.assertTrue(leaks.isEmpty(), "water runs into " + leaks.size() + " cells, " + named(site, world, leaks));
        List<String> left = world.values().stream().map(state -> BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()).filter(name -> name.startsWith("placeholder_")).distinct().toList();
        helper.assertTrue(left.isEmpty(), "placeholders left: " + left);
        Set<BlockPos> burning = lamps(world, true);
        helper.assertTrue(!burning.isEmpty() && burning.equals(staysLit(site)), burning.size() + " lamps burn, wanted " + staysLit(site));
        helper.assertTrue(lamps(world, false).equals(Set.copyOf(site.piece.deadLights())), lamps(world, false).size() + " dark lamps, but the piece names " + site.piece.deadLights().size());
        helper.assertTrue(walksIn(site, world), "no way in for somebody 2 wide and " + HEADROOM + " high");

        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(site.level);
        CompoundTag saved = site.piece.createTag(context);
        KingdomRuinPiece loaded = site.loaded(saved);
        helper.assertTrue(loaded.createTag(context).equals(saved) && loaded.deadLights().equals(site.piece.deadLights()) && loaded.glows().equals(site.piece.glows()), "the ruin changed in a save");
        lay(site);
        Collections.shuffle(chunks, new Random(chunks.get(0).toLong()));
        draw(site, site.loaded(site.undrawn), chunks);
        Map<BlockPos, BlockState> shuffled = states(site);
        List<BlockPos> changed = Stream.concat(world.keySet().stream(), shuffled.keySet().stream()).distinct().filter(pos -> world.get(pos) != shuffled.get(pos)).toList();
        helper.assertTrue(changed.isEmpty(), changed.size() + " blocks depend on the order of the chunks or changed in a save, " + named(site, shuffled, changed));
    }

    private static String named(Site site, Map<BlockPos, BlockState> world, List<BlockPos> cells) {
        return cells.stream().sorted().limit(5).map(pos -> pos.subtract(site.piece.templatePosition()).toShortString() + " " + world.get(pos)).toList() + " turned " + site.piece.getRotation();
    }

    private static boolean isThin(BlockState state) {
        return state.getBlock() instanceof BushBlock || state.is(Blocks.WATER);
    }

    private static List<BlockPos> floating(Site site, Map<BlockPos, BlockState> world) {
        Set<BlockPos> held = world.entrySet().stream().filter(cell -> !isThin(cell.getValue())).map(Map.Entry::getKey).collect(Collectors.toCollection(HashSet::new));
        Deque<BlockPos> open = new ArrayDeque<>(held.stream().filter(pos -> pos.getY() == site.box().minY()).toList());
        held.removeAll(open);
        while (!open.isEmpty()) {
            BlockPos at = open.poll();
            for (Direction side : Direction.values()) {
                if (held.remove(at.relative(side))) {
                    open.add(at.relative(side));
                }
            }
        }
        return List.copyOf(held);
    }

    private static List<BlockPos> hollow(Site site, Map<BlockPos, BlockState> world) {
        return floor(site).stream().filter(pos -> !site.isShaft(pos, 1))
                .flatMap(pos -> IntStream.range(Math.min(site.top(pos.getX(), pos.getZ()), pos.getY()), pos.getY()).mapToObj(pos::atY))
                .filter(pos -> !world.containsKey(pos) || !world.get(pos).blocksMotion() || !world.get(pos).isSolidRender(site.level, pos)).toList();
    }

    private static List<BlockPos> leaks(Site site, Map<BlockPos, BlockState> world) {
        return world.entrySet().stream().filter(cell -> !cell.getValue().getFluidState().isEmpty()).flatMap(cell -> Direction.stream().filter(side -> side != Direction.UP).map(cell.getKey()::relative))
                .filter(pos -> site.box().isInside(pos) && !world.containsKey(pos)).distinct().toList();
    }

    private static Set<BlockPos> lamps(Map<BlockPos, BlockState> world, boolean lit) {
        return world.entrySet().stream().filter(cell -> cell.getValue().hasProperty(BlockStateProperties.LIT) && cell.getValue().getValue(BlockStateProperties.LIT) == lit).map(Map.Entry::getKey).collect(Collectors.toSet());
    }

    private static Set<BlockPos> staysLit(Site site) {
        return site.level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).get(site.way.ruin().template().withPrefix("lights_out/")).list().stream()
                .filter(LightsOutProcessor.class::isInstance).flatMap(out -> ((LightsOutProcessor) out).staysLit().stream()).map(site::toWorld).collect(Collectors.toSet());
    }

    private static boolean isOpen(Map<BlockPos, BlockState> world, BlockPos pos) {
        BlockState state = world.get(pos);
        return state == null || isThin(state) || state.getBlock() instanceof VineBlock || state.getBlock() instanceof LightBlock;
    }

    private static boolean fits(Map<BlockPos, BlockState> world, BlockPos pos) {
        List<BlockPos> feet = List.of(pos, pos.east(), pos.south(), pos.south().east());
        return feet.stream().allMatch(foot -> IntStream.range(0, HEADROOM).allMatch(up -> isOpen(world, foot.above(up))))
                && (feet.stream().anyMatch(foot -> !isOpen(world, foot.below())) || world.getOrDefault(pos, Blocks.AIR.defaultBlockState()).is(Blocks.WATER) && !world.containsKey(pos.above()));
    }

    private static boolean walksIn(Site site, Map<BlockPos, BlockState> world) {
        BlockPos entrance = site.piece.entrance();
        BlockPos foot = site.spot.stairs().foot();
        Direction out = site.piece.getRotation().rotate(Direction.SOUTH);
        Deque<BlockPos> open = new ArrayDeque<>();
        BlockPos.betweenClosedStream(new BoundingBox(entrance.relative(out, 14)).inflatedBy(1)).map(BlockPos::immutable)
                .flatMap(pos -> IntStream.rangeClosed(-16, 16).mapToObj(pos::above)).filter(pos -> fits(world, pos)).forEach(open::add);
        Set<BlockPos> seen = new HashSet<>(open);
        boolean passedTheDoor = false;
        boolean isThere = false;
        while (!open.isEmpty()) {
            BlockPos at = open.poll();
            passedTheDoor |= at.distManhattan(entrance) <= 2;
            isThere |= at.getY() == site.spot.floor() + 1 && isLastLanding(site, at.getX() - foot.getX(), at.getZ() - foot.getZ()) && isLastLanding(site, at.getX() + 1 - foot.getX(), at.getZ() + 1 - foot.getZ());
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int up = -1; up <= 1; up++) {
                    BlockPos to = at.relative(side).above(up);
                    if (fits(world, to) && seen.add(to)) {
                        open.add(to);
                    }
                }
            }
        }
        return passedTheDoor && isThere;
    }

    private static Set<BlockPos> floor(Site site) {
        return site.template().entrySet().stream().filter(cell -> cell.getKey().getY() == 0 && !cell.getValue().isAir()).map(cell -> site.toWorld(cell.getKey())).collect(Collectors.toSet());
    }

    private static IntStream brightness(Site site, List<BlockPos> cells) {
        site.chunks().forEach(at -> TemplateGameTests.lightUp(site.level, at.getWorldPosition()));
        return cells.stream().mapToInt(pos -> site.level.getBrightness(LightLayer.BLOCK, pos));
    }

    private static void lightsUp(GameTestHelper helper, Site site) {
        ServerLevel level = site.level;
        draw(site, site.piece, site.chunks());
        Set<BlockPos> dark = lamps(states(site), false);
        Set<BlockPos> free = site.piece.glows().stream().map(glow -> glow.pos()).filter(level::isEmptyBlock).collect(Collectors.toSet());
        List<BlockPos> floor = floor(site).stream().map(BlockPos::above).filter(level::isEmptyBlock).toList();
        int before = brightness(site, floor).sum();
        QuarterState quarter = new QuarterState("landmark", "landmark", site.spot.stairs().foot(), List.of(), site.piece.deadLights(), List.of(), Set.of(), site.piece.glows(), List.of());
        site.chunks().forEach(at -> KingdomRevival.applyQuarterPass(level, level.getChunk(at.x, at.z), quarter, true));
        Map<BlockPos, BlockState> revived = states(site);
        helper.assertTrue(lamps(revived, false).isEmpty(), lamps(revived, false).size() + " lamps of " + dark.size() + " stay dark, " + named(site, revived, List.copyOf(lamps(revived, false))));
        helper.assertTrue(lamps(revived, true).containsAll(dark), "lamps got lost");
        helper.assertTrue(!free.isEmpty() && free.stream().allMatch(pos -> level.getBlockState(pos).is(Blocks.LIGHT)), "glows are missing");
        int after = brightness(site, floor).sum();
        int darkest = brightness(site, floor).min().orElseThrow();
        helper.assertTrue(after > before && darkest > 0, "light on the floor went from " + before + " to " + after + " over " + floor.size() + " cells, the darkest has " + darkest);
        helper.succeed();
    }

    private static Set<BlockPos> plant(Site site, BlockPos foot) {
        Map<BlockPos, BlockState> tree = new HashMap<>();
        BlockPos.betweenClosedStream(foot.offset(-2, 3, -2), foot.offset(2, 6, 2)).forEach(pos -> tree.put(pos.immutable(), Blocks.OAK_LEAVES.defaultBlockState()));
        IntStream.range(0, 6).forEach(up -> tree.put(foot.above(up), Blocks.OAK_LOG.defaultBlockState()));
        IntStream.range(1, 5).forEach(up -> tree.put(foot.offset(3, up, 0), Blocks.VINE.defaultBlockState().setValue(VineBlock.WEST, true)));
        tree.forEach((pos, state) -> put(site, pos, state));
        return tree.keySet();
    }

    private static void put(Site site, BlockPos pos, BlockState state) {
        site.level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    private static void fellsWholeTrees(GameTestHelper helper, Site site) {
        BoundingBox stone = site.piece.stone();
        int margin = site.way.ground().margin();
        BlockPos middle = stone.getCenter().atY(LAND + 1);
        List<ChunkPos> chunks = site.chunks();
        draw(site, site.piece, chunks);
        Map<BlockPos, BlockState> bare = states(site);
        for (int round = 0; round < 2; round++) {
            lay(site);
            Set<BlockPos> felled = Stream.of(middle.offset(4, 0, 4), new BlockPos(stone.minX() - margin, LAND + 1, middle.getZ()), new BlockPos(middle.getX(), LAND + 1, stone.maxZ() + 2))
                    .flatMap(foot -> plant(site, foot).stream()).collect(Collectors.toSet());
            Set<BlockPos> stays = plant(site, new BlockPos(stone.minX() - margin - 8, LAND + 1, middle.getZ() + 6));
            Map<BlockPos, BlockState> planted = states(site);
            draw(site, site.loaded(site.undrawn), chunks);
            Map<BlockPos, BlockState> cleared = states(site);
            List<BlockPos> left = felled.stream().filter(pos -> cleared.get(pos) != bare.get(pos) && cleared.containsKey(pos))
                    .filter(pos -> !(cleared.get(pos).is(Blocks.VINE) && cleared.get(pos).canSurvive(site.level, pos))).toList();
            helper.assertTrue(left.isEmpty(), left.size() + " bits of a tree are left, " + named(site, cleared, left));
            helper.assertTrue(stays.stream().allMatch(pos -> cleared.get(pos) == planted.get(pos)), "the ruin cut a tree beside it");
            Collections.reverse(chunks);
        }
        helper.succeed();
    }

    private static void mendsWhatANeighbourSpills(GameTestHelper helper, Site site) {
        ServerLevel level = site.level;
        BoundingBox stone = site.piece.stone();
        List<ChunkPos> chunks = site.chunks();
        draw(site, site.piece, chunks);
        Map<BlockPos, BlockState> clean = states(site);
        lay(site);
        Set<BlockPos> floor = floor(site);
        ChunkPos late = chunks.stream().filter(at -> floor.stream().noneMatch(pos -> at.equals(new ChunkPos(pos))))
                .max(Comparator.comparingLong(at -> floor.stream().filter(pos -> at.getChessboardDistance(new ChunkPos(pos)) == 1).count())).orElseThrow();
        KingdomRuinPiece early = site.loaded(site.undrawn);
        draw(site, early, chunks.stream().filter(at -> !at.equals(late)).toList());
        List<BlockPos> spilt = BlockPos.betweenClosedStream(stone.minX(), stone.minY() - 1, stone.minZ(), stone.maxX(), stone.minY() + 8, stone.maxZ()).map(BlockPos::immutable)
                .filter(pos -> late.getChessboardDistance(new ChunkPos(pos)) == 1 && !site.isShaft(pos, 1)).toList();
        List<BlockPos> inside = spilt.stream().filter(pos -> floor.contains(pos.atY(site.spot.floor()))).toList();
        BlockPos snowy = inside.stream().filter(pos -> pos.getY() == site.spot.floor() + 1 && !clean.containsKey(pos)).findFirst().orElseThrow();
        inside.stream().filter(pos -> !pos.equals(snowy)).forEach(pos -> put(site, pos, (clean.containsKey(pos) ? Blocks.LAVA : Blocks.OAK_LEAVES).defaultBlockState()));
        put(site, snowy, Blocks.SNOW.defaultBlockState());
        draw(site, site.loaded(early.createTag(StructurePieceSerializationContext.fromLevel(level))), List.of(late));
        Map<BlockPos, BlockState> mended = states(site);
        helper.assertTrue(mended.remove(snowy) == Blocks.SNOW.defaultBlockState(), "the redraw swept the snow off");
        List<BlockPos> wrong = Stream.concat(clean.keySet().stream(), mended.keySet().stream()).distinct().filter(pos -> clean.get(pos) != mended.get(pos)).toList();
        helper.assertTrue(wrong.isEmpty(), wrong.size() + " cells of " + inside.size() + " aren't mended, " + named(site, mended, wrong));
        helper.succeed();
    }

    private static void damsAPond(GameTestHelper helper, Site site) {
        BoundingBox stone = site.piece.stone();
        BlockPos.betweenClosedStream(stone.minX() - 3, LAND - 1, stone.minZ() + 2, stone.minX() + 1, site.spot.floor() + 2, stone.minZ() + 8).map(BlockPos::immutable)
                .forEach(pos -> put(site, pos, (pos.getX() % 2 == 0 ? Blocks.LAVA : Blocks.WATER).defaultBlockState()));
        draw(site, site.piece, site.chunks());
        Map<BlockPos, BlockState> world = states(site);
        List<BlockPos> wet = world.keySet().stream().filter(pos -> !world.get(pos).getFluidState().isEmpty()).toList();
        helper.assertTrue(wet.isEmpty(), wet.size() + " cells of the pond are left, " + named(site, world, wet));
        helper.succeed();
    }
}
