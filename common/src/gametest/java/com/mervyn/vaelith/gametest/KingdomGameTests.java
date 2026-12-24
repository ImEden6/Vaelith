package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.client.KingdomMusic;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithParticles;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.worldgen.kingdom.KingdomJunctionPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.UniquePlacement;
import com.mervyn.vaelith.worldgen.SpreadPlacement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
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
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.TagKey;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class KingdomGameTests {

    private static final String NO_PALETTE = Constants.MOD_ID + ":gametest/no_palette";

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("road_style_comes_from_data", FLOOR, 20, KingdomGameTests::roadStyleFromData));
        tests.add(test("inner_lamps_wait_for_the_palace", FLOOR, 20, KingdomGameTests::innerLampsWait));
        tests.add(test("road_profile_from_data", FLOOR, 20, KingdomGameTests::roadProfileFromData));
        tests.add(test("kingdom_roads_keep_their_look", FLOOR, 20, KingdomGameTests::kingdomRoadData));
        tests.add(test("junction_rule_paint", FLOOR, 20, KingdomGameTests::junctionRulePaint));
        tests.add(test("junction_template_used", FLOOR, 20, KingdomGameTests::junctionTemplate));
        tests.add(test("one_kingdom_per_type", FLOOR, 20, KingdomGameTests::oneKingdomPerType));
        tests.add(test("kingdom_biomes_are_tagged_and_bare", FLOOR, 20, KingdomGameTests::kingdomBiomes));
        tests.add(test("kingdom_music_is_bundled", FLOOR, 20, KingdomGameTests::kingdomMusic));
        tests.add(test("cavern_stamps_its_biome", FLOOR, 20, KingdomGameTests::cavernStampsBiome));
        return tests;
    }

    private static void roadStyleFromData(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RoadSet style = roads("{\"plaza\": {\"grid\": {\"spacing\": 0}, \"statues\": false}, \"lamp_post_height\": 3}");
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos lamp = helper.absolutePos(new BlockPos(3, 2, 3));
        BoundingBox box = new BoundingBox(min.getX(), min.getY(), min.getZ(), min.getX() + 6, min.getY() + 2 + style.lampPostHeight(), min.getZ() + 6);
        KingdomRoadPiece piece = new KingdomRoadPiece(KingdomLayout.RoadKind.PLAZA, true, box, min.getY() + 1,
                new int[]{lamp.getX(), lamp.getZ()}, new int[0], NO_PALETTE, style, new int[0]);
        CompoundTag saved = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
        KingdomRoadPiece loaded = new KingdomRoadPiece(saved);
        helper.assertTrue(loaded.createTag(StructurePieceSerializationContext.fromLevel(level)).equals(saved), "roads didn't survive a save");
        loaded.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_PARAPET.get(), new BlockPos(3, 5, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_LANTERN.get(), new BlockPos(3, 6, 3));
        helper.assertBlockProperty(new BlockPos(3, 6, 3), LampBlock.LIT, true);
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(0, 1, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(1, 1, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(3, 1, 1));
        helper.forEveryBlockInStructure(pos -> helper.assertBlockNotPresent(VaelithBlocks.PLACEHOLDER_STATUE.get(), pos));
        helper.succeed();
    }

    private static void innerLampsWait(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos foot = helper.absolutePos(new BlockPos(3, 2, 3));
        BlockPos lantern = new BlockPos(3, 5, 3);
        BoundingBox box = new BoundingBox(min.getX(), min.getY(), min.getZ(), min.getX() + 6, min.getY() + 4, min.getZ() + 6);
        CompoundTag saved = new KingdomRoadPiece(KingdomLayout.RoadKind.PLAZA, true, box, min.getY() + 1, new int[0],
                new int[]{foot.getX(), foot.getZ()}, NO_PALETTE, roads("{\"plaza\": {\"statues\": false}}"), new int[0]).createTag(StructurePieceSerializationContext.fromLevel(level));
        KingdomRoadPiece piece = new KingdomRoadPiece(saved);
        helper.assertTrue(piece.obstacles().equals(List.of(foot)), "people walk into " + foot + ", in the way are " + piece.obstacles());
        helper.assertTrue(piece.innerLanterns().equals(List.of(helper.absolutePos(lantern))), "inner lanterns are " + piece.innerLanterns());
        saved.remove("InnerLamps");
        helper.assertTrue(new KingdomRoadPiece(saved).obstacles().isEmpty(), "an old plaza got inner lamps");
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_PARAPET.get(), new BlockPos(3, 4, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_LANTERN.get(), lantern);
        helper.assertBlockProperty(lantern, LampBlock.LIT, false);

        BlockPos far = foot.offset(64, 0, 0);
        QuarterState palace = new QuarterState("landmark", "palace", far, List.of(new BoundingBox(far)), piece.innerLanterns());
        helper.assertTrue(palace.intersectsChunk(new ChunkPos(foot)), "the palace leaves out the chunk of its lamp");
        helper.assertFalse(palace.intersectsChunk(new ChunkPos(foot.offset(-64, 0, 0))), "the palace counts a chunk with nothing of it");
        KingdomRevival.applyQuarterPass(level, level.getChunkAt(foot), palace, false);
        helper.assertBlockProperty(lantern, LampBlock.LIT, true);
        helper.setBlock(lantern, Blocks.AIR);
        KingdomRevival.applyQuarterPass(level, level.getChunkAt(foot), palace, false);
        helper.assertBlockPresent(Blocks.AIR, lantern);
        helper.succeed();
    }

    private static void kingdomRoadData(GameTestHelper helper) {
        var structures = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        ResourceLocation trim = BuiltInRegistries.BLOCK.getKey(VaelithBlocks.PLACEHOLDER_TRIM.get());
        for (String name : List.of("dominion_kingdom", "celestial_kingdom")) {
            var key = ResourceKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, name));
            RoadSet style = ((KingdomStructure) structures.getOrThrow(key)).roads();
            ResourceLocation floor = style.plaza().floor();
            helper.assertFalse(floor.getPath().startsWith("placeholder_"), name + " plaza floor rolls variants");
            helper.assertTrue(style.avenue().profile().get(1).equals(floor) && style.avenue().profile().get(3).equals(floor)
                    && style.street().profile().get(1).equals(floor), name + " roads and plaza don't share one floor");
            helper.assertTrue(style.plaza().innerLamps() == name.equals("dominion_kingdom"), name + " has the wrong inner lamps: " + style.plaza().innerLamps());
            if (name.equals("dominion_kingdom")) {
                for (RoadSet.Strip strip : List.of(style.avenue(), style.street())) {
                    helper.assertTrue(strip.profile().getFirst().equals(trim) && strip.profile().getLast().equals(trim), "dominion edge is " + strip.profile());
                }
            }
        }
        helper.succeed();
    }

    private static RoadSet roads(String json) {
        return RoadSet.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    private static void roadProfileFromData(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        List<Block> profile = List.of(
                VaelithBlocks.PLACEHOLDER_TRIM.get(), Blocks.POLISHED_BLACKSTONE, VaelithBlocks.PLACEHOLDER_FLOOR.get(),
                VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), VaelithBlocks.PLACEHOLDER_FLOOR.get(), Blocks.POLISHED_BLACKSTONE,
                VaelithBlocks.PLACEHOLDER_TRIM.get());
        String ids = profile.stream().map(b -> "\"" + BuiltInRegistries.BLOCK.getKey(b) + "\"").collect(Collectors.joining(","));
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        BoundingBox box = new BoundingBox(min.getX(), min.getY(), min.getZ(), min.getX() + 7, min.getY() + 2, min.getZ() + 6);
        KingdomRoadPiece piece = new KingdomRoadPiece(KingdomLayout.RoadKind.AVENUE, true, box, min.getY() + 1, new int[0], new int[0],
                NO_PALETTE, roads("{\"avenue\": {\"profile\": [" + ids + "]}}"), new int[0]);
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 6; z++) {
                helper.assertBlockPresent(profile.get(z), new BlockPos(x, 1, z));
            }
        }
        helper.succeed();
    }

    private static void junctionRulePaint(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        int y = min.getY();
        BoundingBox avenue = flat(min, 0, 0, 7, 4);
        BoundingBox branch = flat(min, 2, 5, 4, 7);
        BoundingBox street = flat(min, 0, 5, 7, 7);
        int[] mouth = {min.getX() + 2, min.getZ() + 4, min.getX() + 4, min.getZ() + 4};
        int[] over = {min.getX() + 2, min.getZ() + 5, min.getX() + 4, min.getZ() + 7};
        var templates = level.getStructureManager();
        List<StructurePiece> pieces = List.of(
                new KingdomRoadPiece(KingdomLayout.RoadKind.AVENUE, true, avenue, y + 1, new int[0], new int[0], NO_PALETTE, RoadSet.DEFAULT, mouth),
                new KingdomRoadPiece(KingdomLayout.RoadKind.STREET, false, branch, y + 1, new int[0], new int[0], NO_PALETTE, RoadSet.DEFAULT, over),
                new KingdomRoadPiece(KingdomLayout.RoadKind.STREET, true, street, y + 1, new int[0], new int[0], NO_PALETTE, RoadSet.DEFAULT, over),
                new KingdomJunctionPiece(templates, KingdomLayout.JunctionType.AVENUE_TEE, 0, flat(min, 2, 4, 4, 4), y + 1, NO_PALETTE, RoadSet.DEFAULT, avenue, branch),
                new KingdomJunctionPiece(templates, KingdomLayout.JunctionType.STREET_TEE, 2, flat(min, 2, 5, 4, 7), y + 1, NO_PALETTE, RoadSet.DEFAULT, street, branch));
        for (StructurePiece piece : pieces) {
            paintReloaded(helper, piece, flat(min, 0, 0, 7, 7), min);
        }
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(0, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(6, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(3, 1, 2));
        for (int x = 2; x <= 4; x++) {
            helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(x, 1, 4));
        }
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(1, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(5, 1, 4));
        for (int x = 2; x <= 4; x++) {
            for (int z = 5; z <= 7; z++) {
                helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(x, 1, z));
            }
        }
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(0, 1, 5));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(6, 1, 7));

        paintReloaded(helper, new KingdomJunctionPiece(templates, KingdomLayout.JunctionType.STREET_CROSS, 0, flat(min, 2, 5, 4, 7), y + 1, NO_PALETTE, RoadSet.DEFAULT, street, branch),
                flat(min, 0, 0, 7, 7), min);
        for (int[] corner : new int[][]{{2, 5}, {4, 5}, {2, 7}, {4, 7}}) {
            helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(corner[0], 1, corner[1]));
        }
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(3, 1, 5));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(3, 1, 6));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(2, 1, 6));

        paintReloaded(helper, new KingdomJunctionPiece(level.getStructureManager(), KingdomLayout.JunctionType.PLAZA_MOUTH, 0, flat(min, 2, 7, 6, 7), y + 1,
                NO_PALETTE, RoadSet.DEFAULT, flat(min, 0, 0, 7, 7), flat(min, 2, 8, 6, 9)), flat(min, 0, 0, 7, 7), min);
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(2, 1, 7));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(3, 1, 7));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(4, 1, 7));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(6, 1, 7));
        helper.succeed();
    }

    private static void junctionTemplate(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        RoadSet style = roads("{\"junctions\": {\"plaza_mouth\": \"" + Constants.MOD_ID + ":gametest/junction_fixture\"}}");
        int[][] gold = {{0, 0}, {2, 0}, {4, 2}, {0, 4}};
        int[][] iron = {{4, 0}, {2, 4}, {0, 2}, {0, 0}};
        for (int turns = 0; turns < 4; turns++) {
            BoundingBox box = turns % 2 == 0 ? flat(min, 0, 0, 4, 2) : flat(min, 0, 0, 2, 4);
            paintReloaded(helper, new KingdomJunctionPiece(level.getStructureManager(), KingdomLayout.JunctionType.PLAZA_MOUTH, turns, box,
                    min.getY() + 1, NO_PALETTE, style, flat(min, 0, 0, 7, 7), flat(min, 0, 6, 4, 7)), flat(min, 0, 0, 7, 7), min);
            helper.assertBlockPresent(Blocks.GOLD_BLOCK, new BlockPos(gold[turns][0], 1, gold[turns][1]));
            helper.assertBlockPresent(Blocks.IRON_BLOCK, new BlockPos(iron[turns][0], 1, iron[turns][1]));
        }
        paintReloaded(helper, new KingdomJunctionPiece(level.getStructureManager(), KingdomLayout.JunctionType.PLAZA_MOUTH, 0, flat(min, 0, 0, 4, 3),
                min.getY() + 1, NO_PALETTE, style, flat(min, 0, 0, 7, 7), flat(min, 0, 6, 4, 7)), flat(min, 0, 0, 7, 7), min);
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(0, 1, 0));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(4, 1, 0));
        helper.succeed();
    }

    private static BoundingBox flat(BlockPos min, int x0, int z0, int x1, int z1) {
        return new BoundingBox(min.getX() + x0, min.getY(), min.getZ() + z0, min.getX() + x1, min.getY() + 2, min.getZ() + z1);
    }

    private static void paintReloaded(GameTestHelper helper, StructurePiece piece, BoundingBox area, BlockPos min) {
        ServerLevel level = helper.getLevel();
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = piece.createTag(context);
        StructurePiece loaded = piece.getType().load(context, saved);
        helper.assertTrue(loaded.createTag(context).equals(saved), piece.getType() + " didn't survive a save");
        loaded.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), area, new ChunkPos(min), min);
    }

    private static void kingdomBiomes(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        TagKey<Biome> underground = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("c", "is_underground"));
        TagKey<Biome> noSky = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "no_sky"));
        TagKey<Biome> shrine = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "has_structure/shrine"));
        for (var entry : Map.of(
                "dominion_kingdom", VaelithParticles.EMBER,
                "celestial_kingdom", VaelithParticles.MOTE,
                "dominion_kingdom_restored", VaelithParticles.EMBER,
                "celestial_kingdom_restored", VaelithParticles.MOTE).entrySet()) {
            String name = entry.getKey();
            var biome = biomes.getHolderOrThrow(ResourceKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, name)));
            helper.assertTrue(biome.is(BiomeTags.IS_OVERWORLD), name + " isn't in is_overworld");
            helper.assertTrue(biome.is(underground), name + " isn't in c:is_underground");
            helper.assertTrue(biome.is(noSky), name + " shows the sky inside the cavern");
            helper.assertFalse(biome.is(shrine), name + " lets shrines start inside it");
            helper.assertTrue(biome.value().getGenerationSettings().features().stream().flatMap(HolderSet::stream).map(feature -> feature.unwrapKey().orElseThrow().location())
                    .noneMatch(id -> Set.of("minecraft", Constants.MOD_ID).contains(id.getNamespace())), name + " has features");
            SimpleParticleType particle = entry.getValue().get();
            helper.assertTrue(BuiltInRegistries.PARTICLE_TYPE.getKey(particle) != null, name + " particle isn't registered");
            helper.assertTrue(biome.value().getAmbientParticle().filter(p -> p.getOptions() == particle).isPresent(), name + " doesn't drift its particle");
            if (name.endsWith("_restored")) {
                helper.assertTrue(biome.value().getMobSettings().getMobs(MobCategory.MONSTER).isEmpty(), name + " still spawns monsters");
            }
        }
        helper.succeed();
    }

    private static void kingdomMusic(GameTestHelper helper) {
        var biomes = helper.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        KingdomMusic.TRACKS.forEach((biome, songs) -> {
            helper.assertTrue(biomes.containsKey(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, biome.replace("_restored", ""))), "no kingdom for " + biome);
            for (String song : songs) {
                helper.assertTrue(KingdomMusic.class.getResource("/assets/vaelith/music/" + song + ".mp3") != null, "no track " + song);
            }
        });
        helper.succeed();
    }

    private static void cavernStampsBiome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos min = helper.absolutePos(new BlockPos(3, 1, 3));
        ResourceLocation biome = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "dominion_kingdom");
        BlockPos corner = new BlockPos(min.getX() & ~15, min.getY(), min.getZ() & ~15);
        KingdomCavernPiece piece = new KingdomCavernPiece(corner.getX(), corner.getY(), corner.getZ(), new KingdomCavern(4, 4, 12, 8, 1),
                new int[0], new int[0], NO_PALETTE, biome);
        paintReloaded(helper, piece, new BoundingBox(min), min);
        helper.assertTrue(biomeAt(level, corner.above(2)).is(biome), "inside the footprint is " + biomeAt(level, corner.above(2)));
        helper.assertTrue(biomeAt(level, corner.offset(8, 2, 0)).is(biome), "the edge of the dome is " + biomeAt(level, corner.offset(8, 2, 0)));
        helper.assertFalse(biomeAt(level, corner.offset(15, 2, 15)).is(biome), "stamped outside the footprint");
        helper.assertFalse(biomeAt(level, corner.above(32)).is(biome), "stamped above the cavern");
        helper.succeed();
    }

    private static Holder<Biome> biomeAt(ServerLevel level, BlockPos pos) {
        return level.getNoiseBiome(QuartPos.fromBlock(pos.getX()), QuartPos.fromBlock(pos.getY()), QuartPos.fromBlock(pos.getZ()));
    }

    private static void oneKingdomPerType(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkGeneratorStructureState state = level.getChunkSource().getGeneratorState();
        var sets = level.registryAccess().registryOrThrow(Registries.STRUCTURE_SET);
        HolderSet.Named<StructureSet> kingdoms = sets.getTag(TagKey.create(Registries.STRUCTURE_SET, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdoms"))).orElseThrow();
        helper.assertTrue(kingdoms.size() == 2, "kingdoms tag has " + kingdoms.size() + " sets");
        List<ChunkPos> found = new ArrayList<>();
        for (var set : kingdoms) {
            helper.assertTrue(set.value().placement() instanceof UniquePlacement, set.getRegisteredName() + " isn't placed once per world");
            helper.assertTrue(set.value().structures().size() == 1, set.getRegisteredName() + " holds more than one kingdom");
            UniquePlacement placement = (UniquePlacement) set.value().placement();
            List<ChunkPos> candidates = placement.chunks(state.getLevelSeed());
            helper.assertTrue(candidates.equals(placement.chunks(state.getLevelSeed())), set.getRegisteredName() + " candidates change between calls");
            helper.assertTrue(new HashSet<>(candidates).size() == candidates.size(), set.getRegisteredName() + " repeats a candidate: " + candidates);
            int hits = 0;
            for (int x = -200; x <= 200; x++) {
                for (int z = -200; z <= 200; z++) {
                    if (placement.isStructureChunk(state, x, z)) {
                        helper.assertTrue(candidates.contains(new ChunkPos(x, z)), set.getRegisteredName() + " starts at " + x + "," + z + ", not a candidate");
                        hits++;
                    }
                }
            }
            helper.assertTrue(hits == candidates.size(), set.getRegisteredName() + " has " + hits + " start chunks for " + candidates.size() + " candidates");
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
            StructureSet set = sets.getOrThrow(ResourceKey.create(Registries.STRUCTURE_SET, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, name)));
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
