package com.mervyn.vaelith.folk;

import com.google.common.collect.Iterables;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.StrictCodecs;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public record FolkTheme(ResourceLocation biome, ResourceLocation altar, ResourceLocation waveParticle, int households, int awayDays, List<String> houseNames, List<String> givenNames, List<Job> jobs, List<Guest> guests, ResourceLocation bedroll, int belongingsPerHome, Optional<Market> market, Map<ResourceLocation, Site> sites, Optional<Upkeep> works) {

    public static final Codec<FolkTheme> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("biome").forGetter(FolkTheme::biome),
            ResourceLocation.CODEC.fieldOf("altar").forGetter(FolkTheme::altar),
            ResourceLocation.CODEC.fieldOf("wave_particle").forGetter(FolkTheme::waveParticle),
            Codec.intRange(0, 64).fieldOf("households").forGetter(FolkTheme::households),
            Codec.intRange(1, 1000).fieldOf("away_days").forGetter(FolkTheme::awayDays),
            ExtraCodecs.nonEmptyList(Codec.STRING.listOf()).fieldOf("house_names").forGetter(FolkTheme::houseNames),
            ExtraCodecs.nonEmptyList(Codec.STRING.listOf()).fieldOf("given_names").forGetter(FolkTheme::givenNames),
            ExtraCodecs.nonEmptyList(Job.CODEC.listOf()).fieldOf("jobs").forGetter(FolkTheme::jobs),
            StrictCodecs.optional(Guest.CODEC.listOf(), "guests", List.of()).forGetter(FolkTheme::guests),
            ResourceLocation.CODEC.fieldOf("bedroll").forGetter(FolkTheme::bedroll),
            StrictCodecs.optional(Codec.intRange(0, 6), "belongings_per_home", 3).forGetter(FolkTheme::belongingsPerHome),
            StrictCodecs.optional(Market.CODEC, "market").forGetter(FolkTheme::market),
            Codec.unboundedMap(ResourceLocation.CODEC, Site.CODEC).fieldOf("sites").forGetter(FolkTheme::sites),
            StrictCodecs.optional(Upkeep.CODEC, "works").forGetter(FolkTheme::works)
    ).apply(i, FolkTheme::new));

    public enum Where implements StringRepresentable {
        HOME, WORK, PLAZA;

        public static final Codec<Where> CODEC = StringRepresentable.fromEnum(Where::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Slot(int at, Where where) {
        public static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 23999).fieldOf("at").forGetter(Slot::at),
                Where.CODEC.fieldOf("where").forGetter(Slot::where)
        ).apply(i, Slot::new));
    }

    public record Job(String id, int count, boolean perQuarter, boolean liveIn, List<Slot> schedule) {
        public static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Job::id),
                StrictCodecs.optional(Codec.INT, "count", 0).forGetter(Job::count),
                StrictCodecs.optional(Codec.BOOL, "per_quarter", false).forGetter(Job::perQuarter),
                StrictCodecs.optional(Codec.BOOL, "live_in", false).forGetter(Job::liveIn),
                ExtraCodecs.nonEmptyList(Slot.CODEC.listOf()).fieldOf("schedule").forGetter(Job::schedule)
        ).apply(i, Job::new));
    }

    public Job job(String id) {
        return jobs.stream().filter(job -> job.id().equals(id)).findFirst().orElse(Iterables.getLast(jobs));
    }

    public int shiftStarts() {
        return Iterables.getLast(jobs).schedule().stream().filter(slot -> slot.where() == Where.WORK).mapToInt(Slot::at).findFirst().orElse(0);
    }

    public record Guest(String name, String house, String job) {
        public static final Codec<Guest> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Guest::name),
                Codec.STRING.fieldOf("house").forGetter(Guest::house),
                Codec.STRING.fieldOf("job").forGetter(Guest::job)
        ).apply(i, Guest::new));
    }

    public record Spot(BlockPos pos, Direction facing, boolean outside) {
        public static final Codec<Spot> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Spot::pos),
                Direction.CODEC.fieldOf("facing").forGetter(Spot::facing),
                StrictCodecs.optional(Codec.BOOL, "outside", false).forGetter(Spot::outside)
        ).apply(i, Spot::new));
    }

    public record Market(BlockPos door, Spot stand, Map<String, ResourceLocation> stalls) {
        public static final Codec<Market> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("door").forGetter(Market::door),
                Spot.CODEC.fieldOf("stand").forGetter(Market::stand),
                Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC).fieldOf("stalls").forGetter(Market::stalls)
        ).apply(i, Market::new));
    }

    public record Bench(ResourceLocation template, BlockPos from, BlockPos to, Spot stand) {
        public static final Codec<Bench> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("template").forGetter(Bench::template),
                BlockPos.CODEC.fieldOf("from").forGetter(Bench::from),
                BlockPos.CODEC.fieldOf("to").forGetter(Bench::to),
                Spot.CODEC.fieldOf("stand").forGetter(Bench::stand)
        ).apply(i, Bench::new));
    }

    public record Site(BlockPos door, List<Spot> homes, Map<String, List<Spot>> work, List<Spot> visit, Map<String, Bench> benches, List<List<Fixture>> furniture, List<Belonging> belongings) {
        public static final Codec<Site> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("door").forGetter(Site::door),
                StrictCodecs.optional(Spot.CODEC.listOf(), "homes", List.of()).forGetter(Site::homes),
                StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, Spot.CODEC.listOf()), "work", Map.of()).forGetter(Site::work),
                StrictCodecs.optional(Spot.CODEC.listOf(), "visit", List.of()).forGetter(Site::visit),
                StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, Bench.CODEC), "benches", Map.of()).forGetter(Site::benches),
                StrictCodecs.optional(Fixture.CODEC.listOf().listOf(), "furniture", List.of()).forGetter(Site::furniture),
                StrictCodecs.optional(Belonging.CODEC.listOf(), "belongings", List.of()).forGetter(Site::belongings)
        ).apply(i, Site::new));

        public List<Spot> allSpots() {
            List<Spot> all = new ArrayList<>(homes);
            work.values().forEach(all::addAll);
            all.addAll(visit);
            benches.values().forEach(bench -> all.add(bench.stand()));
            return all;
        }
    }

    public record Fixture(BlockPos pos, CompoundTag block) {
        public static final Codec<Fixture> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Fixture::pos),
                CompoundTag.CODEC.fieldOf("block").forGetter(Fixture::block)
        ).apply(i, Fixture::new));
        public static final Codec<Map<ResourceLocation, List<List<Fixture>>>> ADDS = Codec.unboundedMap(ResourceLocation.CODEC, CODEC.listOf().listOf());
    }

    public record Belonging(BlockPos pos, TagKey<Block> from, Optional<ResourceLocation> replaces, Optional<Direction> facing, Map<String, String> state) {
        public static final Codec<Belonging> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Belonging::pos),
                TagKey.codec(Registries.BLOCK).fieldOf("from").forGetter(Belonging::from),
                StrictCodecs.optional(ResourceLocation.CODEC, "replaces").forGetter(Belonging::replaces),
                StrictCodecs.optional(Direction.CODEC, "facing").forGetter(Belonging::facing),
                StrictCodecs.optional(Codec.unboundedMap(Codec.STRING, Codec.STRING), "state", Map.of()).forGetter(Belonging::state)
        ).apply(i, Belonging::new));
    }

    public record Lodge(ResourceLocation template, Vec3i size, BlockPos door, List<Spot> spots, List<List<Fixture>> stacks, List<Belonging> belongings) {
        public static final Codec<Lodge> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.fieldOf("template").forGetter(Lodge::template),
                Vec3i.CODEC.fieldOf("size").forGetter(Lodge::size),
                BlockPos.CODEC.fieldOf("door").forGetter(Lodge::door),
                ExtraCodecs.nonEmptyList(Spot.CODEC.listOf()).fieldOf("spots").forGetter(Lodge::spots),
                StrictCodecs.optional(Fixture.CODEC.listOf().listOf(), "stacks", List.of()).forGetter(Lodge::stacks),
                StrictCodecs.optional(Belonging.CODEC.listOf(), "belongings", List.of()).forGetter(Lodge::belongings)
        ).apply(i, Lodge::new));
    }

    public record Upkeep(List<List<String>> postedBy, Map<ResourceLocation, ResourceLocation> clean, Map<ResourceLocation, ResourceLocation> worn, Map<ResourceLocation, Integer> loads, Map<ResourceLocation, List<List<Fixture>>> adds, Map<ResourceLocation, List<Spot>> builders, Map<ResourceLocation, Map<Side, List<Fixture>>> flanks, Optional<Lodge> hut) {
        private static final Codec<ResourceLocation> BLOCK_ID = StrictCodecs.BLOCK.xmap(BuiltInRegistries.BLOCK::getKey, BuiltInRegistries.BLOCK::get);
        private static final Codec<Map<ResourceLocation, ResourceLocation>> SWAPS = Codec.unboundedMap(BLOCK_ID, BLOCK_ID);
        public static final Codec<Upkeep> CODEC = RecordCodecBuilder.create(i -> i.group(
                ExtraCodecs.nonEmptyList(ExtraCodecs.nonEmptyList(Codec.STRING.listOf()).listOf()).fieldOf("posted_by").forGetter(Upkeep::postedBy),
                SWAPS.fieldOf("clean").forGetter(Upkeep::clean),
                StrictCodecs.optional(SWAPS, "worn", Map.of()).forGetter(Upkeep::worn),
                StrictCodecs.optional(Codec.unboundedMap(ResourceLocation.CODEC, ExtraCodecs.NON_NEGATIVE_INT), "loads", Map.of()).forGetter(Upkeep::loads),
                StrictCodecs.optional(Fixture.ADDS, "adds", Map.of()).forGetter(Upkeep::adds),
                StrictCodecs.optional(Codec.unboundedMap(ResourceLocation.CODEC, Spot.CODEC.listOf()), "builders", Map.of()).forGetter(Upkeep::builders),
                StrictCodecs.optional(Codec.unboundedMap(ResourceLocation.CODEC, Codec.unboundedMap(Side.CODEC, Fixture.CODEC.listOf())), "flanks", Map.of()).forGetter(Upkeep::flanks),
                StrictCodecs.optional(Lodge.CODEC, "hut").forGetter(Upkeep::hut)
        ).apply(i, Upkeep::new));

        public List<String> posters(List<Resident> folk) {
            return postedBy.stream().filter(group -> folk.stream().anyMatch(r -> group.contains(r.job()))).findFirst().orElse(List.of());
        }
    }

    public static class Loader extends SimpleJsonResourceReloadListener {

        public static final Loader INSTANCE = new Loader();
        private Map<String, FolkTheme> themes = Map.of();

        private Loader() {
            super(new Gson(), "vaelith/kingdom_folk");
        }

        @Override
        protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
            Map<String, FolkTheme> loaded = new HashMap<>();
            files.forEach((id, json) -> CODEC.parse(JsonOps.INSTANCE, json)
                    .resultOrPartial(error -> Constants.LOG.warn("bad kingdom folk file {}: {}", id, error))
                    .ifPresent(theme -> loaded.put(id.getPath(), theme)));
            themes = loaded;
        }

        @Nullable
        public FolkTheme get(String theme) {
            return themes.get(theme);
        }

        @Nullable
        public String themeOf(@Nullable ResourceLocation biome) {
            return themes.entrySet().stream().filter(entry -> entry.getValue().biome().equals(biome)).map(Map.Entry::getKey).findFirst().orElse(null);
        }

        public List<Fixture> flank(ResourceLocation home, Side side) {
            return themes.values().stream().flatMap(theme -> theme.works().stream()).map(works -> works.flanks().getOrDefault(home, Map.of()).get(side))
                    .filter(Objects::nonNull).findFirst().orElse(List.of());
        }
    }
}
