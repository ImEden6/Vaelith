package com.mervyn.vaelith.worldgen.kingdom;

import com.google.common.collect.Lists;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import it.unimi.dsi.fastutil.shorts.ShortList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomGroundPieceTest {

    private static final Set<String> TRIM = Set.of("ancient_metal_bricks", "tarnished_ancient_metal_bricks");
    private static final Set<Kind> WAYS = Set.of(Kind.BRIDGE, Kind.STEPS, Kind.PATH);
    private static final Set<Kind> SOLID = Set.of(Kind.BUILDING, Kind.INFILL, Kind.ROCK);

    @Test
    void theChunksCanBeDrawnInAnyOrder() {
        List.of("dominion", "celestial").forEach(this::theChunksCanBeDrawnInAnyOrder);
    }

    private void theChunksCanBeDrawnInAnyOrder(String city) {
        KingdomLayout layout = CityWorld.planned(city, 3).orElseThrow();
        List<StructurePiece> pieces = CityWorld.pieces(layout, city);
        List<ChunkPos> order = new ArrayList<>(CityWorld.chunks(pieces));
        CityWorld first = drawn(pieces, order);
        CityWorld backwards = drawn(pieces, Lists.reverse(order));
        Collections.shuffle(order, new Random(7));
        CityWorld reloaded = drawn(pieces.stream().map(KingdomGroundPieceTest::reloaded).toList(), order);
        BoundingBox all = BoundingBox.encapsulatingBoxes(pieces.stream().map(StructurePiece::getBoundingBox).toList()).orElseThrow();
        for (BlockPos at : BlockPos.betweenClosed(all.minX(), all.minY(), all.minZ(), all.maxX(), all.maxY(), all.maxZ())) {
            BlockState wanted = first.block(at);
            assertSame(wanted, backwards.block(at), () -> "backwards at " + at);
            assertSame(wanted, reloaded.block(at), () -> "shuffled after a reload at " + at);
        }
    }

    private static CityWorld drawn(List<StructurePiece> pieces, List<ChunkPos> order) {
        return new CityWorld(at -> (at.x + 3 * at.z & 7) == 0 ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState()).draw(pieces, order);
    }

    private static StructurePiece reloaded(StructurePiece piece) {
        CompoundTag saved = piece.createTag(null);
        return piece instanceof KingdomCavernPiece ? new KingdomCavernPiece(saved) : piece instanceof KingdomWallPiece ? new KingdomWallPiece(saved) : new KingdomGroundPiece(saved);
    }

    @Test
    void stepsClimbInEveryTurn() {
        for (int turns = 0; turns < 4; turns++) {
            KingdomLayout layout = HandMadeCity.LAYOUT.turned(turns);
            KingdomGround ground = layout.ground();
            CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
            int[] steps = {0};
            KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
                if (ground.kind(x, z) != Kind.STEPS) {
                    return;
                }
                BlockState stair = world.at(x, ground.level(x, z), z);
                Direction up = stair.getValue(StairBlock.FACING);
                assertEquals(ground.level(x, z) + 1, ground.level(x + up.getStepX(), z + up.getStepZ()), "at " + x + " " + z);
                steps[0]++;
            });
            assertEquals(5 * -HandMadeCity.TOWN, steps[0]);
        }
    }

    @Test
    void theLakeIsFullStillAndClosed() {
        List.of("dominion", "celestial").forEach(this::theLakeIsFullStillAndClosed);
    }

    private void theLakeIsFullStillAndClosed(String city) {
        for (long seed = 0; seed < 4; seed++) {
            KingdomLayout layout = CityWorld.planned(city, seed).orElseThrow();
            KingdomGround ground = layout.ground();
            CityWorld world = CityWorld.drawn(layout, city, Blocks.STONE);
            int lowest = ground.lowest();
            int highest = ground.highest();
            KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
                for (int y = lowest; y < highest; y++) {
                    BlockState here = world.at(x, y, z);
                    if (ground.kind(x, z) == Kind.WATER && y >= ground.level(x, z) && y < layout.waterLevel().orElseThrow()) {
                        assertTrue(here.getFluidState().is(Fluids.WATER), "dry at " + x + " " + y + " " + z);
                    }
                    if (here.getFluidState().isEmpty()) {
                        continue;
                    }
                    assertTrue(here.getFluidState().isSource(), "flowing at " + x + " " + y + " " + z);
                    for (Direction side : Direction.values()) {
                        BlockState beside = world.at(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ());
                        assertTrue(side == Direction.UP || beside.getFluidState().is(here.getFluidState().getType()) || beside.isSolidRender(world.level, BlockPos.ZERO), "open " + side + " at " + x + " " + y + " " + z);
                    }
                }
            });
        }
    }

    @Test
    void deadLightsAreThereAndDead() {
        List.of("dominion", "celestial").forEach(this::deadLightsAreThereAndDead);
    }

    private void deadLightsAreThereAndDead(String city) {
        for (int turns = 0; turns < 2; turns++) {
            KingdomLayout layout = CityWorld.planned(city, 1).orElseThrow().turned(turns);
            CityWorld world = CityWorld.drawn(layout, city, Blocks.STONE);
            for (StructurePiece piece : CityWorld.pieces(layout, city)) {
                ((Mendable) piece).deadLights().forEach(at -> assertFalse(world.block(at).getValue(BlockStateProperties.LIT), piece + " at " + at));
            }
            for (Lamp lamp : layout.lamps()) {
                int foot = layout.ground().level(lamp.at().x(), lamp.at().z());
                List<Boolean> lights = new ArrayList<>();
                for (BlockPos at : BlockPos.betweenClosed(lamp.at().x() - 1, foot, lamp.at().z() - 1, lamp.at().x() + 1, foot + 7, lamp.at().z() + 1)) {
                    world.at(at.getX(), at.getY(), at.getZ()).getOptionalValue(BlockStateProperties.LIT).ifPresent(lights::add);
                }
                assertTrue(lights.contains(lamp.lit()), "no light on " + lamp + " but " + lights);
            }
        }
    }

    @Test
    void placeholdersAreWhereThePiecesSay() {
        CityWorld.start();
        KingdomLayout layout = HandMadeCity.LAYOUT;
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        Block trim = VaelithBlocks.PLACEHOLDER_TRIM.get();
        for (StructurePiece piece : CityWorld.pieces(layout, "dominion")) {
            Set<BlockPos> found = ((Mendable) piece).placeholders(Set.of(trim)).keySet();
            assertFalse(found.isEmpty() && piece instanceof KingdomWallPiece);
            found.forEach(at -> assertTrue(TRIM.contains(BuiltInRegistries.BLOCK.getKey(world.block(at).getBlock()).getPath()), world.block(at) + " at " + at));
        }
    }

    @Test
    void footingsStandBehindTheFrontRow() {
        CityWorld.start();
        KingdomLayout layout = HandMadeCity.LAYOUT;
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        List<StructurePiece> pieces = CityWorld.pieces(layout, "dominion");
        KingdomGroundPiece landmark = (KingdomGroundPiece) pieces.get(1);
        assertFalse(landmark.footings().isEmpty());
        landmark.footings().forEach((at, state) -> {
            assertSame(state, world.block(at), "at " + at);
            Point where = new Point(at.getX() - CityWorld.CENTRE.getX(), at.getZ() - CityWorld.CENTRE.getZ());
            assertTrue(layout.hutPlot().rect().contains(where.x(), where.z()) && where.x() > layout.hutPlot().rect().minX(), "at " + where);
        });
        assertTrue(((KingdomGroundPiece) pieces.get(2)).footings().isEmpty());
    }

    @Test
    void remainsOfStallsStayOnTheirPlotsAndNeverFloat() {
        CityWorld.start();
        KingdomLayout layout = HandMadeCity.LAYOUT;
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        List<StructurePiece> pieces = CityWorld.pieces(layout, "dominion");
        Map<BlockPos, BlockState> remains = ((KingdomGroundPiece) pieces.get(1)).stallRemains();
        assertTrue(remains.size() >= 4 * layout.market().stalls().size(), remains.size() + " blocks left");
        remains.forEach((at, state) -> {
            assertSame(state, world.block(at), "at " + at);
            Point where = new Point(at.getX() - CityWorld.CENTRE.getX(), at.getZ() - CityWorld.CENTRE.getZ());
            assertTrue(layout.market().stalls().stream().anyMatch(stall -> stall.rect().contains(where.x(), where.z())), "at " + where);
            assertFalse(state.hasProperty(BlockStateProperties.LIT), "a light at " + at);
        });
        int floor = CityWorld.CENTRE.getY() + layout.market().level();
        Set<BlockPos> held = remains.keySet().stream().filter(at -> at.getY() == floor).collect(Collectors.toSet());
        Deque<BlockPos> next = new ArrayDeque<>(held);
        while (!next.isEmpty()) {
            BlockPos at = next.poll();
            Stream.of(Direction.values()).map(at::relative).filter(near -> remains.containsKey(near) && held.add(near)).forEach(next::add);
        }
        assertEquals(remains.keySet(), held, "floating");
        assertTrue(((KingdomGroundPiece) pieces.get(2)).stallRemains().isEmpty());
    }

    @Test
    void lavaKeepsAwayFromEveryWayAndFromAnythingThatBurns() {
        for (long seed = 0; seed < 4; seed++) {
            KingdomLayout layout = CityWorld.planned("dominion", seed).orElseThrow().turned((int) seed);
            KingdomGround ground = layout.ground();
            CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
            int[] lava = {0};
            KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
                int bed = ground.level(x, z) - 1;
                boolean molten = world.at(x, bed, z).is(Blocks.LAVA);
                if (!molten && !(ground.kind(x, z) == Kind.CHASM && world.at(x, bed, z).is(Blocks.MAGMA_BLOCK))) {
                    return;
                }
                String where = "at " + x + " " + z;
                assertEquals(Kind.CHASM, ground.kind(x, z), where);
                assertTrue(near(x, z, 3).noneMatch(at -> WAYS.contains(ground.kind(at.x(), at.z()))), where + " beside a way");
                if (molten) {
                    lava[0]++;
                    assertTrue(near(x, z, 1).allMatch(at -> ground.kind(at.x(), at.z()) == Kind.CHASM), where + " beside the wall");
                    near(x, z, 4).forEach(at -> IntStream.rangeClosed(bed - 4, bed + 4)
                            .forEach(y -> assertFalse(world.at(at.x(), y, at.z()).ignitedByLava(), world.at(at.x(), y, at.z()) + " burns " + where)));
                }
            });
            assertTrue(lava[0] > 100, "only " + lava[0] + " lava with seed " + seed);
        }
    }

    private static Stream<Point> near(int x, int z, int far) {
        return IntStream.rangeClosed(-far, far).boxed().flatMap(dx -> IntStream.rangeClosed(-far, far).mapToObj(dz -> new Point(x + dx, z + dz)));
    }

    @Test
    void railingsOpenOverTheChasmOnly() {
        KingdomLayout layout = CityWorld.planned("dominion", 1).orElseThrow();
        KingdomGround ground = layout.ground();
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        int[] rails = {0, 0};
        KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
            if (ground.kind(x, z) != Kind.PARAPET) {
                return;
            }
            boolean open = world.at(x, ground.level(x, z), z).is(Blocks.IRON_BARS);
            boolean chasm = IntStream.range(0, 4).mapToObj(side -> new Point(x, z).step(side, 1)).anyMatch(at -> ground.kind(at.x(), at.z()) == Kind.CHASM);
            assertTrue(chasm || !open, "at " + x + " " + z);
            rails[chasm && open ? 1 : 0]++;
        });
        assertTrue(rails[1] > 40 && rails[0] > rails[1], rails[1] + " open of " + (rails[0] + rails[1]));
    }

    @Test
    void nichesAreClosedAndNothingHangsOverThem() {
        List.of("dominion", "celestial").forEach(this::nichesAreClosedAndNothingHangsOverThem);
    }

    private void nichesAreClosedAndNothingHangsOverThem(String city) {
        for (int turns = 0; turns < 4; turns++) {
            KingdomLayout layout = CityWorld.planned(city, 1).orElseThrow().turned(turns);
            KingdomGround ground = layout.ground();
            CityWorld world = CityWorld.drawn(layout, city, Blocks.STONE);
            List<Niche> niches = Niche.plan(layout);
            assertTrue(niches.size() > 6, city + " has " + niches.size());
            assertTrue(niches.stream().anyMatch(Niche::light), city);
            for (Niche niche : niches) {
                int top = ground.level(niche.at().x(), niche.at().z());
                for (int far = Niche.OPEN_FROM; far <= Niche.OPEN_TO; far++) {
                    Point at = niche.along(far);
                    Point front = at.step(niche.side(), 1);
                    Point back = at.step(niche.side(), -1);
                    assertTrue(layout.brackets().stream().noneMatch(fire -> fire.at().equals(front)), niche + " is under a fire");
                    for (int y = niche.foot(); y < top; y++) {
                        assertTrue(world.at(back.x(), y, back.z()).isSolidRender(world.level, BlockPos.ZERO), niche + " is open behind at " + y);
                    }
                    for (int y : new int[]{niche.foot(), top - 2, top - 1}) {
                        assertTrue(world.at(at.x(), y, at.z()).isSolidRender(world.level, BlockPos.ZERO), niche + " is open at " + y);
                    }
                    assertFalse(world.at(at.x(), top - 4, at.z()).isSolidRender(world.level, BlockPos.ZERO), niche + " is filled");
                }
                for (Point jamb : List.of(niche.along(1), niche.along(Niche.BAY - 1), niche.at(), niche.along(Niche.BAY))) {
                    assertTrue(world.at(jamb.x(), top - 3, jamb.z()).isSolidRender(world.level, BlockPos.ZERO), niche + " has no jamb");
                }
            }
        }
    }

    @Test
    void lampPostsJoinNothing() {
        for (String city : List.of("dominion", "celestial")) {
            KingdomLayout layout = CityWorld.planned(city, 1).orElseThrow();
            CityWorld world = CityWorld.drawn(layout, city, Blocks.STONE);
            for (Lamp lamp : layout.lamps()) {
                for (int up = 0; up < 4; up++) {
                    BlockPos at = CityWorld.CENTRE.offset(lamp.at().x(), layout.ground().level(lamp.at().x(), lamp.at().z()) + up, lamp.at().z());
                    ShortList joined = world.level.getChunk(at).getPostProcessing()[world.level.getSectionIndex(at.getY())];
                    assertTrue(joined == null || !joined.contains(ProtoChunk.packOffsetCoordinates(at)), city + " joins " + world.block(at) + " of " + lamp);
                }
            }
        }
    }

    @Test
    void headstonesInARowDiffer() {
        KingdomLayout layout = CityWorld.planned("dominion", 1).orElseThrow();
        KingdomGround ground = layout.ground();
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        List<Point> heads = new ArrayList<>();
        KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
            if (ground.kind(x, z) == Kind.GRAVE && !grave(world, ground, new Point(x, z), 1).get(1).isAir()) {
                heads.add(new Point(x, z));
            }
        });
        assertTrue(heads.size() > 8, heads.size() + " headstones");
        for (Point head : heads) {
            for (int side = 0; side < 2; side++) {
                Point next = head.step(side, 4);
                if (heads.contains(next)) {
                    assertNotEquals(grave(world, ground, head, 2), grave(world, ground, next, 2), "at " + head + " and " + next);
                }
            }
        }
    }

    private static List<BlockState> grave(CityWorld world, KingdomGround ground, Point at, int deep) {
        return IntStream.range(0, deep).boxed().flatMap(far -> IntStream.rangeClosed(-1, 1).mapToObj(up -> world.at(at.x(), ground.level(at.x(), at.z()) + up, at.z() + far))).toList();
    }

    @Test
    void theQuayHasAKerbAndItsPicklesAreUnderWater() {
        for (int turns = 0; turns < 4; turns++) {
            KingdomLayout layout = CityWorld.planned("celestial", 1).orElseThrow().turned(turns);
            KingdomGround ground = layout.ground();
            CityWorld world = CityWorld.drawn(layout, "celestial", Blocks.STONE);
            int[] pickles = {0};
            KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
                BlockState here = world.at(x, ground.level(x, z), z);
                String where = "at " + x + " " + z;
                if (here.is(Blocks.SEA_PICKLE)) {
                    pickles[0]++;
                    assertEquals(Kind.WATER, ground.kind(x, z), where);
                    assertTrue(here.getValue(BlockStateProperties.WATERLOGGED) && here.getLightEmission() > 9, where);
                    assertTrue(world.at(x, ground.level(x, z) - 1, z).isSolidRender(world.level, BlockPos.ZERO), where);
                } else if (ground.kind(x, z) == Kind.QUAY && !here.isAir() && !ground.blocked(x, z)) {
                    assertTrue(IntStream.range(0, 4).mapToObj(side -> new Point(x, z).step(side, 1)).anyMatch(at -> ground.kind(at.x(), at.z()) == Kind.WATER), here + " " + where);
                }
            });
            assertTrue(pickles[0] > 20, pickles[0] + " pickles");
        }
    }

    @Test
    void deadStreetsAreNeverBlack() {
        for (long seed = 0; seed < 2; seed++) {
            KingdomLayout layout = CityWorld.planned("celestial", seed).orElseThrow();
            KingdomGround ground = layout.ground();
            CityWorld world = CityWorld.drawn(layout, "celestial", Blocks.STONE);
            Map<BlockPos, Integer> light = new HashMap<>();
            Deque<BlockPos> next = new ArrayDeque<>();
            List<BlockPos> floor = new ArrayList<>();
            KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
                for (int y = ground.level(x, z); y < ground.level(x, z) + 8; y++) {
                    int glow = world.at(x, y, z).getLightEmission();
                    if (glow > 0) {
                        light.put(new BlockPos(x, y, z), glow);
                        next.add(new BlockPos(x, y, z));
                    }
                }
                if (ground.kind(x, z) == Kind.STREET && !ground.blocked(x, z)) {
                    floor.add(new BlockPos(x, ground.level(x, z), z));
                }
            });
            while (!next.isEmpty()) {
                BlockPos from = next.poll();
                int left = light.get(from) - 1;
                for (Direction side : Direction.values()) {
                    BlockPos at = from.relative(side);
                    if (left > light.getOrDefault(at, 0) && !SOLID.contains(ground.kind(at.getX(), at.getZ())) && !world.at(at.getX(), at.getY(), at.getZ()).isSolidRender(world.level, BlockPos.ZERO)) {
                        light.put(at, left);
                        next.add(at);
                    }
                }
            }
            long dark = floor.stream().filter(at -> light.getOrDefault(at, 0) < 3).count();
            assertTrue(dark < 0.15 * floor.size(), "seed " + seed + " has " + dark + " dark cells of " + floor.size());
        }
    }

    @Test
    void everyPatchOfLichenLiesOnTheStreetAndIsSweptLater() {
        String city = "celestial";
        KingdomLayout layout = CityWorld.planned(city, 1).orElseThrow();
        KingdomGround ground = layout.ground();
        CityWorld world = CityWorld.drawn(layout, city, Blocks.STONE);
        Set<BlockPos> swept = CityWorld.pieces(layout, city).stream().filter(KingdomGroundPiece.class::isInstance)
                .flatMap(piece -> ((Mendable) piece).placeholders(Set.of(Blocks.GLOW_LICHEN)).keySet().stream()).collect(Collectors.toSet());
        Set<BlockPos> seen = new HashSet<>();
        KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
            if (ground.kind(x, z) == Kind.STREET && world.at(x, ground.level(x, z), z).is(Blocks.GLOW_LICHEN)) {
                seen.add(CityWorld.CENTRE.offset(x, ground.level(x, z), z));
                assertTrue(world.at(x, ground.level(x, z) - 1, z).isSolidRender(world.level, BlockPos.ZERO));
                assertTrue(world.at(x, ground.level(x, z), z).getValue(BlockStateProperties.DOWN), city + " has lichen hanging in the air at " + x + " " + z);
            }
        });
        assertEquals(seen, swept, city);
        assertTrue(seen.size() > 50, city + " has " + seen.size());
    }

    private static List<BlockPos> gardenWalls(KingdomLayout layout) {
        List<BlockPos> walls = new ArrayList<>();
        KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
            if (layout.ground().kind(x, z) == Kind.LOW_WALL) {
                walls.add(CityWorld.CENTRE.offset(x, layout.ground().level(x, z) + 1, z));
            }
        });
        return walls;
    }

    @Test
    void gardenWallsJoinAcrossChunks() {
        int[] joins = {0};
        for (long seed = 0; seed < 4; seed++) {
            KingdomLayout layout = CityWorld.planned("dominion", seed).orElseThrow().turned((int) seed);
            CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
            for (BlockPos at : gardenWalls(layout)) {
                BlockState rail = world.block(at);
                if (rail.isAir()) {
                    continue;
                }
                assertTrue(rail.is(Blocks.DARK_OAK_FENCE) || rail.is(VaelithBlocks.ANCIENT_STONE_BRICK_WALL.get()), rail + " at " + at);
                ShortList joined = world.level.getChunk(at).getPostProcessing()[world.level.getSectionIndex(at.getY())];
                assertTrue(joined != null && joined.contains(ProtoChunk.packOffsetCoordinates(at)), rail + " is never joined at " + at);
                joins[0] += (int) Direction.Plane.HORIZONTAL.stream().map(at::relative).filter(next -> world.block(next).is(rail.getBlock()) && !new ChunkPos(at).equals(new ChunkPos(next))).count();
            }
        }
        assertTrue(joins[0] > 8, joins[0] + " rails cross a chunk border");
    }

    @Test
    void aBrokenGardenWallKnowsWhatItLost() {
        KingdomLayout layout = CityWorld.planned("dominion", 1).orElseThrow();
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        Map<BlockPos, Mendable.Gap> gaps = new HashMap<>();
        CityWorld.pieces(layout, "dominion").stream().filter(KingdomGroundPiece.class::isInstance).forEach(piece -> gaps.putAll(((KingdomGroundPiece) piece).gaps()));
        gaps.forEach((at, gap) -> assertTrue(gap.left().isAir() ? world.block(at).isAir() : gap.left() == world.block(at), world.block(at) + " at " + at));
        List<BlockPos> walls = gardenWalls(layout);
        Set<BlockPos> bare = walls.stream().filter(at -> world.block(at).isAir()).collect(Collectors.toSet());
        assertTrue(bare.size() > walls.size() / 8 && bare.size() < walls.size() / 2, bare.size() + " of " + walls.size() + " are broken");
        assertTrue(gaps.keySet().containsAll(bare));
        assertTrue(gaps.values().stream().anyMatch(gap -> gap.left().getBlock() instanceof StairBlock), "no wall is broken to its foot");
        assertTrue(gaps.values().stream().anyMatch(gap -> gap.placeholder().is(Blocks.AZALEA_LEAVES)), "no hedge grows back");
        assertTrue(CityWorld.pieces(CityWorld.planned("celestial", 1).orElseThrow(), "celestial").stream().filter(KingdomGroundPiece.class::isInstance).allMatch(piece -> ((KingdomGroundPiece) piece).gaps().isEmpty()));
    }

    @Test
    void brokenFeetNeverBendWithTheirNeighbours() {
        int[] feet = {0};
        for (long seed = 0; seed < 4; seed++) {
            KingdomLayout layout = CityWorld.planned("dominion", seed).orElseThrow().turned((int) seed);
            CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
            for (BlockPos rail : gardenWalls(layout)) {
                BlockState foot = world.block(rail.below());
                if (!(foot.getBlock() instanceof StairBlock)) {
                    continue;
                }
                feet[0]++;
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos next = rail.below().relative(side);
                    BlockState beside = world.block(next);
                    assertTrue(!(beside.getBlock() instanceof StairBlock) || beside.getValue(StairBlock.FACING).getAxis() == foot.getValue(StairBlock.FACING).getAxis(), beside + " " + layout.ground().kind(next.getX() - CityWorld.CENTRE.getX(), next.getZ() - CityWorld.CENTRE.getZ()) + " bends " + foot + " at " + next);
                    assertNotEquals(Kind.BUILDING, layout.ground().kind(next.getX() - CityWorld.CENTRE.getX(), next.getZ() - CityWorld.CENTRE.getZ()), "beside a house at " + next);
                }
            }
        }
        assertTrue(feet[0] > 20, "only " + feet[0] + " broken feet");
    }

    @Test
    void theMiddleOfTheStreetIsWorn() {
        KingdomLayout layout = CityWorld.planned("dominion", 1).orElseThrow();
        KingdomGround ground = layout.ground();
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        int[] worn = new int[3];
        int[] all = new int[3];
        KingdomCavernTest.everywhere(layout.cavern(), (x, z) -> {
            BlockState floor = world.at(x, ground.level(x, z) - 1, z);
            boolean tuff = floor.is(VaelithBlocks.TUFF_BRICKS.get());
            if (ground.kind(x, z).is(KingdomGround.Trait.WALKABLE) && (tuff || floor.is(VaelithBlocks.ANCIENT_STONE_TILES.get()))) {
                int in = IntStream.of(1, 2).filter(far -> near(x, z, far).anyMatch(at -> !ground.kind(at.x(), at.z()).is(KingdomGround.Trait.WALKABLE))).findFirst().orElse(3) - 1;
                all[in]++;
                worn[in] += tuff ? 1 : 0;
            }
        });
        double[] share = IntStream.range(0, 3).mapToDouble(in -> (double) worn[in] / all[in]).toArray();
        assertTrue(share[0] < 0.3 && share[1] > share[0] + 0.2 && share[2] > share[1] + 0.2, share[0] + " " + share[1] + " " + share[2]);
    }
}
