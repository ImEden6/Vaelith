package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.platform.Services;
import com.mervyn.vaelith.revival.InQuarterCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

import java.util.function.Supplier;

public class VaelithLootConditions {

    public static final Supplier<LootItemConditionType> IN_QUARTER =
            Services.REGISTRY.registerLootCondition(
                    "in_quarter",
                    () -> new LootItemConditionType(new InQuarterCondition.Serializer())
            );

    public static void init() {
    }
}
