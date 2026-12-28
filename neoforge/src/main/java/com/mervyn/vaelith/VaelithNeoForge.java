package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTrades;
import com.mervyn.vaelith.item.VisitedSites;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.platform.NeoForgeRegistryHelper;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

@Mod(Constants.MOD_ID)
public class VaelithNeoForge {

    public VaelithNeoForge(IEventBus eventBus) {
        Vaelith.init();
        NeoForgeRegistryHelper.register(eventBus);
        DeferredRegister<MapCodec<? extends BiomeModifier>> modifiers = DeferredRegister.create(NeoForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, Constants.MOD_ID);
        modifiers.register("clear_spawns", () -> ClearSpawns.CODEC);
        modifiers.register(eventBus);
        eventBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinel.createAttributes().build());
            e.put(VaelithEntities.KINGDOM_FOLK.get(), KingdomFolk.createAttributes().build());
        });
        eventBus.addListener((AddPackFindersEvent e) -> {
            if (Services.PLATFORM.isModLoaded(RoofPack.MOD)) {
                e.addPackFinders(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "resourcepacks/" + RoofPack.NAME), PackType.SERVER_DATA, RoofPack.TITLE,
                        PackSource.create(PackSource.NO_DECORATION, false), false, Pack.Position.TOP);
            }
        });
        if (FMLEnvironment.dist.isClient()) {
            VaelithNeoForgeClient.register(eventBus);
        }
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> VaelithCommands.register(e.getDispatcher()));
        NeoForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(EngineRegistry.INSTANCE);
            e.addListener(FolkTheme.Loader.INSTANCE);
            e.addListener(FolkTrades.INSTANCE);
            e.addListener(Commission.Loader.INSTANCE);
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel server && e.getChunk() instanceof LevelChunk chunk) {
                KingdomRevival.queueChunk(server, chunk);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> KingdomRevival.onEntityDeath(e.getEntity(), e.getSource()));
        NeoForge.EVENT_BUS.addListener((LevelTickEvent.Post e) -> {
            if (e.getLevel() instanceof ServerLevel server) {
                KingdomRevival.onLevelTick(server);
                VisitedSites.onLevelTick(server);
            }
        });
    }
}
