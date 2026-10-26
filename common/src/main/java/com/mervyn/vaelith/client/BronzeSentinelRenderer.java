package com.mervyn.vaelith.client;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.entity.BronzeSentinel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.resources.ResourceLocation;

public class BronzeSentinelRenderer extends MobRenderer<BronzeSentinel, BronzeSentinelModel> {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/entity/bronze_sentinel.png");
    private static final RenderType GLOW = RenderType.eyes(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "textures/entity/bronze_sentinel_glow.png"));

    public BronzeSentinelRenderer(EntityRendererProvider.Context context) {
        super(context, new BronzeSentinelModel(context.bakeLayer(BronzeSentinelModel.LAYER)), 0.8f);
        addLayer(new EyesLayer<>(this) {
            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    @Override
    public ResourceLocation getTextureLocation(BronzeSentinel entity) {
        return TEXTURE;
    }
}
