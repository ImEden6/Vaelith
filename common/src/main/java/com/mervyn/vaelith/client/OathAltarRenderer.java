package com.mervyn.vaelith.client;

import com.mervyn.vaelith.block.OathAltarBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

public class OathAltarRenderer implements BlockEntityRenderer<OathAltarBlockEntity> {

    private final ItemRenderer itemRenderer;

    public OathAltarRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(OathAltarBlockEntity altar, float partialTick, PoseStack poseStack, MultiBufferSource buffer, int packedLight, int packedOverlay) {
        List<ItemStack> relics = altar.placedRelics();
        if (relics.isEmpty()) {
            return;
        }
        Level level = altar.getLevel();
        float time = (level != null ? level.getGameTime() : 0L) + partialTick;
        float bob = (float) Math.sin(time * 0.08f) * 0.04f;
        float spin = time * 1.5f;

        int count = relics.size();
        for (int i = 0; i < count; i++) {
            ItemStack stack = relics.get(i);
            if (stack.isEmpty()) {
                continue;
            }
            poseStack.pushPose();
            double ox = 0.5;
            double oz = 0.5;
            if (count > 1) {
                double angle = (i / (double) count) * Math.PI * 2.0;
                ox += Math.cos(angle) * 0.18;
                oz += Math.sin(angle) * 0.18;
            }
            poseStack.translate(ox, 0.96 + bob, oz);
            poseStack.mulPose(Axis.YP.rotationDegrees(spin + i * (360f / count)));
            poseStack.scale(0.6f, 0.6f, 0.6f);
            itemRenderer.renderStatic(stack, ItemDisplayContext.GROUND, packedLight, packedOverlay, poseStack, buffer, level, 0);
            poseStack.popPose();
        }
    }
}
