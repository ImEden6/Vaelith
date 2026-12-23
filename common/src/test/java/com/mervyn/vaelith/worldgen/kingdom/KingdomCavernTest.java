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
}
