package com.mervyn.vaelith.platform;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.platform.services.IRegistryHelper;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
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

public class FabricRegistryHelper implements IRegistryHelper {

    @Override
    public <T extends Block> Supplier<T> registerBlock(String name, Supplier<T> block) {
        T registered = Registry.register(
                BuiltInRegistries.BLOCK,
                new ResourceLocation(Constants.MOD_ID, name),
                block.get()
        );
        return () -> registered;
    }

    @Override
    public <T extends BlockEntity> Supplier<BlockEntityType<T>> registerBlockEntity(String name, BiFunction<BlockPos, BlockState, T> factory, List<Supplier<? extends Block>> blocks) {
        BlockEntityType<T> registered = Registry.register(
                BuiltInRegistries.BLOCK_ENTITY_TYPE,
                new ResourceLocation(Constants.MOD_ID, name),
                FabricBlockEntityTypeBuilder.create(factory::apply, blocks.stream().map(Supplier::get).toArray(Block[]::new)).build()
        );
        return () -> registered;
    }

    @Override
    public <T extends Item> Supplier<T> registerItem(String name, Supplier<T> item) {
        T registered = Registry.register(
                BuiltInRegistries.ITEM,
                new ResourceLocation(Constants.MOD_ID, name),
                item.get()
        );
        return () -> registered;
    }

    @Override
    public Supplier<CreativeModeTab> registerCreativeTab(
            String name,
            Component title,
            Supplier<ItemStack> icon,
            CreativeModeTab.DisplayItemsGenerator items
    ) {
        CreativeModeTab tab = FabricItemGroup.builder()
                .title(title)
                .icon(icon)
                .displayItems(items)
                .build();
        CreativeModeTab registered = Registry.register(
                BuiltInRegistries.CREATIVE_MODE_TAB,
                new ResourceLocation(Constants.MOD_ID, name),
                tab
        );
        return () -> registered;
    }

    @Override
    public <P extends StructureProcessor> Supplier<StructureProcessorType<P>> registerStructureProcessor(
            String name,
            Supplier<StructureProcessorType<P>> type
    ) {
        StructureProcessorType<P> registered = Registry.register(
                BuiltInRegistries.STRUCTURE_PROCESSOR,
                new ResourceLocation(Constants.MOD_ID, name),
                type.get()
        );
        return () -> registered;
    }

    @Override
    public <S extends Structure> Supplier<StructureType<S>> registerStructureType(String name, Supplier<StructureType<S>> type) {
        StructureType<S> registered = Registry.register(
                BuiltInRegistries.STRUCTURE_TYPE,
                new ResourceLocation(Constants.MOD_ID, name),
                type.get()
        );
        return () -> registered;
    }

    @Override
    public <E extends StructurePoolElement> Supplier<StructurePoolElementType<E>> registerPoolElement(String name, Supplier<StructurePoolElementType<E>> type) {
        StructurePoolElementType<E> registered = Registry.register(
                BuiltInRegistries.STRUCTURE_POOL_ELEMENT,
                new ResourceLocation(Constants.MOD_ID, name),
                type.get()
        );
        return () -> registered;
    }

    @Override
    public <P extends StructurePlacement> Supplier<StructurePlacementType<P>> registerStructurePlacement(String name, Supplier<StructurePlacementType<P>> type) {
        StructurePlacementType<P> registered = Registry.register(
                BuiltInRegistries.STRUCTURE_PLACEMENT,
                new ResourceLocation(Constants.MOD_ID, name),
                type.get()
        );
        return () -> registered;
    }

    @Override
    public Supplier<StructurePieceType> registerStructurePiece(String name, Supplier<StructurePieceType> type) {
        StructurePieceType registered = Registry.register(
                BuiltInRegistries.STRUCTURE_PIECE,
                new ResourceLocation(Constants.MOD_ID, name),
                type.get()
        );
        return () -> registered;
    }

    @Override
    public Supplier<LootItemConditionType> registerLootCondition(String name, Supplier<LootItemConditionType> type) {
        LootItemConditionType registered = Registry.register(
                BuiltInRegistries.LOOT_CONDITION_TYPE,
                new ResourceLocation(Constants.MOD_ID, name),
                type.get()
        );
        return () -> registered;
    }

    @Override
    public <T extends Entity> Supplier<EntityType<T>> registerEntity(String name, Supplier<EntityType<T>> type) {
        EntityType<T> registered = Registry.register(
                BuiltInRegistries.ENTITY_TYPE,
                new ResourceLocation(Constants.MOD_ID, name),
                type.get()
        );
        return () -> registered;
    }

    @Override
    public void registerAttribute(String name, Attribute attribute) {
        Registry.register(BuiltInRegistries.ATTRIBUTE, new ResourceLocation(Constants.MOD_ID, name), attribute);
    }

    @Override
    public Supplier<SimpleParticleType> registerParticle(String name) {
        SimpleParticleType registered = Registry.register(
                BuiltInRegistries.PARTICLE_TYPE,
                new ResourceLocation(Constants.MOD_ID, name),
                FabricParticleTypes.simple()
        );
        return () -> registered;
    }

    @Override
    public <T extends Mob> Supplier<Item> registerSpawnEgg(String name, Supplier<EntityType<T>> type, int background, int highlight) {
        return registerItem(name, () -> new SpawnEggItem(type.get(), background, highlight, new Item.Properties()));
    }
}
