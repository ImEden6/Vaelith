package com.mervyn.vaelith.client;

import com.google.common.collect.Iterables;
import com.mervyn.vaelith.folk.ChartMarker;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import org.joml.Matrix4f;

public class ChartIcons {

    // The square MapRenderer draws for its own icons, a step above all of them
    public static void draw(Iterable<MapDecoration> decorations, PoseStack poses, MultiBufferSource buffers, int light) {
        float z = Iterables.size(decorations) * -0.001f;
        for (MapDecoration decoration : decorations) {
            ChartMarker marker = ChartMarker.of(decoration);
            if (marker == null) {
                continue;
            }
            poses.pushPose();
            poses.translate(decoration.getX() / 2.0f + 64.0f, decoration.getY() / 2.0f + 64.0f, -0.02f);
            poses.scale(4.0f, 4.0f, 3.0f);
            poses.translate(0.125f, -0.125f, 0.0f);
            Matrix4f pose = poses.last().pose();
            VertexConsumer quad = buffers.getBuffer(RenderType.text(marker.texture()));
            quad.vertex(pose, -1.0f, 1.0f, z).color(255, 255, 255, 255).uv(1.0f, 1.0f).uv2(light).endVertex();
            quad.vertex(pose, 1.0f, 1.0f, z).color(255, 255, 255, 255).uv(0.0f, 1.0f).uv2(light).endVertex();
            quad.vertex(pose, 1.0f, -1.0f, z).color(255, 255, 255, 255).uv(0.0f, 0.0f).uv2(light).endVertex();
            quad.vertex(pose, -1.0f, -1.0f, z).color(255, 255, 255, 255).uv(1.0f, 0.0f).uv2(light).endVertex();
            poses.popPose();
        }
    }
}
