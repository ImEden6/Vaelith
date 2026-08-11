package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

public class VaelithFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        Vaelith.init();
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> VaelithCommands.register(dispatcher));
    }
}
