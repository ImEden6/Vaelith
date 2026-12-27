package com.mervyn.vaelith.folk;

import com.google.common.collect.Iterables;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

public record Commission(Optional<String> title, int loads, List<Want> wants, ItemStack pays, List<MerchantOffer> wares, Map<ResourceLocation, List<List<Fixture>>> adds) {

    private static final int MOST_ROWS = 4;

    public static final Codec<Commission> CODEC = RecordCodecBuilder.create(i -> i.group(
            StrictCodecs.optional(Codec.STRING, "title").forGetter(Commission::title),
            StrictCodecs.optional(Codec.intRange(0, 1000), "loads", 0).forGetter(Commission::loads),
            StrictCodecs.sized(Want.CODEC, 1, 2).fieldOf("wants").forGetter(Commission::wants),
            TradeCodecs.STACK.fieldOf("pays").forGetter(Commission::pays),
            StrictCodecs.optional(StrictCodecs.list(TradeCodecs.OFFER), "wares", List.of()).forGetter(Commission::wares),
            StrictCodecs.optional(Fixture.ADDS, "adds", Map.of()).forGetter(Commission::adds)
    ).apply(i, Commission::new));

    public record Want(Either<Item, TagKey<Item>> goods, int count) {
        public static final Codec<Want> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.mapEither(StrictCodecs.ITEM.fieldOf("item"), TagKey.codec(Registries.ITEM).fieldOf("tag")).forGetter(Want::goods),
                Codec.intRange(1, 64).fieldOf("count").forGetter(Want::count)
        ).apply(i, Want::new));

        private List<ItemStack> costs() {
            return goods.map(List::of, tag -> {
                List<Item> items = new ArrayList<>();
                BuiltInRegistries.ITEM.getTagOrEmpty(tag).forEach(item -> items.add(item.value()));
                return items;
            }).stream().map(item -> new ItemStack(item, count)).toList();
        }
    }

    public List<MerchantOffer> rows(int left) {
        List<MerchantOffer> rows = new ArrayList<>();
        for (ItemStack first : wants.get(0).costs()) {
            if (wants.size() == 1) {
                rows.add(new MerchantOffer(first, pays.copy(), left, 0, 0));
                continue;
            }
            for (ItemStack second : Iterables.getLast(wants).costs()) {
                rows.add(new MerchantOffer(first, second, pays.copy(), left, 0, 0));
            }
        }
        return rows.subList(0, Math.min(rows.size(), MOST_ROWS));
    }

    public static class Loader extends SimpleJsonResourceReloadListener {

        public static final Loader INSTANCE = new Loader();
        private SortedMap<String, JsonElement> files = new TreeMap<>();

        private Loader() {
            super(new Gson(), "vaelith/commissions");
        }

        public Loader(Map<ResourceLocation, JsonElement> found) {
            this();
            read(found);
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> found, ResourceManager manager, ProfilerFiller profiler) {
            read(found);
        }

        private void read(Map<ResourceLocation, JsonElement> found) {
            SortedMap<String, JsonElement> loaded = new TreeMap<>();
            found.forEach((id, json) -> {
                if (FolkTrades.isWanted(id.getPath())) {
                    loaded.put(id.getPath(), json);
                }
            });
            files = loaded;
        }

        public Optional<Commission> get(String file, HolderLookup.Provider registries) {
            JsonElement json = files.get(file);
            return json == null ? Optional.empty() : CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, registries), json)
                    .resultOrPartial(error -> Constants.LOG.warn("bad commission {}: {}", file, error));
        }

        public List<String> extras(String file) {
            return files.keySet().stream().filter(name -> name.startsWith(file + "/")).toList();
        }
    }
}
