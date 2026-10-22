package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.gametest.VaelithGameTests;
import com.mervyn.vaelith.platform.NeoForgeRegistryHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

@Mod(Constants.MOD_ID)
public class VaelithNeoForge {

    public VaelithNeoForge(IEventBus eventBus) {
        Vaelith.init();
        NeoForgeRegistryHelper.register(eventBus);
        eventBus.addListener((RegisterGameTestsEvent e) -> e.register(VaelithGameTests.class));
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> VaelithCommands.register(e.getDispatcher()));
    }
}
