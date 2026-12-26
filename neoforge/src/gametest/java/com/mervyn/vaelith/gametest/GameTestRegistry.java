package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;

@EventBusSubscriber(modid = Constants.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
final class GameTestRegistry {

    @SubscribeEvent
    static void register(RegisterGameTestsEvent e) {
        e.register(TemplateGameTests.class);
        e.register(DominionGameTests.class);
        e.register(SealGameTests.class);
        e.register(ArtefactGameTests.class);
        e.register(KingdomGameTests.class);
        e.register(KingdomWearGameTests.class);
        e.register(DressingGameTests.class);
        e.register(GroundGameTests.class);
        e.register(RevivalGameTests.class);
        e.register(AltarGameTests.class);
        e.register(FolkGameTests.class);
        e.register(FolkLifeGameTests.class);
        e.register(WorksGameTests.class);
        e.register(BelongingsGameTests.class);
        e.register(BeastwrightGameTests.class);
    }
}
