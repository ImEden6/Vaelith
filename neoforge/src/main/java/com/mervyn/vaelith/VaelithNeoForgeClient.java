package com.mervyn.vaelith;

import com.mervyn.vaelith.client.BronzeSentinelModel;
import com.mervyn.vaelith.client.BronzeSentinelRenderer;
import com.mervyn.vaelith.registry.VaelithEntities;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

public class VaelithNeoForgeClient {

    public static void register(IEventBus eventBus) {
        eventBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinelRenderer::new));
        eventBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> e.registerLayerDefinition(BronzeSentinelModel.LAYER, BronzeSentinelModel::createLayer));
    }
}
