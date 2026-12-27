package com.mervyn.vaelith;

import com.mervyn.vaelith.client.BronzeSentinelModel;
import com.mervyn.vaelith.client.BronzeSentinelRenderer;
import com.mervyn.vaelith.client.EmberParticle;
import com.mervyn.vaelith.client.Haze;
import com.mervyn.vaelith.client.KingdomFolkModel;
import com.mervyn.vaelith.client.KingdomFolkRenderer;
import com.mervyn.vaelith.client.MoteParticle;
import com.mervyn.vaelith.client.OathAltarRenderer;
import com.mervyn.vaelith.registry.VaelithBlockEntities;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithParticles;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.eventbus.api.IEventBus;

public class VaelithForgeClient {

    public static void register(IEventBus eventBus) {
        eventBus.addListener((EntityRenderersEvent.RegisterRenderers e) -> {
            e.registerEntityRenderer(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinelRenderer::new);
            e.registerEntityRenderer(VaelithEntities.KINGDOM_FOLK.get(), KingdomFolkRenderer::new);
            e.registerBlockEntityRenderer(VaelithBlockEntities.OATH_ALTAR.get(), OathAltarRenderer::new);
        });
        eventBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions e) -> {
            e.registerLayerDefinition(BronzeSentinelModel.LAYER, BronzeSentinelModel::createLayer);
            e.registerLayerDefinition(KingdomFolkModel.LAYER, KingdomFolkModel::createLayer);
        });
        eventBus.addListener((RegisterParticleProvidersEvent e) -> {
            e.registerSpriteSet(VaelithParticles.EMBER.get(), EmberParticle::provider);
            e.registerSpriteSet(VaelithParticles.MOTE.get(), MoteParticle::provider);
        });
        eventBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(Haze.Loader.INSTANCE));
    }
}
