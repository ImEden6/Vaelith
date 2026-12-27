package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.function.Supplier;

public enum LayoutType implements StringRepresentable {
    BASTION("vaelith:bastion", () -> BastionConfig.CODEC),
    TERRACES("vaelith:terraces", () -> TerracesConfig.CODEC);

    public static final Codec<LayoutType> CODEC = StringRepresentable.fromEnum(LayoutType::values);

    private final String id;
    private final Supplier<Codec<? extends LayoutConfig>> codec;

    LayoutType(String id, Supplier<Codec<? extends LayoutConfig>> codec) {
        this.id = id;
        this.codec = codec;
    }

    public Codec<? extends LayoutConfig> codec() {
        return codec.get();
    }

    @Override
    public String getSerializedName() {
        return id;
    }
}
