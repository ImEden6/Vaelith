package com.mervyn.vaelith;

import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;

@Mod(Constants.MOD_ID)
public class VaelithNeoForge {
    public VaelithNeoForge(IEventBus eventBus) {
        Vaelith.init();
    }
}
