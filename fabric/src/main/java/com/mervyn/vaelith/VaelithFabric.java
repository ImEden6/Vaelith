package com.mervyn.vaelith;

import com.mervyn.vaelith.command.VaelithCommands;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.registry.VaelithEntities;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;

public class VaelithFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        Vaelith.init();
        FabricDefaultAttributeRegistry.register(VaelithEntities.BRONZE_SENTINEL.get(), BronzeSentinel.createAttributes());
        CommandRegistrationCallback.EVENT.register((dispatcher, context, environment) -> VaelithCommands.register(dispatcher));
    }
}
