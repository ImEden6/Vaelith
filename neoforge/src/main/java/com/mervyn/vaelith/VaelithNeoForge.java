package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.gametest.TemplateGameTests;
import com.mervyn.vaelith.gametest.DominionGameTests;
import com.mervyn.vaelith.gametest.SealGameTests;
import com.mervyn.vaelith.gametest.ArtefactGameTests;
import com.mervyn.vaelith.gametest.KingdomGameTests;
import com.mervyn.vaelith.platform.NeoForgeRegistryHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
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
        });
        eventBus.addListener((EntityAttributeCreationEvent e) -> e.put(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinel.createAttributes().build()));
        if (FMLEnvironment.dist.isClient()) {
            VaelithNeoForgeClient.register(eventBus);
        }
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> VaelithCommands.register(e.getDispatcher()));
    }
}
