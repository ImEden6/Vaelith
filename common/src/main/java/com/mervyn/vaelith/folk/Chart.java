package com.mervyn.vaelith.folk;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public record Chart(TagKey<Structure> structure, Holder<MapDecorationType> marker, String name, ItemCost buy, int maxUses) {

    public static final Codec<Chart> CODEC = RecordCodecBuilder.create(i -> i.group(
            TagKey.hashedCodec(Registries.STRUCTURE).fieldOf("structure").forGetter(Chart::structure),
            MapDecorationType.CODEC.fieldOf("marker").forGetter(Chart::marker),
            Codec.STRING.fieldOf("name").forGetter(Chart::name),
            ItemCost.CODEC.fieldOf("buy").forGetter(Chart::buy),
            ExtraCodecs.POSITIVE_INT.fieldOf("maxUses").forGetter(Chart::maxUses)
    ).apply(i, Chart::new));
    private static final int SEARCH_RINGS = 16;
    private static final byte SCALE = 2;

    public record Drawn(int map, BlockPos target) {

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("Map", map);
            tag.putLong("Target", target.asLong());
            return tag;
        }

        public static Drawn load(CompoundTag tag) {
            return new Drawn(tag.getInt("Map"), BlockPos.of(tag.getLong("Target")));
        }
    }

    @Nullable
    public Drawn draw(ServerLevel level, BlockPos from) {
        BlockPos target = level.findNearestMapStructure(structure, from, SEARCH_RINGS, false);
        return target == null ? null : draw(level, target.getX(), target.getZ());
    }

    public static Drawn draw(ServerLevel level, int x, int z) {
        ItemStack map = MapItem.create(level, x, z, SCALE, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        return new Drawn(map.get(DataComponents.MAP_ID).id(), new BlockPos(x, 0, z));
    }

    public MerchantOffer offer(Drawn drawn) {
        return new MerchantOffer(buy, copy(drawn), maxUses, 0, 0);
    }

    public ItemStack copy(Drawn drawn) {
        ItemStack map = new ItemStack(Items.FILLED_MAP);
        map.set(DataComponents.MAP_ID, new MapId(drawn.map()));
        map.set(DataComponents.ITEM_NAME, Component.translatable(name));
        map.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable(name + ".depth").withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false)))));
        MapItemSavedData.addTargetDecoration(map, drawn.target(), "+", marker);
        return map;
    }
}
