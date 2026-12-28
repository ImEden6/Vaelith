package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public class Intruders implements ModInitializer {

    @Override
    public void onInitialize() {
        BiomeModifications.addSpawn(BiomeSelectors.tag(TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "restored_cities"))),
                MobCategory.MONSTER, EntityType.ZOMBIE_VILLAGER, 100, 4, 4);
    }
}
