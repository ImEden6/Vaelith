package com.mervyn.vaelith.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;

public class MoteParticle extends TextureSheetParticle {

    private static final int FRAME_TICKS = 4;

    private final SpriteSet sprites;
    private final int offset;

    private MoteParticle(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.offset = random.nextInt(4 * FRAME_TICKS);
        this.lifetime = 80 + random.nextInt(61);
        this.quadSize = 0.06f + random.nextFloat() * 0.03f;
        this.xd = random.nextGaussian() * 0.001;
        this.yd = random.nextGaussian() * 0.001;
        this.zd = random.nextGaussian() * 0.001;
        this.friction = 1.0f;
        this.hasPhysics = false;
        this.alpha = 0.0f;
        twinkle();
    }

    public static ParticleProvider<SimpleParticleType> provider(SpriteSet sprites) {
        return (type, level, x, y, z, dx, dy, dz) -> new MoteParticle(level, x, y, z, sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!removed) {
            twinkle();
            alpha = Math.min(1.0f, Math.min(age, lifetime - age) / 10.0f);
        }
    }

    private void twinkle() {
        setSprite(sprites.get((age + offset) / FRAME_TICKS % 4, 3));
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
