package com.mervyn.vaelith.platform.services;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Supplier;

public interface IRegistryHelper {

    <T extends Block> Supplier<T> registerBlock(String name, Supplier<T> block);

    <T extends BlockEntity> Supplier<BlockEntityType<T>> registerBlockEntity(String name, BiFunction<BlockPos, BlockState, T> factory, List<Supplier<? extends Block>> blocks);

    <T extends Item> Supplier<T> registerItem(String name, Supplier<T> item);

    Supplier<CreativeModeTab> registerCreativeTab(
            String name,
            Component title,
            Supplier<ItemStack> icon,
            CreativeModeTab.DisplayItemsGenerator items
    );

    <P extends StructureProcessor> Supplier<StructureProcessorType<P>> registerStructureProcessor(
            String name,
            Supplier<StructureProcessorType<P>> type
    );

    <S extends Structure> Supplier<StructureType<S>> registerStructureType(String name, Supplier<StructureType<S>> type);

    <E extends StructurePoolElement> Supplier<StructurePoolElementType<E>> registerPoolElement(String name, Supplier<StructurePoolElementType<E>> type);

    Supplier<StructurePieceType> registerStructurePiece(String name, Supplier<StructurePieceType> type);

    <P extends StructurePlacement> Supplier<StructurePlacementType<P>> registerStructurePlacement(String name, Supplier<StructurePlacementType<P>> type);

    Supplier<LootItemConditionType> registerLootCondition(String name, Supplier<LootItemConditionType> type);

    <T extends Entity> Supplier<EntityType<T>> registerEntity(String name, Supplier<EntityType<T>> type);

    Supplier<SimpleParticleType> registerParticle(String name);

    void registerAttribute(String name, Attribute attribute);

    <T extends Mob> Supplier<Item> registerSpawnEgg(String name, Supplier<EntityType<T>> type, int background, int highlight);
}
