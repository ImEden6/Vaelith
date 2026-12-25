package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.worldgen.kingdom.OldLayout.JunctionType;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

public record OldRoadSet(Plaza plaza, Strip avenue, Strip street, int lampPostHeight, Map<JunctionType, ResourceLocation> junctions) {

    public record Grid(ResourceLocation block, int spacing) {

        public static final Grid DEFAULT = new Grid(placeholder("wall_alt"), 6);

        static final Codec<Grid> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("block", DEFAULT.block).forGetter(Grid::block),
                Codec.intRange(0, 16).optionalFieldOf("spacing", DEFAULT.spacing).forGetter(Grid::spacing)
        ).apply(i, Grid::new));
    }

    public record Plaza(ResourceLocation border, ResourceLocation floor, Grid grid, int borderWidth, boolean statues, int lampSpacing, boolean innerLamps) {

        public static final Plaza DEFAULT = new Plaza(placeholder("trim"), placeholder("floor"), Grid.DEFAULT, 1, true, 8, false);

        ResourceLocation inside(int dx, int dz) {
            return grid.spacing > 0 && (dx % grid.spacing == 0 || dz % grid.spacing == 0) ? grid.block : floor;
        }

        static final Codec<Plaza> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.optionalFieldOf("border", DEFAULT.border).forGetter(Plaza::border),
                ResourceLocation.CODEC.optionalFieldOf("floor", DEFAULT.floor).forGetter(Plaza::floor),
                Grid.CODEC.optionalFieldOf("grid", Grid.DEFAULT).forGetter(Plaza::grid),
                Codec.intRange(1, 4).optionalFieldOf("border_width", DEFAULT.borderWidth).forGetter(Plaza::borderWidth),
                Codec.BOOL.optionalFieldOf("statues", DEFAULT.statues).forGetter(Plaza::statues),
                Codec.intRange(4, 32).optionalFieldOf("lamp_spacing", DEFAULT.lampSpacing).forGetter(Plaza::lampSpacing),
                Codec.BOOL.optionalFieldOf("inner_lamps", DEFAULT.innerLamps).forGetter(Plaza::innerLamps)
        ).apply(i, Plaza::new));
    }

    public record Strip(List<ResourceLocation> profile, int lampSpacing, Optional<ResourceLocation> worn) {

        public static final Strip AVENUE = new Strip(List.of(
                placeholder("trim"), placeholder("floor"), placeholder("wall_alt"), placeholder("floor"), placeholder("trim")), 10);
        public static final Strip STREET = new Strip(List.of(
                placeholder("wall_alt"), placeholder("floor"), placeholder("wall_alt")), 14);

        public Strip(List<ResourceLocation> profile, int lampSpacing) {
            this(profile, lampSpacing, Optional.empty());
        }

        public int width() {
            return profile.size();
        }

        public int half() {
            return profile.size() / 2;
        }

        static Codec<Strip> codec(Strip fallback, int widest) {
            Codec<List<ResourceLocation>> profile = ResourceLocation.CODEC.listOf().validate(list -> {
                if (list.size() % 2 == 0 || list.size() < 3 || list.size() > widest) {
                    return DataResult.error(() -> "road profile needs an odd length from 3 to " + widest + ", got " + list.size());
                }
                return list.equals(list.reversed())
                        ? DataResult.success(list)
                        : DataResult.error(() -> "road profile has to read the same from both ends: " + list);
            });
            return RecordCodecBuilder.create(i -> i.group(
                    profile.optionalFieldOf("profile", fallback.profile).forGetter(Strip::profile),
                    Codec.intRange(4, 32).optionalFieldOf("lamp_spacing", fallback.lampSpacing).forGetter(Strip::lampSpacing),
                    ResourceLocation.CODEC.optionalFieldOf("worn").forGetter(Strip::worn)
            ).apply(i, Strip::new));
        }
    }

    public static final int WIDEST_AVENUE = 15;
    public static final int WIDEST_STREET = 9;

    public static final OldRoadSet DEFAULT = new OldRoadSet(Plaza.DEFAULT, Strip.AVENUE, Strip.STREET, 2, Map.of());

    public static final Codec<OldRoadSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            Plaza.CODEC.optionalFieldOf("plaza", Plaza.DEFAULT).forGetter(OldRoadSet::plaza),
            Strip.codec(Strip.AVENUE, WIDEST_AVENUE).optionalFieldOf("avenue", Strip.AVENUE).forGetter(OldRoadSet::avenue),
            Strip.codec(Strip.STREET, WIDEST_STREET).optionalFieldOf("street", Strip.STREET).forGetter(OldRoadSet::street),
            Codec.intRange(0, 4).optionalFieldOf("lamp_post_height", 2).forGetter(OldRoadSet::lampPostHeight),
            Codec.unboundedMap(JunctionType.CODEC, ResourceLocation.CODEC).optionalFieldOf("junctions", Map.of()).forGetter(OldRoadSet::junctions)
    ).apply(i, OldRoadSet::new));

    public Stream<ResourceLocation> blocks() {
        return Stream.of(Stream.of(plaza.border, plaza.floor, plaza.grid.block), avenue.profile.stream(), street.profile.stream(), avenue.worn.stream(), street.worn.stream())
                .flatMap(s -> s);
    }

    private static ResourceLocation placeholder(String name) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "placeholder_" + name);
    }

    public Map<BlockPos, Direction> statueSpots(BoundingBox area, int y) {
        Map<BlockPos, Direction> spots = new LinkedHashMap<>();
        if (!plaza.statues()) {
            return spots;
        }
        int border = plaza.borderWidth();
        int minX = area.minX() + border;
        int maxX = area.maxX() - border;
        int minZ = area.minZ() + border;
        int maxZ = area.maxZ() - border;
        int cx = (area.minX() + area.maxX()) / 2;
        int cz = (area.minZ() + area.maxZ()) / 2;
        int mouth = avenue.half() + 2;
        spots.put(new BlockPos(minX, y, minZ), Direction.SOUTH);
        spots.put(new BlockPos(maxX, y, minZ), Direction.SOUTH);
        spots.put(new BlockPos(minX, y, maxZ), Direction.NORTH);
        spots.put(new BlockPos(maxX, y, maxZ), Direction.NORTH);
        for (int side = -1; side <= 1; side += 2) {
            spots.put(new BlockPos(cx + side * mouth, y, minZ), Direction.NORTH);
            spots.put(new BlockPos(cx + side * mouth, y, maxZ), Direction.SOUTH);
            spots.put(new BlockPos(minX, y, cz + side * mouth), Direction.WEST);
            spots.put(new BlockPos(maxX, y, cz + side * mouth), Direction.EAST);
        }
        return spots;
    }

    public List<Point> innerLamps(Rect square, Rect hall) {
        List<Point> lamps = new ArrayList<>();
        if (!plaza.innerLamps()) {
            return lamps;
        }
        int mouth = avenue.half() + 2;
        int x = (square.maxX() + hall.sizeX() / 2 + 1) / 2;
        int z = (square.maxZ() + hall.sizeZ() / 2 + 1) / 2;
        for (int side = -1; side <= 1; side += 2) {
            for (int end = -1; end <= 1; end += 2) {
                lamps.add(new Point(side * x, end * z));
                lamps.add(new Point(side * mouth, end * z));
                lamps.add(new Point(side * x, end * mouth));
            }
        }
        return lamps;
    }
}
