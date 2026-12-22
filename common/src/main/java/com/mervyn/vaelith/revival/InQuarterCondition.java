package com.mervyn.vaelith.revival;

import com.mervyn.vaelith.registry.VaelithLootConditions;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterMatch;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

public record InQuarterCondition(String quarter) implements LootItemCondition {

    public static final MapCodec<InQuarterCondition> CODEC =
            Codec.STRING.fieldOf("quarter").xmap(InQuarterCondition::new, InQuarterCondition::quarter);

    @Override
    public LootItemConditionType getType() {
        return VaelithLootConditions.IN_QUARTER.get();
    }

    @Override
    public Set<LootContextParam<?>> getReferencedContextParams() {
        return Set.of(LootContextParams.ORIGIN);
    }

    @Override
    public boolean test(LootContext context) {
        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null) {
            return false;
        }
        QuarterMatch match = KingdomRevivalData.get(context.getLevel()).findQuarterAt(BlockPos.containing(origin));
        return match != null && match.quarter().districtType().equals(quarter);
    }
}
