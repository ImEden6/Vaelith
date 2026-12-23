package com.mervyn.vaelith.folk;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mervyn.vaelith.Constants;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class FolkTrades extends SimpleJsonResourceReloadListener {

    public static final FolkTrades INSTANCE = new FolkTrades();
    private static final Codec<List<MerchantOffer>> CODEC = MerchantOffer.CODEC.listOf().fieldOf("offers").codec();
    private Map<String, JsonElement> files = Map.of();

    private FolkTrades() {
        super(new Gson(), "vaelith/folk_trades");
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> found, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, JsonElement> loaded = new HashMap<>();
        found.forEach((id, json) -> loaded.put(id.getPath(), json));
        files = loaded;
    }

    public Set<String> names() {
        return files.keySet();
    }

    public int written(String name) {
        return files.get(name).getAsJsonObject().getAsJsonArray("offers").size();
    }

    public List<MerchantOffer> get(String theme, String job, HolderLookup.Provider registries) {
        String name = theme + "/" + job;
        if (!files.containsKey(name)) {
            return List.of();
        }
        return CODEC.parse(registries.createSerializationContext(JsonOps.INSTANCE), files.get(name))
                .resultOrPartial(error -> Constants.LOG.warn("bad folk trades {}: {}", name, error))
                .orElse(List.of());
    }
}
