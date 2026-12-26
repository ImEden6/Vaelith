package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

public record WoundSet(double roofShare, double paneShare, Map<ResourceLocation, Choice> templates) implements Dressing {

    public record Choice(List<ResourceLocation> roof, List<ResourceLocation> panes) {
        public static final Codec<Choice> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.listOf().optionalFieldOf("roof", List.of()).forGetter(Choice::roof),
                ResourceLocation.CODEC.listOf().optionalFieldOf("panes", List.of()).forGetter(Choice::panes)
        ).apply(i, Choice::new));
        private static final Choice NONE = new Choice(List.of(), List.of());
    }

    public static final Codec<WoundSet> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.doubleRange(0, 1).optionalFieldOf("roof_share", 0.25).forGetter(WoundSet::roofShare),
            Codec.doubleRange(0, 1).optionalFieldOf("pane_share", 0.45).forGetter(WoundSet::paneShare),
            Codec.unboundedMap(ResourceLocation.CODEC, Choice.CODEC).fieldOf("templates").forGetter(WoundSet::templates)
    ).apply(i, WoundSet::new));

    private static final int APART = 12;
    private static final int FRONT = 3;
    private static final Set<Kind> SHOWPIECES = Set.of(Kind.AVENUE, Kind.PLAZA, Kind.ARCADE);
    private static final int ROOF_SALT = 9176;
    private static final int PANE_SALT = 9177;

    @Override
    public Map<Lot, Look> choose(KingdomLayout layout) {
        List<Lot> homes = layout.lots().stream().filter(lot -> !of(lot).roof.isEmpty()).toList();
        List<Lot> open = homes.stream().filter(lot -> !facesAShowpiece(layout.ground(), lot))
                .sorted(Comparator.comparingInt((Lot lot) -> toALamp(layout.lamps(), lot)).thenComparingDouble(lot -> roll(lot, ROOF_SALT))).toList();
        long wanted = Math.round(homes.size() * roofShare);
        List<Lot> torn = new ArrayList<>();
        for (Lot lot : open) {
            if (torn.size() < wanted && torn.stream().noneMatch(other -> other.rect().inflate(APART).intersects(lot.rect()))) {
                torn.add(lot);
            }
        }
        Map<Lot, Look> wounds = new HashMap<>();
        for (Lot lot : layout.lots()) {
            if (torn.contains(lot)) {
                wounds.put(lot, pick(of(lot).roof, lot, ROOF_SALT));
            } else if (!of(lot).panes.isEmpty() && roll(lot, PANE_SALT) < paneShare) {
                wounds.put(lot, pick(of(lot).panes, lot, PANE_SALT));
            }
        }
        return wounds;
    }

    @Override
    public Map<ResourceLocation, List<Look>> looks() {
        Map<ResourceLocation, List<Look>> looks = new HashMap<>();
        templates.forEach((template, choice) -> looks.put(template, Stream.concat(choice.roof.stream(), choice.panes.stream()).map(WoundSet::look).toList()));
        return looks;
    }

    private static Look look(ResourceLocation wound) {
        return new Look(List.of(wound), List.of());
    }

    private Choice of(Lot lot) {
        return templates.getOrDefault(lot.template(), Choice.NONE);
    }

    private static double roll(Lot lot, int salt) {
        return KingdomCavern.hash01(salt, lot.rect().minX(), lot.rect().minZ());
    }

    private static Look pick(List<ResourceLocation> wounds, Lot lot, int salt) {
        return look(wounds.get((int) (KingdomCavern.hash01(salt, lot.rect().maxX(), lot.rect().maxZ()) * wounds.size())));
    }

    private static Point door(Lot lot) {
        Rect rect = lot.rect();
        int depth = (lot.turns() & 1) == 0 ? rect.sizeZ() : rect.sizeX();
        int width = (lot.turns() & 1) == 0 ? rect.sizeX() : rect.sizeZ();
        return lot.inWorld(width / 2, depth - 1);
    }

    static boolean facesAShowpiece(KingdomGround ground, Lot lot) {
        Point door = door(lot);
        for (int far = 1; far <= FRONT; far++) {
            Point at = door.step(lot.turns(), far);
            if (SHOWPIECES.contains(ground.kind(at.x(), at.z()))) {
                return true;
            }
        }
        return false;
    }

    static int toALamp(List<Lamp> lamps, Lot lot) {
        Point door = door(lot);
        return lamps.stream().filter(Lamp::lit).mapToInt(lamp -> Math.max(Math.abs(lamp.at().x() - door.x()), Math.abs(lamp.at().z() - door.z()))).min().orElse(Integer.MAX_VALUE);
    }
}
