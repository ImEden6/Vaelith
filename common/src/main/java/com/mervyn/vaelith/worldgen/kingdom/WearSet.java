package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record WearSet(Block paving, Block mendedPaving, List<Prop> roadsides, Prop fallenLamp, List<List<Part>> litter,
                      List<Prop> beds, List<Prop> smallBeds, List<Prop> trees) {

    public record Part(BlockPos pos, BlockState block) {
        public static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Part::pos),
                BlockState.CODEC.fieldOf("block").forGetter(Part::block)
        ).apply(i, Part::new));
    }

    public record Paving(Block worn, Block mended) {
        public static final Codec<Paving> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("worn").forGetter(Paving::worn),
                BuiltInRegistries.BLOCK.byNameCodec().fieldOf("mended").forGetter(Paving::mended)
        ).apply(i, Paving::new));
    }

    public record Prop(List<Part> dead, List<Part> revived, List<Part> rebuilt, Optional<Paving> paving) {
        public static final Codec<Prop> CODEC = RecordCodecBuilder.create(i -> i.group(
                Part.CODEC.listOf().fieldOf("dead").forGetter(Prop::dead),
                Part.CODEC.listOf().optionalFieldOf("revived", List.of()).forGetter(Prop::revived),
                Part.CODEC.listOf().optionalFieldOf("rebuilt", List.of()).forGetter(Prop::rebuilt),
                Paving.CODEC.optionalFieldOf("paving").forGetter(Prop::paving)
        ).apply(i, Prop::new));

        List<Part> at(int stage) {
            return stage == 0 ? dead : stage == 1 ? revived : rebuilt;
        }
    }

    public static final Codec<WearSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            BuiltInRegistries.BLOCK.byNameCodec().fieldOf("paving").forGetter(WearSet::paving),
            BuiltInRegistries.BLOCK.byNameCodec().fieldOf("mended_paving").forGetter(WearSet::mendedPaving),
            ExtraCodecs.nonEmptyList(Prop.CODEC.listOf()).fieldOf("roadsides").forGetter(WearSet::roadsides),
            Prop.CODEC.fieldOf("fallen_lamp").forGetter(WearSet::fallenLamp),
            ExtraCodecs.nonEmptyList(Part.CODEC.listOf().listOf()).fieldOf("litter").forGetter(WearSet::litter),
            Prop.CODEC.listOf().optionalFieldOf("beds", List.of()).forGetter(WearSet::beds),
            Prop.CODEC.listOf().optionalFieldOf("small_beds", List.of()).forGetter(WearSet::smallBeds),
            Prop.CODEC.listOf().optionalFieldOf("trees", List.of()).forGetter(WearSet::trees)
    ).apply(i, WearSet::new));

    Prop prop(KingdomWear.Site site) {
        return switch (site.kind()) {
            case ROADSIDE -> {
                Prop prop = roadsides.get(site.pick());
                yield new Prop(prop.dead, prop.revived, prop.rebuilt, Optional.of(new Paving(paving, mendedPaving)));
            }
            case FALLEN_LAMP -> fallenLamp;
            case LITTER -> new Prop(litter.get(site.pick()), List.of(), List.of(), Optional.empty());
            case BED -> beds.get(site.pick());
            case SMALL_BED -> smallBeds.get(site.pick());
            case TREE -> trees.get(site.pick());
        };
    }

    KingdomWear.Choices choices() {
        return new KingdomWear.Choices(Map.of(KingdomWear.Kind.ROADSIDE, roadsides.size(), KingdomWear.Kind.FALLEN_LAMP, 1, KingdomWear.Kind.LITTER, litter.size(),
                KingdomWear.Kind.BED, beds.size(), KingdomWear.Kind.SMALL_BED, smallBeds.size(), KingdomWear.Kind.TREE, trees.size()),
                trees.stream().map(tree -> Stream.of(tree.dead, tree.revived, tree.rebuilt).flatMap(List::stream)
                        .map(part -> new KingdomLayout.Point(part.pos().getX(), part.pos().getZ())).collect(Collectors.toSet())).toList());
    }
}
