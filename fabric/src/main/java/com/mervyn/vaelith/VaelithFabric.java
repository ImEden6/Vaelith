package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTrades;
import com.mervyn.vaelith.item.VisitedSites;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.MobCategory;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class VaelithFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        Vaelith.init();
        FabricDefaultAttributeRegistry.register(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinel.createAttributes());
        FabricDefaultAttributeRegistry.register(VaelithEntities.KINGDOM_FOLK.get(), KingdomFolk.createAttributes());
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> VaelithCommands.register(dispatcher));
        reload(PackType.SERVER_DATA, "kingdom_engines", EngineRegistry.INSTANCE);
        reload(PackType.SERVER_DATA, "kingdom_folk", FolkTheme.Loader.INSTANCE);
        reload(PackType.SERVER_DATA, "folk_trades", FolkTrades.INSTANCE);
        reload(PackType.SERVER_DATA, "commissions", Commission.Loader.INSTANCE);
        if (Services.PLATFORM.isModLoaded(RoofPack.MOD)) {
            ResourceManagerHelper.registerBuiltinResourcePack(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, RoofPack.NAME),
                    FabricLoader.getInstance().getModContainer(Constants.MOD_ID).orElseThrow(), RoofPack.TITLE, ResourcePackActivationType.NORMAL);
        }
        BiomeModifications.create(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "restored_cities_stay_safe")).add(ModificationPhase.REMOVALS,
                BiomeSelectors.tag(TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "restored_cities"))), biome -> biome.getSpawnSettings().clearSpawns(MobCategory.MONSTER));
        ServerChunkEvents.CHUNK_LOAD.register(KingdomRevival::queueChunk);
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> KingdomRevival.onEntityDeath(entity, source));
        ServerTickEvents.END_WORLD_TICK.register(KingdomRevival::onLevelTick);
        ServerTickEvents.END_WORLD_TICK.register(VisitedSites::onLevelTick);
    }

    static void reload(PackType type, String name, PreparableReloadListener listener) {
        ResourceManagerHelper.get(type).registerReloadListener(new IdentifiableResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, name);
            }

            @Override
            public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager manager, ProfilerFiller prepProfiler, ProfilerFiller applyProfiler, Executor bgExecutor, Executor gameExecutor) {
                return listener.reload(barrier, manager, prepProfiler, applyProfiler, bgExecutor, gameExecutor);
            }
        });
    }
}
