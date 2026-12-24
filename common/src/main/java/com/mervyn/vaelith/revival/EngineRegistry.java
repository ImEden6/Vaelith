package com.mervyn.vaelith.revival;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mervyn.vaelith.Constants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class EngineRegistry extends SimpleJsonResourceReloadListener {

    private static final Gson GSON = new GsonBuilder().create();
    public static final String FOLDER = "vaelith/kingdom_engines";
    public static final TagKey<EntityType<?>> KINGDOM_ENGINES = TagKey.create(
            Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom_engines")
    );
    public static final EngineRegistry INSTANCE = new EngineRegistry();

    public record EngineEntry(
            String id,
            ResourceLocation entityType,
            String displayName,
            @Nullable TagKey<Structure> siteStructureTag,
            ResourceLocation relicItem,
            boolean tameable
    ) {
        public boolean matches(Entity entity) {
            String taggedId = KingdomRevival.getTagValue(entity, KingdomRevival.TAG_ENGINE_ID_PREFIX);
            if (taggedId != null) {
                return id.equals(taggedId);
            }
            return siteStructureTag != null && entityType.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()));
        }
    }

    public record DistrictEngines(
            String district,
            String theme,
            TagKey<Item> focusItemTag,
            List<EngineEntry> engines,
            boolean fallback
    ) {
        @Nullable
        public EngineEntry find(Entity entity) {
            for (EngineEntry e : engines) {
                if (e.matches(entity)) {
                    return e;
                }
            }
            return null;
        }
    }

    private final Map<String, DistrictEngines> byThemeDistrict = new HashMap<>();
    private final Map<String, DistrictEngines> byDistrict = new HashMap<>();

    public EngineRegistry() {
        super(GSON, FOLDER);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager, ProfilerFiller profiler) {
        byThemeDistrict.clear();
        byDistrict.clear();
        List<DistrictEngines> fallbacks = new ArrayList<>();
        for (var entry : objects.entrySet()) {
            try {
                if (!entry.getValue().isJsonObject()) {
                    continue;
                }
                DistrictEngines parsed = parse(entry.getValue().getAsJsonObject());
                if (parsed.fallback()) {
                    fallbacks.add(parsed);
                    continue;
                }
                byThemeDistrict.put(parsed.theme() + ":" + parsed.district(), parsed);
                byDistrict.putIfAbsent(parsed.district(), parsed);
            } catch (Exception e) {
                Constants.LOG.warn("Failed to parse kingdom engine mapping {}: {}", entry.getKey(), e.getMessage());
            }
        }
        for (DistrictEngines mapping : fallbacks) {
            byThemeDistrict.putIfAbsent(mapping.theme() + ":" + mapping.district(), mapping);
            byDistrict.putIfAbsent(mapping.district(), mapping);
        }
        Constants.LOG.info("Loaded {} kingdom engine district mappings", byThemeDistrict.size());
    }

    public static DistrictEngines parse(JsonObject obj) {
        String district = obj.get("district").getAsString();
        String theme = obj.has("theme") ? obj.get("theme").getAsString() : "dominion";
        ResourceLocation focusId = ResourceLocation.parse(obj.get("focus_item_tag").getAsString());
        TagKey<Item> focusTag = TagKey.create(Registries.ITEM, focusId);
        JsonArray arr = obj.getAsJsonArray("engines");
        if (arr == null || arr.isEmpty()) {
            throw new IllegalArgumentException("district " + district + " requires non-empty engines array");
        }
        List<EngineEntry> engines = new ArrayList<>(arr.size());
        for (JsonElement el : arr) {
            JsonObject e = el.getAsJsonObject();
            String id = e.get("id").getAsString();
            ResourceLocation entityType = ResourceLocation.parse(e.get("entity_type").getAsString());
            String displayName = e.get("display_name").getAsString();
            TagKey<Structure> siteTag = e.has("site_structure_tag") && !e.get("site_structure_tag").isJsonNull()
                    ? TagKey.create(Registries.STRUCTURE, ResourceLocation.parse(e.get("site_structure_tag").getAsString()))
                    : null;
            ResourceLocation relicItem = ResourceLocation.parse(e.get("relic_item").getAsString());
            boolean tameable = !e.has("tameable") || e.get("tameable").getAsBoolean();
            engines.add(new EngineEntry(id, entityType, displayName, siteTag, relicItem, tameable));
        }
        return new DistrictEngines(district, theme, focusTag, List.copyOf(engines), obj.has("fallback") && obj.get("fallback").getAsBoolean());
    }

    public void put(DistrictEngines engines) {
        byThemeDistrict.put(engines.theme() + ":" + engines.district(), engines);
    }

    @Nullable
    public DistrictEngines get(String theme, String districtType) {
        DistrictEngines exact = byThemeDistrict.get(theme + ":" + districtType);
        return exact != null ? exact : byDistrict.get(districtType);
    }

    @Nullable
    public DistrictEngines findByFocus(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        for (DistrictEngines d : byThemeDistrict.values()) {
            if (stack.is(d.focusItemTag())) {
                return d;
            }
        }
        return null;
    }

    @Nullable
    public EngineEntry find(Entity entity) {
        for (DistrictEngines d : byThemeDistrict.values()) {
            EngineEntry e = d.find(entity);
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    @Nullable
    public EngineEntry findByRelic(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (DistrictEngines d : byThemeDistrict.values()) {
            for (EngineEntry e : d.engines()) {
                if (e.relicItem().equals(key)) {
                    return e;
                }
            }
        }
        return null;
    }
}
