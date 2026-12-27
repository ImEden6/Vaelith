package com.mervyn.vaelith.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.client.KingdomMusic;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.Town;
import com.mervyn.vaelith.gametest.mixin.ChunkGeneratorInvoker;
import com.mervyn.vaelith.registry.VaelithParticles;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.SpreadPlacement;
import com.mervyn.vaelith.worldgen.UniquePlacement;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.TerrainAdjustment;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.IntStream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class KingdomGameTests {

    private static final List<String> CITIES = List.of("dominion", "celestial");
    private static final int FAR = 512;
    private static final int CITY_APART = 64;
    private static final long SEED = 8;
    static final int LAND = 160;
    private static final double STEP = 0.6;

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("kingdom_roads_keep_their_look", FLOOR, 20, KingdomGameTests::kingdomRoadData));
        tests.add(test("one_kingdom_per_type", FLOOR, 20, KingdomGameTests::oneKingdomPerType));
        tests.add(test("locate_only_plans_cities_where_one_can_be", FLOOR, 20, KingdomGameTests::locateSkipsEmptyCells));
        tests.add(test("kingdom_biomes_are_tagged_and_bare", FLOOR, 20, KingdomGameTests::kingdomBiomes));
        tests.add(test("kingdom_music_is_bundled", FLOOR, 20, KingdomGameTests::kingdomMusic));
        tests.add(test("cavern_stamps_its_biome", FLOOR, 20, KingdomGameTests::cavernStampsBiome));
        for (int i = 0; i < CITIES.size(); i++) {
            String city = CITIES.get(i);
            ChunkPos chunk = new ChunkPos(FAR + i * CITY_APART, FAR);
            tests.add(test("whole_" + city + "_from_a_real_start", FLOOR, 200, helper -> wholeCity(helper, city, chunk)));
        }
        return tests;
    }

    private static void kingdomRoadData(GameTestHelper helper) {
        var structures = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (String name : List.of("dominion_kingdom", "celestial_kingdom")) {
            var key = ResourceKey.create(Registries.STRUCTURE, new ResourceLocation(Constants.MOD_ID, name));
            RoadSet style = ((KingdomStructure) structures.getOrThrow(key)).roads();
            ResourceLocation floor = style.plaza().floor();
            helper.assertFalse(floor.getPath().startsWith("placeholder_"), name + " plaza floor rolls variants");
            helper.assertTrue(style.avenue().profile().contains(floor), name + " avenue and plaza don't share one floor");
        }
        helper.succeed();
    }

    static StructureStart start(ServerLevel level, String city, ChunkPos chunk) {
        FlatLevelGeneratorSettings layers = new FlatLevelGeneratorSettings(Optional.empty(), level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS), List.of());
        layers.getLayersInfo().add(new FlatLayerInfo(LAND, Blocks.STONE));
        layers.updateLayers();
        FlatLevelSource land = new FlatLevelSource(layers);
        return GameTestKit.kingdom(level, city).generate(level.registryAccess(), land, land.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(), SEED, chunk, 0, level, biome -> true);
    }

    private static void wholeCity(GameTestHelper helper, String city, ChunkPos chunk) {
        ServerLevel level = helper.getLevel();
        StructureStart start = start(level, city, chunk);
        helper.assertTrue(start.isValid(), "no city was planned");
        BoundingBox box = start.getBoundingBox();
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(box.minX() >> 4, box.minZ() >> 4), new ChunkPos(box.maxX() >> 4, box.maxZ() >> 4)).collect(Collectors.toList());
        chunks.forEach(at -> level.setChunkForced(at.x, at.z, true));

        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = start.createTag(context, chunk);
        StructureStart loaded = StructureStart.loadStaticStart(context, saved, SEED);
        helper.assertTrue(loaded != null && loaded.createTag(context, chunk).equals(saved), "a piece changed in a save");

        Map<Long, List<PalettedContainer<BlockState>>> first = built(level, start, chunks);
        Collections.shuffle(chunks, new Random(SEED));
        Map<Long, List<PalettedContainer<BlockState>>> second = built(level, loaded, chunks);
        List<String> changed = new ArrayList<>();
        first.forEach((at, sections) -> IntStream.range(0, sections.size()).forEach(i -> BlockPos.betweenClosedStream(0, 0, 0, 15, 15, 15).forEach(pos -> {
            BlockState before = sections.get(i).get(pos.getX(), pos.getY(), pos.getZ());
            BlockState after = second.get(at).get(i).get(pos.getX(), pos.getY(), pos.getZ());
            if (before != after && !isSeamCorner(pos, before, after)) {
                BlockPos where = new ChunkPos(at).getBlockAt(pos.getX(), level.getMinBuildHeight() + i * 16 + pos.getY(), pos.getZ());
                changed.add(where.toShortString() + " " + before + " / " + after);
            }
        })));
        helper.assertTrue(changed.isEmpty(), changed.size() + " blocks depend on the order of the chunks or changed in a save: " + changed.stream().limit(6).toList());

        Set<String> left = new HashSet<>();
        second.values().forEach(sections -> sections.forEach(section -> section.getAll(state -> {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (id.getNamespace().equals(Constants.MOD_ID) && id.getPath().startsWith("placeholder_")) {
                left.add(id.getPath());
            }
        })));
        helper.assertTrue(left.isEmpty(), "placeholders left: " + left);

        level.getChunk(chunk.x, chunk.z).setStartForStructure(start.getStructure(), loaded);
        KingdomRevivalData.get(level).all().removeIf(old -> old.kingdomId().equals(KingdomRevivalData.kingdomId(city, chunk)));
        KingdomRecord record = KingdomRevival.registerFromStructureStart(level, loaded);
        helper.assertTrue(record != null, "the city isn't a kingdom");
        KingdomCavernPiece cavern = (KingdomCavernPiece) loaded.getPieces().get(0);
        Set<String> quarters = loaded.getPieces().stream().filter(KingdomGroundPiece.class::isInstance).map(piece -> ((KingdomGroundPiece) piece).quarter()).collect(Collectors.toSet());
        helper.assertTrue(record.allQuarters().stream().map(QuarterState::quarterId).collect(Collectors.toSet()).equals(quarters), "quarters with an altar are " + record.quarters().keySet() + " of " + quarters);

        FolkTheme theme = FolkTheme.Loader.INSTANCE.get(city);
        Town town = Town.of(loaded.getPieces(), theme, Map.of());
        helper.assertTrue(town != null, "there's no town in the city");
        helper.assertTrue(town.places().stream().filter(place -> place.homes().size() >= 2).count() >= theme.households(), "only " + town.places().size() + " places for " + theme.households() + " households");
        helper.assertTrue(town.stalls().stream().map(Town.Stall::job).collect(Collectors.toSet()).containsAll(theme.market().map(market -> market.stalls().keySet()).orElse(Set.of())), "stalls are missing");

        Map<BlockPos, Double> reached = walk(level, cavern.portalPos(), box);
        List<String> cutOff = new ArrayList<>();
        town.places().stream().map(Town.Place::door).filter(door -> !isNear(reached, door)).forEach(door -> cutOff.add("door " + door.toShortString()));
        record.allQuarters().stream().filter(quarter -> !isNear(reached, quarter.anchorPos())).forEach(quarter -> cutOff.add("altar of " + quarter.quarterId() + " " + quarter.anchorPos().toShortString()));
        helper.assertTrue(cutOff.isEmpty(), "walked " + reached.size() + " blocks from the portal at " + cavern.portalPos().toShortString() + " and never got to " + cutOff);

        QuarterState palace = record.palace();
        List<BlockPos> lights = palace.deadLights().stream().filter(light -> level.getBlockState(light).hasProperty(LampBlock.LIT)).toList();
        helper.assertTrue(lights.size() > 10 && lights.stream().noneMatch(light -> level.getBlockState(light).getValue(LampBlock.LIT)), "the lights that should be out are burning");
        palace.chunks().forEach(at -> KingdomRevival.applyQuarterPass(level, level.getChunk(at.x, at.z), palace, false));
        List<String> dark = lights.stream().filter(light -> !level.getBlockState(light).getValue(LampBlock.LIT)).map(light -> light.toShortString() + " " + level.getBlockState(light)).toList();
        helper.assertTrue(dark.isEmpty(), dark.size() + " lights stay out after the revival: " + dark.stream().limit(6).toList());
        helper.assertTrue(palace.dryBasins().stream().allMatch(pos -> level.getBlockState(pos).is(Blocks.WATER)), "the fountain is dry");

        chunks.forEach(at -> level.setChunkForced(at.x, at.z, false));
        helper.succeed();
    }

    static Map<Long, List<PalettedContainer<BlockState>>> built(ServerLevel level, StructureStart start, List<ChunkPos> chunks) {
        return built(level, start, chunks, Blocks.STONE.defaultBlockState());
    }

    static Map<Long, List<PalettedContainer<BlockState>>> built(ServerLevel level, StructureStart start, List<ChunkPos> chunks, BlockState land) {
        for (ChunkPos at : chunks) {
            LevelChunk chunk = level.getChunk(at.x, at.z);
            chunk.clearAllBlockEntities();
            Arrays.setAll(chunk.getSections(), i -> new LevelChunkSection(
                    new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, i < LAND / SectionPos.SECTION_SIZE ? land : Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES), chunk.getSection(i).getBiomes()));
            Heightmap.primeHeightmaps(chunk, EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE));
            IntStream.range(0, chunk.getSectionsCount()).forEach(i -> level.getLightEngine().updateSectionStatus(SectionPos.of(at, chunk.getSectionYFromSectionIndex(i)), chunk.getSection(i).hasOnlyAir()));
        }
        chunks.forEach(at -> decorate(level, start, at));
        chunks.stream().sorted(Comparator.comparingLong(ChunkPos::toLong)).map(at -> level.getChunk(at.x, at.z)).forEach(chunk -> IntStream.range(0, chunk.getSectionsCount()).filter(i -> chunk.getSection(i).maybeHas(KingdomGameTests::joins)).forEach(i -> {
            int bottom = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            BlockPos.betweenClosedStream(chunk.getPos().getMinBlockX(), bottom, chunk.getPos().getMinBlockZ(), chunk.getPos().getMaxBlockX(), bottom + SectionPos.SECTION_MAX_INDEX, chunk.getPos().getMaxBlockZ())
                    .filter(pos -> joins(level.getBlockState(pos))).forEach(pos -> level.setBlock(pos, Block.updateFromNeighbourShapes(level.getBlockState(pos), level, pos), Block.UPDATE_CLIENTS));
        }));
        return chunks.stream().collect(Collectors.toMap(ChunkPos::toLong, at -> Arrays.stream(level.getChunk(at.x, at.z).getSections()).map(section -> section.getStates().copy()).toList()));
    }

    private static boolean isSeamCorner(BlockPos inChunk, BlockState before, BlockState after) {
        boolean seam = Math.floorMod(inChunk.getX() + 1, 16) <= 1 || Math.floorMod(inChunk.getZ() + 1, 16) <= 1;
        return seam && before.getBlock() instanceof StairBlock && after.is(before.getBlock())
                && after.setValue(StairBlock.SHAPE, before.getValue(StairBlock.SHAPE)) == before;
    }

    private static boolean joins(BlockState state) {
        return state.getBlock() instanceof WallBlock || state.getBlock() instanceof CrossCollisionBlock;
    }

    static void decorate(ServerLevel level, StructureStart start, ChunkPos at) {
        BoundingBox box = new BoundingBox(at.getMinBlockX(), level.getMinBuildHeight(), at.getMinBlockZ(), at.getMaxBlockX(), level.getMaxBuildHeight() - 1, at.getMaxBlockZ());
        start.placeInChunk(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(at.toLong()), box, at);
    }

    static Map<BlockPos, Double> walk(ServerLevel level, BlockPos from, BoundingBox box) {
        Map<BlockPos, Double> reached = new HashMap<>();
        Deque<BlockPos> open = new ArrayDeque<>();
        Map<BlockPos, Double> known = new HashMap<>();
        for (BlockPos near : BlockPos.betweenClosed(from.offset(-1, -1, -1), from.offset(1, 1, 1))) {
            double height = footing(level, near);
            if (!Double.isNaN(height)) {
                reached.put(near.immutable(), height);
                open.add(near.immutable());
            }
        }
        while (!open.isEmpty()) {
            BlockPos here = open.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int up = -1; up <= 1; up++) {
                    BlockPos next = here.relative(side).above(up);
                    double height = known.computeIfAbsent(next, pos -> footing(level, pos));
                    if (box.isInside(next) && Math.abs(height - reached.get(here)) <= STEP && reached.putIfAbsent(next, height) == null) {
                        open.add(next);
                    }
                }
            }
        }
        return reached;
    }

    private static double footing(ServerLevel level, BlockPos pos) {
        double top = top(level, pos);
        if (top >= 1 || top(level, pos.above()) > 0 || top > 0.2 && top(level, pos.above(2)) > 0) {
            return Double.NaN;
        }
        double below = level.getBlockState(pos.below()).getCollisionShape(level, pos.below()).max(Direction.Axis.Y);
        return top > 0 ? pos.getY() + top : below == 1 ? pos.getY() : Double.NaN;
    }

    private static double top(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DoorBlock door && door.type().canOpenByHand()) {
            return 0;
        }
        return state.getBlock() instanceof StairBlock && state.getValue(StairBlock.HALF) == Half.BOTTOM ? 0.5 : Math.max(0, state.getCollisionShape(level, pos).max(Direction.Axis.Y));
    }

    static boolean isNear(Map<BlockPos, Double> reached, BlockPos pos) {
        return BlockPos.betweenClosedStream(pos.offset(-1, -1, -1), pos.offset(1, 1, 1)).anyMatch(reached::containsKey);
    }

    private static void paintReloaded(GameTestHelper helper, StructurePiece piece, BoundingBox area, BlockPos min) {
        ServerLevel level = helper.getLevel();
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = piece.createTag(context);
        StructurePiece loaded = piece.getType().load(context, saved);
        helper.assertTrue(loaded.createTag(context).equals(saved), piece.getType() + " didn't survive a save");
        loaded.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), area, new ChunkPos(min), min);
    }

    private static void locateSkipsEmptyCells(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<UniquePlacement> placements = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET).stream()
                .map(StructureSet::placement).filter(UniquePlacement.class::isInstance).map(UniquePlacement.class::cast).toList();
        helper.assertTrue(placements.size() == CITIES.size(), placements.size() + " cities are placed once per world");
        for (UniquePlacement placement : placements) {
            List<ChunkPos> planned = new ArrayList<>();
            Structure counts = new Structure(new Structure.StructureSettings(HolderSet.direct(), Map.of(), GenerationStep.Decoration.UNDERGROUND_STRUCTURES, TerrainAdjustment.NONE)) {
                @Override
                protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
                    planned.add(context.chunkPos());
                    return Optional.empty();
                }

                @Override
                public StructureType<?> type() {
                    return VaelithStructures.KINGDOM.get();
                }
            };
            List<ChunkPos> candidates = placement.chunks(level.getSeed());
            int furthest = candidates.stream().mapToInt(chunk -> chunk.getChessboardDistance(ChunkPos.ZERO)).max().orElseThrow() + placement.spacing();
            for (int x = -furthest; x <= furthest; x += placement.spacing()) {
                for (int z = -furthest; z <= furthest; z += placement.spacing()) {
                    ChunkGeneratorInvoker.vaelith$lookAt(Set.of(Holder.direct(counts)), level, level.structureManager(), false, placement, placement.getPotentialStructureChunk(level.getSeed(), x, z));
                }
            }
            helper.assertFalse(planned.isEmpty(), "never looked at a place a city can be");
            helper.assertTrue(candidates.containsAll(planned), "planned " + planned.size() + " cities for " + candidates.size() + " places one can be");
        }
        helper.succeed();
    }

    private static void kingdomBiomes(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        List<TagKey<Biome>> underground = Stream.of("c:underground", "forge:is_underground").map(id -> TagKey.create(Registries.BIOME, new ResourceLocation(id))).toList();
        TagKey<Biome> noSky = TagKey.create(Registries.BIOME, new ResourceLocation(Constants.MOD_ID, "no_sky"));
        TagKey<Biome> shrine = TagKey.create(Registries.BIOME, new ResourceLocation(Constants.MOD_ID, "has_structure/shrine"));
        for (var entry : Map.of(
                "dominion_kingdom", VaelithParticles.EMBER,
                "celestial_kingdom", VaelithParticles.MOTE,
                "dominion_kingdom_restored", VaelithParticles.EMBER,
                "celestial_kingdom_restored", VaelithParticles.MOTE).entrySet()) {
            String name = entry.getKey();
            var biome = biomes.getHolderOrThrow(ResourceKey.create(Registries.BIOME, new ResourceLocation(Constants.MOD_ID, name)));
            helper.assertTrue(biome.is(BiomeTags.IS_OVERWORLD), name + " isn't in is_overworld");
            underground.forEach(tag -> helper.assertTrue(biome.is(tag), name + " isn't in " + tag.location()));
            helper.assertTrue(biome.is(noSky), name + " shows the sky inside the cavern");
            helper.assertFalse(biome.is(shrine), name + " lets shrines start inside it");
            helper.assertTrue(written(helper, name).getAsJsonArray("features").isEmpty(), name + " lists features");
            helper.assertTrue(biome.value().getGenerationSettings().features().stream().flatMap(HolderSet::stream).flatMap(feature -> feature.unwrapKey().stream())
                    .noneMatch(feature -> Set.of("minecraft", Constants.MOD_ID).contains(feature.location().getNamespace())), name + " has features");
            SimpleParticleType particle = entry.getValue().get();
            helper.assertTrue(BuiltInRegistries.PARTICLE_TYPE.getKey(particle) != null, name + " particle isn't registered");
            helper.assertTrue(biome.value().getAmbientParticle().filter(p -> p.getOptions() == particle).isPresent(), name + " doesn't drift its particle");
            if (name.endsWith("_restored")) {
                helper.assertTrue(biome.value().getMobSettings().getMobs(MobCategory.MONSTER).isEmpty(), name + " still spawns monsters");
            }
        }
        helper.succeed();
    }

    private static JsonObject written(GameTestHelper helper, String biome) {
        try (Reader in = helper.getLevel().getServer().getResourceManager().openAsReader(new ResourceLocation(Constants.MOD_ID, "worldgen/biome/" + biome + ".json"))) {
            return JsonParser.parseReader(in).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void kingdomMusic(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        KingdomMusic.TRACKS.forEach((biome, songs) -> {
            helper.assertTrue(biomes.containsKey(new ResourceLocation(Constants.MOD_ID, biome.replace("_restored", ""))), "no kingdom for " + biome);
            for (String song : songs) {
                helper.assertTrue(KingdomMusic.class.getResource("/assets/vaelith/music/" + song + ".mp3") != null, "no track " + song);
            }
        });
        helper.succeed();
    }

    private static void cavernStampsBiome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos min = helper.absolutePos(new BlockPos(3, 1, 3));
        ResourceLocation biome = new ResourceLocation(Constants.MOD_ID, "dominion_kingdom");
        BlockPos corner = new BlockPos(min.getX() & ~15, min.getY(), min.getZ() & ~15);
        KingdomCavernPiece piece = GameTestKit.cavern(level, "dominion", corner, 4, 4);
        paintReloaded(helper, piece, new BoundingBox(min), min);
        helper.assertTrue(biomeAt(level, corner.above(2)).is(biome), "inside the footprint is " + biomeAt(level, corner.above(2)));
        helper.assertTrue(biomeAt(level, corner.offset(8, 2, 0)).is(biome), "the edge of the dome is " + biomeAt(level, corner.offset(8, 2, 0)));
        helper.assertFalse(biomeAt(level, corner.offset(15, 2, 15)).is(biome), "stamped outside the footprint");
        BlockPos above = corner.above(piece.cavern().top() + 2 * QuartPos.SIZE);
        helper.assertFalse(biomeAt(level, above).is(biome), "stamped above the cavern");
        helper.succeed();
    }

    private static Holder<Biome> biomeAt(ServerLevel level, BlockPos pos) {
        return level.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()));
    }

    private static void oneKingdomPerType(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        HolderSet.Named<StructureSet> kingdoms = sets.getTag(TagKey.create(Registries.STRUCTURE_SET, new ResourceLocation(Constants.MOD_ID, "kingdoms"))).orElseThrow();
        helper.assertTrue(kingdoms.size() == 2, "kingdoms tag has " + kingdoms.size() + " sets");
        List<ChunkPos> found = new ArrayList<>();
        for (var set : kingdoms) {
            String name = set.unwrapKey().orElseThrow().location().toString();
            helper.assertTrue(set.value().placement() instanceof UniquePlacement, name + " isn't placed once per world");
            helper.assertTrue(set.value().structures().size() == 1, name + " holds more than one kingdom");
            UniquePlacement placement = (UniquePlacement) set.value().placement();
            List<ChunkPos> candidates = placement.chunks(state.getLevelSeed());
            helper.assertTrue(candidates.equals(placement.chunks(state.getLevelSeed())), name + " candidates change between calls");
            helper.assertTrue(new HashSet<>(candidates).size() == candidates.size(), name + " repeats a candidate: " + candidates);
            int hits = 0;
            for (int x = -200; x <= 200; x++) {
                for (int z = -200; z <= 200; z++) {
                    if (placement.isStructureChunk(state, x, z)) {
                        helper.assertTrue(candidates.contains(new ChunkPos(x, z)), name + " starts at " + x + "," + z + ", not a candidate");
                        hits++;
                    }
                }
            }
            helper.assertTrue(hits == candidates.size(), name + " has " + hits + " start chunks for " + candidates.size() + " candidates");
            for (ChunkPos c : candidates) {
                helper.assertTrue(placement.getPotentialStructureChunk(state.getLevelSeed(), c.x, c.z).equals(c), "locate can't find candidate " + c);
            }
            found.addAll(candidates);
        }
        for (int i = 0; i < found.size(); i++) {
            for (int j = i + 1; j < found.size(); j++) {
                helper.assertTrue(found.get(i).getChessboardDistance(found.get(j)) > 14, "kingdom candidates overlap: " + found.get(i) + " and " + found.get(j));
            }
        }
        for (String name : List.of("shrine", "catacomb")) {
            StructureSet set = sets.getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, new ResourceLocation(Constants.MOD_ID, name)));
            helper.assertTrue(set.placement() instanceof SpreadPlacement, name + " doesn't avoid kingdoms");
            for (ChunkPos k : found) {
                for (int x = k.x - 9; x <= k.x + 9; x++) {
                    for (int z = k.z - 9; z <= k.z + 9; z++) {
                        helper.assertFalse(set.placement().isStructureChunk(state, x, z), name + " starts at " + x + "," + z + " inside kingdom " + k);
                    }
                }
            }
        }
        helper.succeed();
    }
}
