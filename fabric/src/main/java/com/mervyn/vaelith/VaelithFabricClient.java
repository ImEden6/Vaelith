package com.mervyn.vaelith;

import com.mervyn.vaelith.registry.VaelithBlocks;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.minecraft.client.renderer.RenderType;

public class VaelithFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.ANCIENT_METAL_LANTERN.get(), RenderType.cutout());
        BlockRenderLayerMap.INSTANCE.putBlock(VaelithBlocks.PALE_STONE_LANTERN.get(), RenderType.cutout());
    }
}
