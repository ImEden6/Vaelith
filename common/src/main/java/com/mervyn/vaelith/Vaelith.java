package com.mervyn.vaelith;

import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithBlockEntities;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithCreativeTabs;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.registry.VaelithLootConditions;
import com.mervyn.vaelith.registry.VaelithMapDecorations;
import com.mervyn.vaelith.registry.VaelithParticles;
import com.mervyn.vaelith.registry.VaelithProcessors;
import com.mervyn.vaelith.registry.VaelithStructures;

public class Vaelith {

    public static void init() {
        Constants.LOG.info("Initializing {} on {}", Constants.MOD_NAME, Services.PLATFORM.getPlatformName());
        VaelithBlocks.init();
        VaelithBlockEntities.init();
        VaelithEntities.init();
        VaelithMapDecorations.init();
        VaelithParticles.init();
        VaelithItems.init();
        VaelithProcessors.init();
        VaelithLootConditions.init();
        VaelithStructures.init();
        VaelithCreativeTabs.init();
    }
}
