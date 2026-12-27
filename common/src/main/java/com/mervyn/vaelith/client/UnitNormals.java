package com.mervyn.vaelith.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

// 1.20.1 leaves the normals of a part squashed along one axis at the wrong length, and its other sides come out too dark
public record UnitNormals(VertexConsumer to) implements VertexConsumer {

    @Override
    public void vertex(float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ) {
        Vector3f normal = new Vector3f(normalX, normalY, normalZ).normalize();
        to.vertex(x, y, z, red, green, blue, alpha, u, v, overlay, light, normal.x, normal.y, normal.z);
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        to.vertex(x, y, z);
        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha) {
        to.color(red, green, blue, alpha);
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        to.uv(u, v);
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {
        to.overlayCoords(u, v);
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {
        to.uv2(u, v);
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        to.normal(x, y, z);
        return this;
    }

    @Override
    public void endVertex() {
        to.endVertex();
    }

    @Override
    public void defaultColor(int red, int green, int blue, int alpha) {
        to.defaultColor(red, green, blue, alpha);
    }

    @Override
    public void unsetDefaultColor() {
        to.unsetDefaultColor();
    }
}
