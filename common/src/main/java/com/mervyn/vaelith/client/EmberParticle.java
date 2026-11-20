package com.mervyn.vaelith.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

public class EmberParticle extends TextureSheetParticle {

    private final SpriteSet sprites;
    private final float phase;

    private EmberParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.phase = random.nextFloat() * Mth.TWO_PI;
        this.lifetime = 60 + random.nextInt(41);
        this.quadSize = 0.1f;
        this.yd = 0.006 + random.nextDouble() * 0.008;
        this.friction = 1.0f;
        this.hasPhysics = false;
        frame();
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new EmberParticle(level, x, y, z, sprites);
    }

    @Override
    public void tick() {
        xd = Mth.sin(phase + age * 0.12f) * 0.004;
        zd = Mth.cos(phase + age * 0.09f) * 0.004;
        super.tick();
        if (!removed) {
            frame();
            alpha = Math.min(1.0f, 2.5f * (lifetime - age) / lifetime);
        }
    }

    private void frame() {
        setSprite(sprites.get(Math.min(3, age * 4 / lifetime), 3));
    }

    @Override
    public int getLightColor(float partialTick) {
        return 0xF000F0;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }
}
