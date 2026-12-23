package com.mervyn.vaelith.folk;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mervyn.vaelith.Constants;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public record FolkTheme(Map<ResourceLocation, Site> sites) {

    public static final Codec<FolkTheme> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(ResourceLocation.CODEC, Site.CODEC).fieldOf("sites").forGetter(FolkTheme::sites)
    ).apply(i, FolkTheme::new));

    public record Spot(BlockPos pos, Direction facing) {
        public static final Codec<Spot> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Spot::pos),
                Direction.CODEC.fieldOf("facing").forGetter(Spot::facing)
        ).apply(i, Spot::new));
    }

    public record Site(BlockPos door, List<Spot> homes, Map<String, List<Spot>> work, List<Spot> visit) {
        public static final Codec<Site> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("door").forGetter(Site::door),
                Spot.CODEC.listOf().optionalFieldOf("homes", List.of()).forGetter(Site::homes),
                Codec.unboundedMap(Codec.STRING, Spot.CODEC.listOf()).optionalFieldOf("work", Map.of()).forGetter(Site::work),
                Spot.CODEC.listOf().optionalFieldOf("visit", List.of()).forGetter(Site::visit)
        ).apply(i, Site::new));

        public List<Spot> allSpots() {
            List<Spot> all = new ArrayList<>(homes);
            work.values().forEach(all::addAll);
            all.addAll(visit);
            return all;
        }
    }

    public static class Loader extends SimpleJsonResourceReloadListener {

        public static final Loader INSTANCE = new Loader();
        private Map<String, FolkTheme> themes = Map.of();

        private Loader() {
            super(new Gson(), "vaelith/kingdom_folk");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<String, FolkTheme> loaded = new HashMap<>();
            files.forEach((id, json) -> CODEC.parse(JsonOps.INSTANCE, json)
                    .resultOrPartial(error -> Constants.LOG.warn("bad kingdom folk file {}: {}", id, error))
                    .ifPresent(theme -> loaded.put(id.getPath(), theme)));
            themes = loaded;
        }

        @Nullable
        public FolkTheme get(String theme) {
            return themes.get(theme);
        }
    }
}
