package com.mervyn.vaelith.registry;

import com.mervyn.vaelith.block.OathAltarBlockEntity;
import com.mervyn.vaelith.platform.Services;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.function.Supplier;

public class VaelithBlockEntities {

    public static final Supplier<BlockEntityType<OathAltarBlockEntity>> OATH_ALTAR = Services.REGISTRY.registerBlockEntity(
            "oath_altar",
            OathAltarBlockEntity::new,
            VaelithBlocks.OATH_ALTAR
    );

    public static void init() {
    }
}
