package com.mervyn.vaelith.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mervyn.vaelith.folk.ChartMarker;
import net.minecraft.world.level.saveddata.maps.MapDecoration;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;

@Mixin(MapItemSavedData.class)
public class MapItemSavedDataMixin {

    @Shadow
    @Final
    Map<String, MapDecoration> decorations;

    @ModifyReturnValue(method = "isExplorationMap", at = @At("RETURN"))
    private boolean vaelith$chartsStayTheirSize(boolean exploration) {
        return exploration || decorations.values().stream().anyMatch(decoration -> ChartMarker.of(decoration) != null);
    }
}
