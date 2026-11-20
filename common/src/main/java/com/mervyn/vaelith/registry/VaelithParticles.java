package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.platform.Services;
import net.minecraft.core.particles.SimpleParticleType;

import java.util.function.Supplier;

public class VaelithParticles {

    public static final Supplier<SimpleParticleType> EMBER = Services.REGISTRY.registerParticle("ember");
    public static final Supplier<SimpleParticleType> MOTE = Services.REGISTRY.registerParticle("mote");

    public static void init() {
    }
}
