package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.Constants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.jetbrains.annotations.Nullable;

// Map markers are a fixed list on 1.20.1. Ours go to the client as a vanilla marker nothing else uses, and the way it's turned says which one it is
public enum ChartMarker implements StringRepresentable {

    PALE_KINGDOM("pale_kingdom", 0x76A8C4),
    DEEP_KINGDOM("deep_kingdom", 0xA28054);

    public static final StringRepresentable.EnumCodec<ChartMarker> CODEC = StringRepresentable.fromEnum(ChartMarker::values);
    private static final MapDecoration.Type CARRIER = MapDecoration.Type.TARGET_POINT;
    private static final double TURN = 360 / 16.0;

    private final ResourceLocation id;
    private final int mapColour;

    ChartMarker(String name, int mapColour) {
        this.id = new ResourceLocation(Constants.MOD_ID, name);
        this.mapColour = mapColour;
    }

    @Override
    public String getSerializedName() {
        return id.toString();
    }

    public ResourceLocation texture() {
        return id.withPath(path -> "textures/map/decorations/" + path + ".png");
    }

    public void mark(ItemStack map, BlockPos target) {
        MapItemSavedData.addTargetDecoration(map, target, "+", CARRIER);
        map.getTag().getList("Decorations", Tag.TAG_COMPOUND).getCompound(0).putDouble("rot", (ordinal() + 1) * TURN);
        map.getOrCreateTagElement(ItemStack.TAG_DISPLAY).putInt("MapColor", mapColour);
    }

    @Nullable
    public static ChartMarker of(MapDecoration decoration) {
        int turns = decoration.getRot();
        return decoration.getType() == CARRIER && turns > 0 && turns <= values().length ? values()[turns - 1] : null;
    }
}
