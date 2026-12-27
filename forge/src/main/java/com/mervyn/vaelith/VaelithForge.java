package com.mervyn.vaelith;

import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTrades;
import com.mervyn.vaelith.item.VisitedSites;
import com.mervyn.vaelith.platform.ForgeRegistryHelper;
import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithAttributes;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mojang.serialization.Codec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEquipmentChangeEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.resource.PathPackResources;

import java.nio.file.Path;

@Mod(Constants.MOD_ID)
public class VaelithForge {

    public VaelithForge() {
        IEventBus eventBus = FMLJavaModLoadingContext.get().getModEventBus();
        Vaelith.init();
        ForgeRegistryHelper.register(eventBus);
        DeferredRegister<Codec<? extends BiomeModifier>> modifiers = DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, Constants.MOD_ID);
        modifiers.register("clear_spawns", () -> ClearSpawns.CODEC);
        modifiers.register(eventBus);
        eventBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinel.createAttributes().build());
            e.put(VaelithEntities.KINGDOM_FOLK.get(), KingdomFolk.createAttributes().build());
        });
        eventBus.addListener((AddPackFindersEvent e) -> {
            if (e.getPackType() == PackType.SERVER_DATA && Services.PLATFORM.isModLoaded(RoofPack.MOD)) {
                Path roofs = ModList.get().getModFileById(Constants.MOD_ID).getFile().findResource("resourcepacks", RoofPack.NAME);
                Pack pack = Pack.readMetaAndCreate("mod/" + Constants.MOD_ID + ":resourcepacks/" + RoofPack.NAME, RoofPack.TITLE, false, id -> new PathPackResources(id, true, roofs),
                        PackType.SERVER_DATA, Pack.Position.TOP, PackSource.create(PackSource.NO_DECORATION, false));
                e.addRepositorySource(packs -> packs.accept(pack));
            }
        });
        if (FMLEnvironment.dist.isClient()) {
            VaelithForgeClient.register(eventBus);
        }
        MinecraftForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> VaelithCommands.register(e.getDispatcher()));
        MinecraftForge.EVENT_BUS.addListener((AddReloadListenerEvent e) -> {
            e.addListener(EngineRegistry.INSTANCE);
            e.addListener(FolkTheme.Loader.INSTANCE);
            e.addListener(FolkTrades.INSTANCE);
            e.addListener(Commission.Loader.INSTANCE);
        });
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel server && e.getChunk() instanceof LevelChunk chunk) {
                KingdomRevival.queueChunk(server, chunk);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((LivingDeathEvent e) -> KingdomRevival.onEntityDeath(e.getEntity(), e.getSource()));
        MinecraftForge.EVENT_BUS.addListener((TickEvent.LevelTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END && e.level instanceof ServerLevel server) {
                KingdomRevival.onLevelTick(server);
                VisitedSites.onLevelTick(server);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((LivingEquipmentChangeEvent e) -> {
            AttributeMap attributes = e.getEntity().getAttributes();
            attributes.removeAttributeModifiers(reach(e.getFrom(), e.getSlot()));
            attributes.addTransientAttributeModifiers(reach(e.getTo(), e.getSlot()));
        });
    }

    private static Multimap<Attribute, AttributeModifier> reach(ItemStack stack, EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> reach = HashMultimap.create();
        reach.putAll(ForgeMod.ENTITY_REACH.get(), stack.getAttributeModifiers(slot).get(VaelithAttributes.ENTITY_INTERACTION_RANGE));
        return reach;
    }
}
