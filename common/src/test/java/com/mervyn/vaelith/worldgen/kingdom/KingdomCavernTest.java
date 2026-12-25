package com.mervyn.vaelith.worldgen.kingdom;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    private static KingdomCavern cavern(long seed, int radiusX, int radiusZ) {
        return new KingdomCavern(CityCodecTest.city(seed % 2 == 0 ? "dominion" : "celestial").cavern(), radiusX, radiusZ, 10, seed * 7919, 0, 0, List.of());
    }

    private static int nearCell(int block, int shift, int next) {
        return (Math.floorDiv(block + shift - 2, 4) + next) * 4 + 2 - shift;
    }
}
