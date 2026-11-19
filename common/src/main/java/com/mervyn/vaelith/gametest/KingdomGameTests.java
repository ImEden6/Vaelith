package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.UniquePlacement;
import com.mervyn.vaelith.worldgen.SpreadPlacement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.tags.TagKey;
import net.minecraft.core.HolderSet;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class KingdomGameTests {

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        tests.add(test("road_style_comes_from_data", FLOOR, 20, KingdomGameTests::roadStyleFromData));
        tests.add(test("road_profile_from_data", FLOOR, 20, KingdomGameTests::roadProfileFromData));
        tests.add(test("road_junctions_read_as_one", FLOOR, 20, KingdomGameTests::roadJunctions));
        tests.add(test("one_kingdom_per_type", FLOOR, 20, KingdomGameTests::oneKingdomPerType));
        return tests;
    }

    private static void roadStyleFromData(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RoadSet style = roads("{\"plaza\": {\"grid\": {\"spacing\": 0}, \"statues\": false}, \"lamp_post_height\": 3}");
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos lamp = helper.absolutePos(new BlockPos(3, 2, 3));
        BoundingBox box = new BoundingBox(min.getX(), min.getY(), min.getZ(), min.getX() + 6, min.getY() + 2 + style.lampPostHeight(), min.getZ() + 6);
        KingdomRoadPiece piece = new KingdomRoadPiece(KingdomLayout.RoadKind.PLAZA, true, box, min.getY() + 1,
                new int[]{lamp.getX(), lamp.getZ()}, Constants.MOD_ID + ":gametest/no_palette", style);
        CompoundTag saved = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
        KingdomRoadPiece loaded = new KingdomRoadPiece(saved);
        helper.assertTrue(loaded.createTag(StructurePieceSerializationContext.fromLevel(level)).equals(saved), "roads didn't survive a save");
        loaded.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_PARAPET.get(), new BlockPos(3, 5, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_LANTERN.get(), new BlockPos(3, 6, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(0, 1, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(1, 1, 3));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(3, 1, 1));
        helper.forEveryBlockInStructure(pos -> helper.assertBlockNotPresent(VaelithBlocks.PLACEHOLDER_STATUE.get(), pos));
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
        KingdomRoadPiece piece = new KingdomRoadPiece(KingdomLayout.RoadKind.AVENUE, true, box, min.getY() + 1, new int[0],
                Constants.MOD_ID + ":gametest/no_palette", roads("{\"avenue\": {\"profile\": [" + ids + "]}}"));
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
        for (int x = 0; x <= 7; x++) {
            for (int z = 0; z <= 6; z++) {
                helper.assertBlockPresent(profile.get(z), new BlockPos(x, 1, z));
            }
        }
        helper.succeed();
    }

    private static void roadJunctions(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 0));
        int y = min.getY();
        int[][] rects = {{0, 0, 7, 4}, {2, 5, 4, 7}, {0, 5, 7, 7}};
        KingdomLayout.RoadKind[] kinds = {KingdomLayout.RoadKind.AVENUE, KingdomLayout.RoadKind.STREET, KingdomLayout.RoadKind.STREET};
        boolean[] alongX = {true, false, true};
        List<KingdomRoadPiece> pieces = new ArrayList<>();
        for (int i = 0; i < rects.length; i++) {
            List<Integer> cross = new ArrayList<>();
            for (int j = 0; j < rects.length; j++) {
                if (j != i) {
                    int[] r = rects[j];
                    cross.addAll(List.of(min.getX() + r[0], min.getZ() + r[1], min.getX() + r[2], min.getZ() + r[3], kinds[j].ordinal(), alongX[j] ? 1 : 0));
                }
            }
            int[] r = rects[i];
            BoundingBox box = new BoundingBox(min.getX() + r[0], y, min.getZ() + r[1], min.getX() + r[2], y + 2, min.getZ() + r[3]);
            KingdomRoadPiece piece = new KingdomRoadPiece(kinds[i], alongX[i], box, y + 1, new int[0], Constants.MOD_ID + ":gametest/no_palette",
                    RoadSet.DEFAULT, cross.stream().mapToInt(Integer::intValue).toArray());
            CompoundTag saved = piece.createTag(StructurePieceSerializationContext.fromLevel(level));
            KingdomRoadPiece loaded = new KingdomRoadPiece(saved);
            helper.assertTrue(loaded.createTag(StructurePieceSerializationContext.fromLevel(level)).equals(saved), "road junctions didn't survive a save");
            pieces.add(loaded);
        }
        BoundingBox all = new BoundingBox(min.getX(), y, min.getZ(), min.getX() + 7, y + 2, min.getZ() + 7);
        for (int i = pieces.size() - 1; i >= 0; i--) {
            pieces.get(i).postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), all, new ChunkPos(min), min);
        }
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(0, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(6, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(3, 1, 2));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(2, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(3, 1, 4));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_TRIM.get(), new BlockPos(4, 1, 4));
        for (int x = 2; x <= 4; x++) {
            for (int z = 5; z <= 7; z++) {
                helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(x, 1, z));
            }
        }
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(0, 1, 5));
        helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), new BlockPos(6, 1, 7));
        helper.succeed();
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
