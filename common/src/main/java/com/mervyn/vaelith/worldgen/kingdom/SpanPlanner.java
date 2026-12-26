package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Placed;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Span;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;

public final class SpanPlanner {

    private SpanPlanner() {
    }

    public static List<Placed> plan(KingdomLayout layout, Map<ResourceLocation, Template> templates, List<Span> spans) {
        return List.of();
    }
}
