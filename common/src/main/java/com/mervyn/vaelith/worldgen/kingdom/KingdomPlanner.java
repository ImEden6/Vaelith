package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class KingdomPlanner {

    public static final int MAX_EXTENT = 124;
    private static final int KNEE = 1;
    private static final Set<String> EMPTY = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:structure_void");

    public record Template(int sizeX, int sizeY, int sizeZ, List<Point> blocked) {

        public static Template of(Vec3i size) {
            return new Template(size.getX(), size.getY(), size.getZ(), List.of());
        }

        public static Template of(CompoundTag saved) {
            ListTag size = saved.getList("size", Tag.TAG_INT);
            ListTag states = saved.getList("palette", Tag.TAG_COMPOUND);
            List<Point> blocked = new ArrayList<>();
            for (Tag entry : saved.getList("blocks", Tag.TAG_COMPOUND)) {
                CompoundTag block = (CompoundTag) entry;
                ListTag at = block.getList("pos", Tag.TAG_INT);
                if (at.getInt(1) == KNEE && !EMPTY.contains(states.getCompound(block.getInt("state")).getString("Name"))) {
                    blocked.add(new Point(at.getInt(0), at.getInt(2)));
                }
            }
            return new Template(size.getInt(0), size.getInt(1), size.getInt(2), List.copyOf(blocked));
        }
    }

    private KingdomPlanner() {
    }

    public static Optional<KingdomLayout> plan(CitySettings city, Map<ResourceLocation, Template> templates, long seed) {
        return Optional.empty();
    }
}
