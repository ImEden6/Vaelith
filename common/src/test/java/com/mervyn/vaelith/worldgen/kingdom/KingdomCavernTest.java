package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.BiConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class KingdomCavernTest {

    @Test
    void domeIsSealedBesideEveryHangingSpike() {
        for (int seed = 0; seed < 40; seed++) {
            KingdomCavern cavern = cavern(seed, 92 + seed % 21, 92 + seed * 7 % 21);
            int e = cavern.extent();
            for (int x = -e; x <= e; x++) {
                for (int z = -e; z <= e; z++) {
                    if (!cavern.inside(x, z)) {
                        continue;
                    }
                    int roof = cavern.roof(x, z);
                    for (int[] side : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        if (cavern.inside(x + side[0], z + side[1])) {
                            assertTrue(cavern.ceiling(x + side[0], z + side[1]) - 1 <= roof, "seed " + seed + " open beside " + x + " " + z);
                        }
                    }
                }
            }
        }
    }

    @Test
    void theWholeFloorIsInTheKingdomBiome() {
        for (long seed = 0; seed < 24; seed++) {
            KingdomCavern cavern = cavern(seed, 80 + (int) seed * 2, 126 - (int) seed * 2);
            int shiftX = (int) seed & 3;
            int shiftZ = (int) seed >> 1 & 3;
            int shiftY = (int) seed >> 2 & 3;
            for (int dx = -cavern.extent(); dx <= cavern.extent(); dx++) {
                for (int dz = -cavern.extent(); dz <= cavern.extent(); dz++) {
                    if (!cavern.inside(dx, dz)) {
                        continue;
                    }
                    int h = cavern.rim(dx, dz, 0);
                    for (int corner = 0; corner < 8; corner++) {
                        int x = nearCell(dx, shiftX, corner & 1);
                        int y = nearCell(h, shiftY, corner >> 1 & 1);
                        int z = nearCell(dz, shiftZ, corner >> 2);
                        assertTrue(cavern.hasBiome(x, y, z, 0), "seed " + seed + " at " + dx + " " + h + " " + dz + " cell " + x + " " + y + " " + z);
                    }
                }
            }
        }
    }

    @Test
    void noCeilingReachesOverTheTop() {
        int highest = Integer.MIN_VALUE;
        for (long seed = 0; seed < 20; seed++) {
            KingdomCavern cavern = cavern(seed, 100 + (int) seed % 5, 98);
            for (int x = -cavern.extent(); x <= cavern.extent(); x++) {
                for (int z = -cavern.extent(); z <= cavern.extent(); z++) {
                    assertTrue(cavern.ceiling(x, z) + KingdomCavern.SHELL <= cavern.top(), "seed " + seed + " at " + x + " " + z);
                }
            }
            highest = Math.max(highest, cavern.top());
        }
        assertEquals(72, highest, "the top decides how high the ground over a city has to be");
    }

    @Test
    void theShellClosesTheCave() {
        List.of("dominion", "celestial").forEach(this::theShellClosesTheCave);
    }

    private void theShellClosesTheCave(String city) {
        for (long seed = 0; seed < 10; seed++) {
            KingdomLayout layout = CityWorld.planned(city, seed).orElseThrow();
            KingdomCavern cavern = layout.cavern();
            List<StructurePiece> pieces = CityWorld.pieces(layout, city);
            CityWorld world = new CityWorld(at -> Blocks.GLASS.defaultBlockState()).draw(pieces.subList(0, 1), CityWorld.chunks(pieces));
            for (int x = -cavern.extent(); x <= cavern.extent(); x++) {
                for (int z = -cavern.extent(); z <= cavern.extent(); z++) {
                    if (!cavern.inside(x, z)) {
                        continue;
                    }
                    int floor = KingdomGroundPiece.floor(layout.ground(), x, z);
                    String where = city + " " + seed + " at " + x + " " + z;
                    for (int y = floor; y < cavern.ceiling(x, z); y++) {
                        if (untouched(world, x, y, z) || untouched(world, x + 1, y, z) || untouched(world, x - 1, y, z) || untouched(world, x, y, z + 1) || untouched(world, x, y, z - 1)) {
                            fail("open at y " + y + ", " + where);
                        }
                    }
                    assertTrue(world.at(x, floor - 1, z).isSolidRender(world.level, BlockPos.ZERO), "no floor, " + where);
                    for (int up = 0; up <= KingdomCavern.SHELL; up++) {
                        assertTrue(world.at(x, cavern.ceiling(x, z) + up, z).isSolidRender(world.level, BlockPos.ZERO), "thin roof, " + where);
                    }
                }
            }
        }
    }

    private static boolean untouched(CityWorld world, int x, int y, int z) {
        return world.at(x, y, z).is(Blocks.GLASS);
    }

    @Test
    void waterThatSpilledInIsSweptAndTheLakeStays() {
        KingdomLayout layout = HandMadeCity.LAYOUT;
        KingdomGround ground = layout.ground();
        List<StructurePiece> pieces = CityWorld.pieces(layout, "dominion");
        CityWorld world = new CityWorld(at -> (at.x + 3 * at.z & 7) == 0 ? Blocks.WATER.defaultBlockState() : Blocks.STONE.defaultBlockState()).draw(pieces, CityWorld.chunks(pieces));
        everywhere(layout.cavern(), (x, z) -> {
            int floor = ground.level(x, z);
            for (int y = floor; y < layout.cavern().ceiling(x, z); y++) {
                boolean lake = ground.kind(x, z) == Kind.WATER && y < layout.waterLevel().orElseThrow();
                assertEquals(lake, world.at(x, y, z).is(Blocks.WATER), () -> "at " + x + " " + z);
            }
        });
    }

    @Test
    void chunksDecoratedLaterAlreadyHaveTheBiome() {
        KingdomLayout layout = CityWorld.planned("dominion", 3).orElseThrow();
        KingdomCavernPiece piece = new KingdomCavernPiece(CityWorld.CENTRE, layout.cavern(), layout.ground(), layout.portal(), layout.crowns(), "dominion", CityWorld.KINGDOM.location());
        CityWorld world = new CityWorld(at -> Blocks.STONE.defaultBlockState());
        ProtoChunk decorated = (ProtoChunk) world.level.getChunk(0, 1);
        decorated.setPersistedStatus(ChunkStatus.FEATURES);
        world.draw(List.of(piece), List.of(ChunkPos.ZERO));
        assertTrue(biomeInTheHall(world, 0, 0).is(CityWorld.KINGDOM));
        assertTrue(biomeInTheHall(world, 1, 0).is(CityWorld.KINGDOM), "geodes of the next chunk would reach into the hall");
        assertTrue(biomeInTheHall(world, 0, 1).is(Biomes.PLAINS), "a finished chunk was stamped by its neighbour");
    }

    private static Holder<Biome> biomeInTheHall(CityWorld world, int x, int z) {
        return world.level.getChunk(x, z).getNoiseBiome(QuartPos.fromSection(x), QuartPos.fromBlock(CityWorld.CENTRE.getY() + 10), QuartPos.fromSection(z));
    }

    @Test
    void crownsHangUnlitFromTheCeiling() {
        KingdomLayout layout = HandMadeCity.LAYOUT;
        CityWorld world = CityWorld.drawn(layout, "dominion", Blocks.STONE);
        KingdomCavernPiece piece = (KingdomCavernPiece) CityWorld.pieces(layout, "dominion").getFirst();
        assertEquals(4 * layout.crowns().size(), piece.deadLights().size());
        piece.deadLights().forEach(at -> assertFalse(world.block(at).getValue(BlockStateProperties.LIT), "lit at " + at));
        for (Point crown : layout.crowns()) {
            assertTrue(world.at(crown.x(), layout.cavern().ceiling(crown.x(), crown.z()) - 1, crown.z()).is(Blocks.CHAIN));
        }
    }

    static void everywhere(KingdomCavern cavern, BiConsumer<Integer, Integer> look) {
        for (int x = -cavern.extent(); x <= cavern.extent(); x++) {
            for (int z = -cavern.extent(); z <= cavern.extent(); z++) {
                if (cavern.inside(x, z)) {
                    look.accept(x, z);
                }
            }
        }
    }

    private static KingdomCavern cavern(long seed, int radiusX, int radiusZ) {
        return new KingdomCavern(CityCodecTest.city(seed % 2 == 0 ? "dominion" : "celestial").cavern(), radiusX, radiusZ, 10, seed * 7919, 0, 0, List.of());
    }

    private static int nearCell(int block, int shift, int next) {
        return (Math.floorDiv(block + shift - 2, 4) + next) * 4 + 2 - shift;
    }
}
