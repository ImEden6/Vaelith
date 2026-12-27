package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraftforge.event.RegisterGameTestsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

@Mod.EventBusSubscriber(modid = Constants.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class GameTestRegistry {

    private static final List<Class<?>> ALL = List.of(
            TemplateGameTests.class,
            DominionGameTests.class,
            SealGameTests.class,
            ArtefactGameTests.class,
            KingdomGameTests.class,
            KingdomWearGameTests.class,
            DressingGameTests.class,
            LandingGameTests.class,
            RevivalGameTests.class,
            AltarGameTests.class,
            FolkGameTests.class,
            FolkLifeGameTests.class,
            PeopleGameTests.class,
            WorksGameTests.class,
            BelongingsGameTests.class,
            GroundGameTests.class,
            WayUpGameTests.class,
            RuinGameTests.class,
            SilentGameTests.class,
            TwinGameTests.class,
            CompatGameTests.class,
            BeastwrightGameTests.class,
            ReachGameTests.class
    );

    @SubscribeEvent
    public static void register(RegisterGameTestsEvent e) {
        if (System.getenv("VAELITH_TEST_NAME") != null) {
            e.register(GameTestRegistry.class);
            return;
        }
        String only = System.getenv("VAELITH_TESTS");
        if (only == null) {
            ALL.forEach(e::register);
            return;
        }
        List<String> names = Arrays.stream(only.split(",")).map(name -> name + "GameTests").toList();
        List<Class<?>> wanted = ALL.stream().filter(tests -> names.contains(tests.getSimpleName())).toList();
        if (wanted.size() != names.size()) {
            Constants.LOG.error("VAELITH_TESTS={} names a group that doesn't exist", only);
            Runtime.getRuntime().halt(1);
        }
        wanted.forEach(e::register);
    }

    @GameTestGenerator
    public static List<TestFunction> named() throws ReflectiveOperationException {
        String part = System.getenv("VAELITH_TEST_NAME");
        List<TestFunction> named = new ArrayList<>();
        for (Class<?> tests : ALL) {
            for (Method method : tests.getDeclaredMethods()) {
                if (method.isAnnotationPresent(GameTestGenerator.class)) {
                    ((Collection<?>) method.invoke(null)).stream().map(TestFunction.class::cast).filter(test -> test.getTestName().contains(part)).forEach(named::add);
                }
            }
        }
        if (named.isEmpty()) {
            Constants.LOG.error("No game test has {} in its name", part);
            Runtime.getRuntime().halt(1);
        }
        return named;
    }
}
