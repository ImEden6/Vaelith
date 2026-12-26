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
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithParticles;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.server.packs.PackType;

import java.util.List;

public class VaelithFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        EntityModelLayerRegistry.registerModelLayer(BronzeSentinelModel.LAYER, BronzeSentinelModel::createLayer);
        EntityModelLayerRegistry.registerModelLayer(KingdomFolkModel.LAYER, KingdomFolkModel::createLayer);
        EntityRendererRegistry.register(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinelRenderer::new);
        EntityRendererRegistry.register(VaelithEntities.KINGDOM_FOLK.get(), KingdomFolkRenderer::new);
        BlockEntityRenderers.register(VaelithBlockEntities.OATH_ALTAR.get(), OathAltarRenderer::new);
        ParticleFactoryRegistry.getInstance().register(VaelithParticles.EMBER.get(), EmberParticle::provider);
        ParticleFactoryRegistry.getInstance().register(VaelithParticles.MOTE.get(), MoteParticle::provider);
        VaelithFabric.reload(PackType.CLIENT_RESOURCES, "biome_haze", Haze.Loader.INSTANCE);
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.ANCIENT_METAL_LANTERN.get(), RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PALE_STONE_LANTERN.get(), RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PLACEHOLDER_LANTERN.get(), RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.AMBER_LEADED_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.AMBER_LEADED_GLASS_PANE.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.CELESTIAL_LEADED_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.CELESTIAL_LEADED_GLASS_PANE.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.CELESTIAL_WARM_GLASS_PANE.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.CELESTIAL_DOME_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PLACEHOLDER_DOME_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.SMOKED_LEADED_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.SMOKED_LEADED_GLASS_PANE.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PLACEHOLDER_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PLACEHOLDER_GLASS_PANE.get(), RenderType.translucent());
        for (var block : List.of(
                VaelithBlocks.DOMINION_BANNER, VaelithBlocks.CELESTIAL_BANNER, VaelithBlocks.PLACEHOLDER_BANNER,
                VaelithBlocks.ANCIENT_METAL_BRAZIER, VaelithBlocks.PALE_STONE_BRAZIER, VaelithBlocks.PLACEHOLDER_BRAZIER,
                VaelithBlocks.SEAL_GRATE, VaelithBlocks.BEDROLL, VaelithBlocks.PALE_BEDROLL, VaelithBlocks.PLACEHOLDER_SEAL_GRATE, VaelithBlocks.WARD_FLAME)) {
            BlockRenderLayerMap.INSTANCE.putBlock(block.get(), RenderType.cutout());
        }
    }
}
