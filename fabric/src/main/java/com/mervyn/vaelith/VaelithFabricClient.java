package com.mervyn.vaelith;

import com.mervyn.vaelith.registry.VaelithBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;

import java.util.List;

public class VaelithFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.ANCIENT_METAL_LANTERN.get(), RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PALE_STONE_LANTERN.get(), RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PLACEHOLDER_LANTERN.get(), RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.AMBER_LEADED_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.AMBER_LEADED_GLASS_PANE.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.CELESTIAL_LEADED_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.CELESTIAL_LEADED_GLASS_PANE.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.SMOKED_LEADED_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.SMOKED_LEADED_GLASS_PANE.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PLACEHOLDER_GLASS.get(), RenderType.translucent());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PLACEHOLDER_GLASS_PANE.get(), RenderType.translucent());
        for (var block : List.of(
                VaelithBlocks.DOMINION_BANNER, VaelithBlocks.CELESTIAL_BANNER, VaelithBlocks.PLACEHOLDER_BANNER,
                VaelithBlocks.ANCIENT_METAL_BRAZIER, VaelithBlocks.PALE_STONE_BRAZIER, VaelithBlocks.PLACEHOLDER_BRAZIER)) {
            BlockRenderLayerMap.INSTANCE.putBlock(block.get(), RenderType.cutout());
        }
    }
}
