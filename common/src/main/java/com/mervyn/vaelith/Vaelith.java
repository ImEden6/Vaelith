package com.mervyn.vaelith;

import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithCreativeTabs;

public class Vaelith {

    public static void init() {
        Constants.LOG.info("Initializing {} on {}", Constants.MOD_NAME, Services.PLATFORM.getPlatformName());
        VaelithBlocks.init();
        VaelithCreativeTabs.init();
    }
}
