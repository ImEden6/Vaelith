package com.mervyn.vaelith.client;

import com.mervyn.vaelith.StrictCodecs;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record Wardrobe(List<String> skin, List<String> hair, List<String> trim, Map<String, Map<String, Integer>> options, Map<String, Outfit> jobs) {

    public static final List<String> SLOTS = List.of("face", "beard", "hair", "legs", "body", "sleeves", "wear", "head");
    private static final Codec<Map<String, Map<String, Integer>>> OPTIONS = Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.intRange(1, 1000)));

    public static final Codec<Wardrobe> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().fieldOf("skin").forGetter(Wardrobe::skin),
            Codec.STRING.listOf().fieldOf("hair").forGetter(Wardrobe::hair),
            Codec.STRING.listOf().fieldOf("trim").forGetter(Wardrobe::trim),
            OPTIONS.fieldOf("options").forGetter(Wardrobe::options),
            Codec.unboundedMap(Codec.STRING, Outfit.CODEC).fieldOf("jobs").forGetter(Wardrobe::jobs)
    ).apply(i, Wardrobe::new));

    public record Outfit(List<String> cloth, Map<String, Map<String, Integer>> options, List<String> extras) {
        public static final Codec<Outfit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().fieldOf("cloth").forGetter(Outfit::cloth),
                StrictCodecs.optional(OPTIONS, "options", Map.of()).forGetter(Outfit::options),
                StrictCodecs.optional(Codec.STRING.listOf(), "extras", List.of()).forGetter(Outfit::extras)
        ).apply(i, Outfit::new));
    }

    public record Look(String skin, String hair, String cloth, String trim, Map<String, String> worn, List<String> extras, float height) {

        public boolean wears(String part) {
            int split = part.indexOf('_');
            String slot = part.substring(0, split);
            String option = part.substring(split + 1);
            if (slot.equals("hair") && ("hood".equals(worn.get("head")) || "veil".equals(worn.get("head")))) {
                return false;
            }
            return slot.equals("extra") ? extras.contains(option) : option.equals(worn.get(slot));
        }

        public List<String> layers() {
            List<String> layers = new ArrayList<>(List.of("base"));
            for (String slot : SLOTS) {
                if (slot.equals("head")) {
                    extras.forEach(extra -> layers.add("extra/" + extra));
                }
                String option = worn.get(slot);
                if (!option.equals("none") && !option.equals("bald")) {
                    layers.add(slot + "/" + option);
                }
            }
            return layers;
        }
    }

    public Look pick(String job, int house, int seed) {
        Outfit outfit = jobs.getOrDefault(job, jobs.get("householder"));
        RandomSource random = RandomSource.create(seed);
        random.nextFloat();
        String skinTone = any(skin, random);
        String hairColour = any(hair, random);
        String cloth = any(outfit.cloth(), random);
        Map<String, String> worn = new LinkedHashMap<>();
        for (String slot : SLOTS) {
            worn.put(slot, weighted(outfit.options().getOrDefault(slot, options.get(slot)), random));
        }
        float height = 0.95f + random.nextFloat() * 0.09f;
        return new Look(skinTone, hairColour, cloth, trim.get(Math.floorMod(house, trim.size())), worn, outfit.extras(), height);
    }

    private static String any(List<String> from, RandomSource random) {
        return from.get((int) (random.nextFloat() * from.size()));
    }

    private static String weighted(Map<String, Integer> from, RandomSource random) {
        float roll = random.nextFloat() * from.values().stream().mapToInt(Integer::intValue).sum();
        String last = null;
        for (var option : from.entrySet()) {
            last = option.getKey();
            roll -= option.getValue();
            if (roll < 0) {
                break;
            }
        }
        return last;
    }
}
