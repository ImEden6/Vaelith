package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.platform.NeoForgeRegistryHelper;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

@Mod(Constants.MOD_ID)
public class VaelithNeoForge {

    public VaelithNeoForge(IEventBus eventBus) {
        Vaelith.init();
        NeoForgeRegistryHelper.register(eventBus);
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> VaelithCommands.register(e.getDispatcher()));
    }
}
