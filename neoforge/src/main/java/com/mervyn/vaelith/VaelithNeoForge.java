package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.Commission;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTrades;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.gametest.TemplateGameTests;
import com.mervyn.vaelith.gametest.DominionGameTests;
import com.mervyn.vaelith.gametest.SealGameTests;
import com.mervyn.vaelith.gametest.ArtefactGameTests;
import com.mervyn.vaelith.gametest.KingdomGameTests;
import com.mervyn.vaelith.gametest.RevivalGameTests;
import com.mervyn.vaelith.gametest.AltarGameTests;
import com.mervyn.vaelith.gametest.FolkGameTests;
import com.mervyn.vaelith.gametest.FolkLifeGameTests;
import com.mervyn.vaelith.gametest.WorksGameTests;
import com.mervyn.vaelith.platform.NeoForgeRegistryHelper;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

@Mod(Constants.MOD_ID)
public class VaelithNeoForge {

    public VaelithNeoForge(IEventBus eventBus) {
        Vaelith.init();
        NeoForgeRegistryHelper.register(eventBus);
        eventBus.addListener((RegisterGameTestsEvent e) -> {
            e.register(TemplateGameTests.class);
            e.register(DominionGameTests.class);
            e.register(SealGameTests.class);
            e.register(ArtefactGameTests.class);
            e.register(KingdomGameTests.class);
            e.register(RevivalGameTests.class);
            e.register(AltarGameTests.class);
            e.register(FolkGameTests.class);
            e.register(FolkLifeGameTests.class);
            e.register(WorksGameTests.class);
        });
        eventBus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinel.createAttributes().build());
            e.put(VaelithEntities.KINGDOM_FOLK.get(), KingdomFolk.createAttributes().build());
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
            }
        });
    }
}
