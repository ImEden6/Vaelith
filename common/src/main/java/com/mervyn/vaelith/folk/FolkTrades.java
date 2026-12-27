package com.mervyn.vaelith.folk;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.platform.Services;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;

public class FolkTrades extends SimpleJsonResourceReloadListener {

    public static final FolkTrades INSTANCE = new FolkTrades();
    private static final Codec<List<MerchantOffer>> CODEC = StrictCodecs.list(TradeCodecs.OFFER).fieldOf("offers").codec();
    private static final Codec<Optional<Chart>> CHART = StrictCodecs.optional(Chart.CODEC, "chart").codec();
    private SortedMap<String, JsonElement> files = new TreeMap<>();

    private FolkTrades() {
        super(new Gson(), "vaelith/folk_trades");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> found, ResourceManager manager, ProfilerFiller profiler) {
        SortedMap<String, JsonElement> loaded = new TreeMap<>();
        found.forEach((id, json) -> {
            if (isWanted(id.getPath())) {
                loaded.put(id.getPath(), json);
            }
        });
        files = loaded;
    }

    public static boolean isWanted(String name) {
        String[] parts = name.split("/");
        return parts.length < 3 || Services.PLATFORM.isModLoaded(parts[2]);
    }

    public Set<String> names() {
        return files.keySet();
    }

    public int written(String theme, String job) {
        return filesFor(theme, job).stream().mapToInt(name -> files.get(name).getAsJsonObject().getAsJsonArray("offers").size()).sum();
    }

    private List<String> filesFor(String theme, String job) {
        String name = theme + "/" + job;
        return files.keySet().stream().filter(file -> file.equals(name) || file.startsWith(name + "/")).toList();
    }

    public Optional<Chart> chart(String theme, String job, HolderLookup.Provider registries) {
        JsonElement file = files.get(theme + "/" + job);
        return file == null ? Optional.empty() : CHART.parse(RegistryOps.create(JsonOps.INSTANCE, registries), file)
                .resultOrPartial(error -> Constants.LOG.warn("bad chart for {}: {}", job, error)).flatMap(chart -> chart);
    }

    public List<MerchantOffer> get(String theme, String job, HolderLookup.Provider registries) {
        List<MerchantOffer> offers = new ArrayList<>();
        for (String name : filesFor(theme, job)) {
            CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), files.get(name))
                    .resultOrPartial(error -> Constants.LOG.warn("bad folk trades {}: {}", name, error))
                    .ifPresent(offers::addAll);
        }
        return offers;
    }
}
