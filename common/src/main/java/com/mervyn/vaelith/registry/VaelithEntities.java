package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.platform.Services;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import java.util.function.Supplier;

public class VaelithEntities {

    public static final Supplier<EntityType<BronzeSentinel>> BRONZE_SENTINEL = Services.REGISTRY.registerEntity(
            "bronze_sentinel",
            () -> EntityType.Builder.of(BronzeSentinel::new, MobCategory.MONSTER)
                    .sized(1.2f, 2.8f)
                    .eyeHeight(2.35f)
                    .fireImmune()
                    .clientTrackingRange(10)
                    .build("bronze_sentinel")
    );

    public static final Supplier<EntityType<KingdomFolk>> KINGDOM_FOLK = Services.REGISTRY.registerEntity(
            "kingdom_folk",
            () -> EntityType.Builder.of(KingdomFolk::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .noSave()
                    .clientTrackingRange(6)
                    .build("kingdom_folk")
    );

    public static void init() {
    }
}
