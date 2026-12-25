package com.mervyn.vaelith.client;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mervyn.vaelith.Constants;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.HashMap;
import java.util.Map;

public record Haze(float start, float end, int colour, float strength) {

    public static final Haze NONE = new Haze(0, 1, 0, 0);

    public static final Codec<Haze> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.fieldOf("start").forGetter(Haze::start),
            ExtraCodecs.POSITIVE_FLOAT.fieldOf("end").forGetter(Haze::end),
            TextColor.CODEC.xmap(TextColor::getValue, TextColor::fromRgb).fieldOf("colour").forGetter(Haze::colour)
    ).apply(i, (start, end, colour) -> new Haze(start, end, colour, 1)));

    public Haze faded() {
        return new Haze(start, end, colour, 0);
    }

    public Haze within(float renderDistance) {
        float scale = Math.min(1, renderDistance / end);
        return new Haze(start * scale, end * scale, colour, strength);
    }

    public Haze lerp(float delta, Haze to) {
        return new Haze(Mth.lerp(delta, start, to.start), Mth.lerp(delta, end, to.end), FastColor.ARGB32.lerp(delta, colour, to.colour), Mth.lerp(delta, strength, to.strength));
    }

    public float over(float vanilla, float haze) {
        return Mth.lerp(strength, vanilla, haze);
    }

    public static class Loader extends SimpleJsonResourceReloadListener {

        public static final Loader INSTANCE = new Loader();
        private Map<ResourceLocation, Haze> hazes = Map.of();

        private Loader() {
            super(new Gson(), "biome_haze");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<ResourceLocation, Haze> loaded = new HashMap<>();
            files.forEach((biome, json) -> CODEC.parse(JsonOps.INSTANCE, json)
                    .resultOrPartial(error -> Constants.LOG.warn("bad biome haze file {}: {}", biome, error))
                    .ifPresent(haze -> loaded.put(biome, haze)));
            hazes = loaded;
        }

        public Haze get(ResourceLocation biome) {
            return hazes.getOrDefault(biome, NONE);
        }
    }
}
