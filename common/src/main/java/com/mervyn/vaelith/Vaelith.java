package com.mervyn.vaelith;

import com.mervyn.vaelith.platform.Services;

public class Vaelith {
    public static void init() {
        Constants.LOG.info("Initializing {} on {}", Constants.MOD_NAME, Services.PLATFORM.getPlatformName());
    }
}
