package com.mervyn.vaelith.gametest.mixin;

import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GameTestInfo.class)
public interface GameTestInfoAccessor {

    @Accessor("structureBlockEntity")
    StructureBlockEntity vaelith$structureBlock();
}
