package com.mervyn.vaelith;

import com.mervyn.vaelith.platform.services.IPlatformHelper;
import com.mervyn.vaelith.platform.services.IRegistryHelper;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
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

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class ModStart {

    public static void startMod(Path work) throws Exception {
        Path services = work.resolve("services");
        Files.createDirectories(services);
        Map<String, URL> offered = new HashMap<>();
        for (var service : Map.of(IPlatformHelper.class, Bare.class, IRegistryHelper.class, Registers.class).entrySet()) {
            Path file = Files.writeString(services.resolve(service.getKey().getName()), service.getValue().getName());
            offered.put("META-INF/services/" + service.getKey().getName(), file.toUri().toURL());
        }
        Thread.currentThread().setContextClassLoader(new ClassLoader(ModStart.class.getClassLoader()) {
            @Override
            public Enumeration<URL> getResources(String name) throws IOException {
                return offered.containsKey(name) ? Collections.enumeration(List.of(offered.get(name))) : super.getResources(name);
            }
        });
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        Field frozen = MappedRegistry.class.getDeclaredField("frozen");
        Field waiting = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        frozen.setAccessible(true);
        waiting.setAccessible(true);
        List<Registry<?>> thawed = new ArrayList<>();
        for (Registry<?> registry : BuiltInRegistries.REGISTRY) {
            thawed.add(registry);
            frozen.set(registry, false);
            if (List.of(Registries.BLOCK, Registries.ITEM, Registries.ENTITY_TYPE, Registries.FLUID).contains(registry.key())) {
                waiting.set(registry, new IdentityHashMap<>());
            }
        }
        Vaelith.init();
        thawed.forEach(Registry::freeze);
        for (Block block : BuiltInRegistries.BLOCK) {
            if (BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Constants.MOD_ID)) {
                for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                    Block.BLOCK_STATE_REGISTRY.add(state);
                    state.initCache();
                }
            }
        }
    }

    public static final class Bare implements IPlatformHelper {
        @Override
        public String getPlatformName() {
            return "a bare server";
        }

        @Override
        public boolean isModLoaded(String modId) {
            return false;
        }

        @Override
        public boolean isDevelopmentEnvironment() {
            return true;
        }
    }

    public static final class Registers implements IRegistryHelper {

        private static <V, T extends V> Supplier<T> add(Registry<V> registry, String name, T value) {
            Registry.register(registry, new ResourceLocation(Constants.MOD_ID, name), value);
            return () -> value;
        }

        @Override
        public <T extends Block> Supplier<T> registerBlock(String name, Supplier<T> block) {
            return add(BuiltInRegistries.BLOCK, name, block.get());
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends BlockEntity> Supplier<BlockEntityType<T>> registerBlockEntity(String name, BiFunction<BlockPos, BlockState, T> factory, List<Supplier<? extends Block>> blocks) {
            try {
                Constructor<?> constructor = BlockEntityType.class.getDeclaredConstructors()[0];
                constructor.setAccessible(true);
                Class<?> maker = constructor.getParameterTypes()[0];
                Object made = Proxy.newProxyInstance(maker.getClassLoader(), new Class<?>[]{maker}, (self, method, args) -> factory.apply((BlockPos) args[0], (BlockState) args[1]));
                Set<Block> on = blocks.stream().map(Supplier::get).collect(Collectors.toSet());
                return add(BuiltInRegistries.BLOCK_ENTITY_TYPE, name, (BlockEntityType<T>) constructor.newInstance(made, on, null));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public <T extends Item> Supplier<T> registerItem(String name, Supplier<T> item) {
            return add(BuiltInRegistries.ITEM, name, item.get());
        }

        @Override
        public Supplier<CreativeModeTab> registerCreativeTab(String name, Component title, Supplier<ItemStack> icon, CreativeModeTab.DisplayItemsGenerator items) {
            return add(BuiltInRegistries.CREATIVE_MODE_TAB, name, CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0).title(title).icon(icon).displayItems(items).build());
        }

        @Override
        public <P extends StructureProcessor> Supplier<StructureProcessorType<P>> registerStructureProcessor(String name, Supplier<StructureProcessorType<P>> type) {
            return add(BuiltInRegistries.STRUCTURE_PROCESSOR, name, type.get());
        }

        @Override
        public <S extends Structure> Supplier<StructureType<S>> registerStructureType(String name, Supplier<StructureType<S>> type) {
            return add(BuiltInRegistries.STRUCTURE_TYPE, name, type.get());
        }

        @Override
        public <E extends StructurePoolElement> Supplier<StructurePoolElementType<E>> registerPoolElement(String name, Supplier<StructurePoolElementType<E>> type) {
            return add(BuiltInRegistries.STRUCTURE_POOL_ELEMENT, name, type.get());
        }

        @Override
        public Supplier<StructurePieceType> registerStructurePiece(String name, Supplier<StructurePieceType> type) {
            return add(BuiltInRegistries.STRUCTURE_PIECE, name, type.get());
        }

        @Override
        public <P extends StructurePlacement> Supplier<StructurePlacementType<P>> registerStructurePlacement(String name, Supplier<StructurePlacementType<P>> type) {
            return add(BuiltInRegistries.STRUCTURE_PLACEMENT, name, type.get());
        }

        @Override
        public Supplier<LootItemConditionType> registerLootCondition(String name, Supplier<LootItemConditionType> type) {
            return add(BuiltInRegistries.LOOT_CONDITION_TYPE, name, type.get());
        }

        @Override
        public <T extends Entity> Supplier<EntityType<T>> registerEntity(String name, Supplier<EntityType<T>> type) {
            return add(BuiltInRegistries.ENTITY_TYPE, name, type.get());
        }

        @Override
        public Supplier<SimpleParticleType> registerParticle(String name) {
            return add(BuiltInRegistries.PARTICLE_TYPE, name, new SimpleParticleType(false) {
            });
        }

        @Override
        public void registerAttribute(String name, Attribute attribute) {
            add(BuiltInRegistries.ATTRIBUTE, name, attribute);
        }

        @Override
        public <T extends Mob> Supplier<Item> registerSpawnEgg(String name, Supplier<EntityType<T>> type, int background, int highlight) {
            return add(BuiltInRegistries.ITEM, name, new SpawnEggItem(type.get(), background, highlight, new Item.Properties()));
        }
    }
}
