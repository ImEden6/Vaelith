package com.mervyn.vaelith.worldgen.kingdom;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomCavernTest {

    @Test
    void domeIsSealedBesideEveryHangingSpike() {
        for (int seed = 0; seed < 40; seed++) {
            KingdomCavern cavern = new KingdomCavern(92 + seed % 21, 92 + seed * 7 % 21, 48 + seed % 13, 10, seed * 7919L);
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
            KingdomCavern cavern = new KingdomCavern(80 + (int) seed * 2, 126 - (int) seed * 2, 60, 10, seed * 7919);
            int shiftX = (int) seed & 3;
            int shiftZ = (int) seed >> 1 & 3;
            int shiftY = (int) seed >> 2 & 3;
            for (int dx = -cavern.extent(); dx <= cavern.extent(); dx++) {
                for (int dz = -cavern.extent(); dz <= cavern.extent(); dz++) {
                    if (!cavern.inside(dx, dz)) {
                        continue;
                    }
                    int h = cavern.floor(dx, dz);
                    for (int corner = 0; corner < 8; corner++) {
                        int x = nearCell(dx, shiftX, corner & 1);
                        int y = nearCell(h, shiftY, corner >> 1 & 1);
                        int z = nearCell(dz, shiftZ, corner >> 2);
                        assertTrue(cavern.hasBiome(x, y, z), "seed " + seed + " at " + dx + " " + h + " " + dz + " cell " + x + " " + y + " " + z);
                    }
                }
            }
        }
    }

    private static int nearCell(int block, int shift, int next) {
        return (Math.floorDiv(block + shift - 2, 4) + next) * 4 + 2 - shift;
    }
}
