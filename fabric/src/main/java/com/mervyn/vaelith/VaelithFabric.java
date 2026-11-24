package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public class VaelithFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        Vaelith.init();
        FabricDefaultAttributeRegistry.register(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinel.createAttributes());
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> VaelithCommands.register(dispatcher));
        ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new IdentifiableResourceReloadListener() {
            @Override
            public ResourceLocation getFabricId() {
                return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom_engines");
            }

            @Override
            public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager manager, ProfilerFiller prepProfiler, ProfilerFiller applyProfiler, Executor bgExecutor, Executor gameExecutor) {
                return EngineRegistry.INSTANCE.reload(barrier, manager, prepProfiler, applyProfiler, bgExecutor, gameExecutor);
            }
        });
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> KingdomRevival.onChunkLoad(world, chunk));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> KingdomRevival.onEntityDeath(entity, source));
        ServerTickEvents.END_WORLD_TICK.register(KingdomRevival::onLevelTick);
    }
}
