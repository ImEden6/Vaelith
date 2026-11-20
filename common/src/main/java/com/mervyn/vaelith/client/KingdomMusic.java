package com.mervyn.vaelith.client;

import java.util.List;
import java.util.Map;

public class KingdomMusic {
    // nothing stamps the restored biomes yet, so these stay quiet until the bosses exist
    public static final Map<String, List<String>> TRACKS = Map.of(
            "dominion_kingdom_restored", List.of("vaelith_descent", "vaelith_memories_of_stone"),
            "celestial_kingdom_restored", List.of("vaelith_aurora", "vaelith_stars_in_her_skies"));
}
