package com.mervyn.vaelith.client;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.client.Wardrobe.Look;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public class KingdomFolkRenderer extends MobRenderer<KingdomFolk, KingdomFolkModel> {

    private static final RenderType GLOW = RenderType.eyes(new ResourceLocation(Constants.MOD_ID, "textures/entity/kingdom_folk/glow/lantern.png"));

    private final FolkTextures textures;
    private float partialTick;

    public KingdomFolkRenderer(EntityRendererProvider.Context context) {
        super(context, new KingdomFolkModel(context.bakeLayer(KingdomFolkModel.LAYER)), 0.4f);
        textures = new FolkTextures(context.getResourceManager());
        addLayer(new EyesLayer<>(this) {
            @Override
            public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight, KingdomFolk entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
                if (!lit(entity)) {
                    return;
                }
                super.render(poseStack, buffer, packedLight, entity, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch);
            }

            @Override
            public RenderType renderType() {
                return GLOW;
            }
        });
    }

    private Look look(KingdomFolk entity) {
        return textures.look(entity.job(), entity.house(), entity.look());
    }

    private boolean lit(KingdomFolk entity) {
        return look(entity).extras().contains("lantern") && !entity.isLyingDown();
    }

    @Override
    public void render(KingdomFolk entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        model.look = look(entity);
        this.partialTick = partialTick;
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    @Override
    protected void scale(KingdomFolk entity, PoseStack poseStack, float partialTick) {
        float height = model.look.height();
        poseStack.scale(height, height, height);
    }

    @Override
    protected void renderNameTag(KingdomFolk entity, Component name, PoseStack poseStack, MultiBufferSource buffer, int packedLight) {
        float seat = entity.seat(partialTick);
        Vec3 back = Vec3.directionFromRotation(0, entity.yBodyRot).scale(-0.55 * seat);
        poseStack.pushPose();
        poseStack.translate(back.x, -0.15 * seat, back.z);
        super.renderNameTag(entity, name, poseStack, buffer, packedLight);
        poseStack.popPose();
    }

    @Override
    protected int getBlockLightLevel(KingdomFolk entity, BlockPos pos) {
        int light = super.getBlockLightLevel(entity, pos);
        return lit(entity) ? Math.max(light, 11) : light;
    }

    @Override
    public ResourceLocation getTextureLocation(KingdomFolk entity) {
        return textures.texture(entity.job(), entity.house(), entity.look());
    }
}
