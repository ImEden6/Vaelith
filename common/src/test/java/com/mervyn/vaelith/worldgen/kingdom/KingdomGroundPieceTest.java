package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomGroundPieceTest {

    private static final Set<String> TRIM = Set.of("ancient_metal_bricks", "tarnished_ancient_metal_bricks");

    @Test
    void theChunksCanBeDrawnInAnyOrder() {
        List.of("dominion", "celestial").forEach(this::theChunksCanBeDrawnInAnyOrder);
    }

    private void theChunksCanBeDrawnInAnyOrder(String city) {
        KingdomLayout layout = CityWorld.planned(city, 3).orElseThrow();
        List<StructurePiece> pieces = CityWorld.pieces(layout, city);
        List<ChunkPos> order = new ArrayList<>(CityWorld.chunks(pieces));
        CityWorld first = drawn(pieces, order);
        CityWorld backwards = drawn(pieces, order.reversed());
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
        return switch (piece) {
            case KingdomCavernPiece cavern -> new KingdomCavernPiece(cavern.createTag(null));
            case KingdomWallPiece wall -> new KingdomWallPiece(wall.createTag(null));
            default -> new KingdomGroundPiece(piece.createTag(null));
        };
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
                        assertTrue(here.is(Blocks.WATER), "dry at " + x + " " + y + " " + z);
                    }
                    if (here.getFluidState().isEmpty()) {
                        continue;
                    }
                    assertTrue(here.getFluidState().isSource(), "flowing at " + x + " " + y + " " + z);
                    for (Direction side : Direction.values()) {
                        BlockState beside = world.at(x + side.getStepX(), y + side.getStepY(), z + side.getStepZ());
                        assertTrue(side == Direction.UP || beside.is(Blocks.WATER) || beside.isSolidRender(world.level, BlockPos.ZERO), "open " + side + " at " + x + " " + y + " " + z);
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
}
