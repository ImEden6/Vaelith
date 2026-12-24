package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.KingdomLanternBlock;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.OathAltarBlockEntity;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.folk.Town;
import com.mervyn.vaelith.item.DepthAstrolabeItem;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithItems;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class AltarGameTests {

    private static final String NO_PALETTE = Constants.MOD_ID + ":gametest/no_palette";
    private static final List<String> INSIDE = List.of(
            "kingdom/sanctuary", "kingdom/archive", "kingdom/palace", "kingdom/landmark_citadel");
    private static final List<String> YARD = List.of(
            "outpost/tier1_subterranean_outpost", "vault/tier1_sealed_vault", "kingdom/dwelling_row", "kingdom/dwelling_tower",
            "shrine/tier1_shrine", "crypt/tier1_burial_chamber", "kingdom/mausoleum", "kingdom/scriptorium");
    private static final List<String> TIGHT = List.of("kingdom/dwelling_tower", "kingdom/mausoleum", "kingdom/scriptorium");

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (Rotation rotation : Rotation.values()) {
            for (String template : INSIDE) {
                tests.add(turned("altar_inside_", template, rotation, AltarGameTests::altarInside));
            }
            for (String template : YARD) {
                tests.add(turned("altar_in_yard_", template, rotation, AltarGameTests::altarInYard));
            }
        }
        tests.add(test("every_district_has_altar_and_engines", FLOOR, 20, AltarGameTests::everyDistrictCovered));
        tests.add(test("kingdom_registers_without_its_chunks", FLOOR, 20, AltarGameTests::registersWithoutChunks));
        tests.add(test("template_altar_is_kept", FLOOR, 20, AltarGameTests::templateAltarKept));
        tests.add(test("altar_appears_on_chunk_load", FLOOR, 100, AltarGameTests::appearsOnChunkLoad));
        tests.add(test("astrolabe_picks_the_dead_twin", FLOOR, 20, AltarGameTests::astrolabePicksDeadTwin));
        tests.add(test("altar_yard_first_building_only", FLOOR, 20, AltarGameTests::yardMarks));
        for (String theme : PALETTES) {
            tests.add(test("dead_building_is_dark_" + theme, Constants.MOD_ID + ":kingdom/" + (theme.equals("dominion") ? "palace" : "landmark_citadel"), 20,
                    helper -> deadBuilding(helper, theme)));
            tests.add(test("altar_yard_lights_" + theme, Constants.MOD_ID + ":kingdom/dwelling_tower", 20, helper -> yardLights(helper, theme)));
        }
        for (String theme : PALETTES) {
            tests.add(paletteAltar(theme, "kingdom/palace"));
        }
        tests.add(paletteAltar("celestial", "kingdom/landmark_citadel"));
        tests.add(test("only_the_landmarks_keep_a_light", FLOOR, 20, AltarGameTests::onlyTheLandmarksKeepALight));
        tests.add(test("yard_altar_follows_theme", FLOOR, 20, AltarGameTests::yardAltarFollowsTheme));
        tests.add(test("altars_drop_themselves", FLOOR, 20, AltarGameTests::altarsDropThemselves));
        int plot = 0;
        for (String template : TIGHT) {
            for (Rotation rotation : Rotation.values()) {
                int z = plot++ * 96;
                tests.add(test("guardian_leaves_yard_altar_" + template.replace('/', '_') + "_" + rotation.getSerializedName(), FLOOR, 6000,
                        helper -> guardianLeaves(helper, template, rotation, z)));
            }
        }
        return tests;
    }

    private static TestFunction turned(String name, String template, Rotation rotation, BiConsumer<GameTestHelper, String> body) {
        return new TestFunction("vaelith", "vaelith." + name + template.replace('/', '_') + "_" + rotation.getSerializedName(),
                Constants.MOD_ID + ":" + template, rotation, 20, 0, true, helper -> body.accept(helper, template));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, path);
    }

    private static KingdomBuildingPiece building(ServerLevel level, String template, BlockPos pos, Rotation rotation, String district) {
        return new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template), pos, rotation, NO_PALETTE, district);
    }

    private static KingdomBuildingPiece clippedPiece(GameTestHelper helper, String template) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(0, 1, 0));
        KingdomBuildingPiece piece = building(level, template, origin, helper.getTestRotation(), "gametest#0");
        BlockPos altar = piece.altarPos();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                new BoundingBox(origin), new ChunkPos(origin), origin);
        helper.assertTrue(piece.altarPos().equals(altar), template + " altar changed after a chunk clipped the piece");
        return piece;
    }

    private static void altarInside(GameTestHelper helper, String template) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece piece = clippedPiece(helper, template);
        BlockPos altar = piece.altarPos();
        List<BlockPos> placed = BlockPos.betweenClosedStream(piece.getBoundingBox())
                .filter(pos -> level.getBlockState(pos).is(VaelithBlocks.OATH_ALTAR.get()))
                .map(BlockPos::immutable)
                .toList();
        helper.assertTrue(placed.equals(List.of(altar)), template + " anchor is " + altar + ", placed altars " + placed);
        helper.assertTrue(level.getBlockState(altar.below()).isFaceSturdy(level, altar.below(), Direction.UP), template + " altar has no floor");
        assertGuardianFits(helper, altar, template);
        helper.succeed();
    }

    private static void altarInYard(GameTestHelper helper, String template) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece piece = clippedPiece(helper, template);
        BlockPos altar = piece.altarPos();
        int depth = level.getStructureManager().getOrCreate(id(template)).getSize().getZ();
        BlockPos corner = helper.absolutePos(new BlockPos(1, 1, depth - 2));
        helper.assertTrue(altar.equals(corner), template + " anchor is " + altar + ", front corner is " + corner);
        KingdomBuildingPiece.markQuarters(List.of(piece));
        paintYard(level, piece);
        Rotation turn = helper.getTestRotation();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                BlockPos pos = altar.offset(new BlockPos(dx, -1, dz).rotate(turn));
                Block pad = dx == 0 || dz == 0 ? VaelithBlocks.PLACEHOLDER_TRIM.get() : VaelithBlocks.PLACEHOLDER_FLOOR.get();
                helper.assertTrue(level.getBlockState(pos).is(pad), template + " pad has " + level.getBlockState(pos) + " at " + pos);
            }
        }
        Map<BlockPos, Block> yard = new HashMap<>();
        for (int dx = -1; dx <= 1; dx += 2) {
            yard.put(altar.offset(new BlockPos(dx, 0, -1).rotate(turn)), VaelithBlocks.PLACEHOLDER_PARAPET.get());
            yard.put(altar.offset(new BlockPos(dx, 1, -1).rotate(turn)), VaelithBlocks.PLACEHOLDER_LANTERN.get());
            yard.put(altar.offset(new BlockPos(dx, 0, 0).rotate(turn)), VaelithBlocks.PLACEHOLDER_BRAZIER.get());
        }
        BlockPos stop = Town.yardStop(piece).spot();
        helper.assertFalse(piece.getBoundingBox().isInside(stop), template + " lamp-keeper stops on the lot at " + stop);
        for (BlockPos pos : BlockPos.betweenClosed(altar.offset(-1, 0, -1), altar.offset(1, 4, 1))) {
            BlockState state = level.getBlockState(pos);
            Block wanted = yard.getOrDefault(pos.immutable(), Blocks.AIR);
            helper.assertTrue(state.is(wanted), template + " has " + state + " at " + pos + ", wanted " + wanted);
            if (wanted == VaelithBlocks.PLACEHOLDER_BRAZIER.get()) {
                helper.assertFalse(state.getValue(BrazierBlock.LIT), template + " yard brazier starts lit");
                helper.assertTrue(stop.distSqr(pos) <= 4 * 4, template + " yard brazier at " + pos + " is too far from the stop at " + stop);
                for (BlockPos near : BlockPos.betweenClosed(pos.offset(-4, -2, -4), pos.offset(4, 2, 4))) {
                    helper.assertFalse(piece.getBoundingBox().isInside(near) && level.getBlockState(near).getBlock() instanceof VaultSealBlock,
                            template + " yard brazier is in reach of a seal at " + near);
                }
            }
        }
        level.setBlock(altar, VaelithBlocks.OATH_ALTAR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        assertGuardianFits(helper, altar, template);
        helper.succeed();
    }

    private static void paintYard(ServerLevel level, KingdomBuildingPiece piece) {
        BoundingBox b = piece.getBoundingBox();
        BlockPos origin = piece.templatePosition();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(),
                new BoundingBox(b.minX(), b.minY() - 1, b.minZ(), b.maxX(), b.maxY(), b.maxZ()), new ChunkPos(origin), origin);
    }

    private static void yardMarks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos c = helper.absolutePos(BlockPos.ZERO).offset(6144, 20, 6144);
        KingdomBuildingPiece sanctuary = building(level, "kingdom/sanctuary", c, Rotation.NONE, "necropolis#0");
        KingdomBuildingPiece mausoleum = building(level, "kingdom/mausoleum", c.offset(60, 0, 0), Rotation.NONE, "necropolis#0");
        KingdomBuildingPiece row = building(level, "kingdom/dwelling_row", c.offset(0, 0, 60), Rotation.NONE, "residential#1");
        KingdomBuildingPiece tower = building(level, "kingdom/dwelling_tower", c.offset(60, 0, 60), Rotation.NONE, "residential#1");
        KingdomBuildingPiece.markQuarters(List.of(sanctuary, mausoleum, row, tower));
        helper.assertFalse(sanctuary.hasYardAltar(), "a template altar got a yard");
        helper.assertFalse(mausoleum.hasYardAltar() || tower.hasYardAltar(), "a later building got a yard altar");
        helper.assertTrue(row.hasYardAltar(), "first building without a template altar has no yard altar");
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        helper.assertTrue(new KingdomBuildingPiece(context, row.createTag(context)).hasYardAltar(), "yard altar lost on reload");
        helper.succeed();
    }

    private static void yardLights(GameTestHelper helper, String theme) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id("kingdom/dwelling_tower"),
                helper.absolutePos(new BlockPos(0, 1, 0)), Rotation.NONE, Constants.MOD_ID + ":palette/" + theme, "residential#0");
        KingdomBuildingPiece.markQuarters(List.of(piece));
        paintYard(level, piece);
        BlockPos altar = piece.altarPos();
        boolean dominion = theme.equals("dominion");
        Block lantern = dominion ? VaelithBlocks.ANCIENT_METAL_LANTERN.get() : VaelithBlocks.PALE_STONE_LANTERN.get();
        Block brazier = dominion ? VaelithBlocks.ANCIENT_METAL_BRAZIER.get() : VaelithBlocks.PALE_STONE_BRAZIER.get();
        for (BlockPos pos : BlockPos.betweenClosed(altar.offset(-1, -1, -1), altar.offset(1, -1, 1))) {
            BlockState pad = level.getBlockState(pos);
            helper.assertTrue(!pad.isAir() && !BuiltInRegistries.BLOCK.getKey(pad.getBlock()).getPath().startsWith("placeholder"), theme + " pad is " + pad);
        }
        for (BlockPos pos : BlockPos.betweenClosed(altar.offset(-1, 1, -1), altar.offset(1, 1, 1))) {
            boolean onPost = pos.getX() != altar.getX() && pos.getZ() == altar.getZ() - 1;
            helper.assertTrue(onPost || level.getBlockState(pos).isAir(), theme + " has " + level.getBlockState(pos) + " above the yard at " + pos);
        }
        QuarterState quarter = new QuarterState("residential#0", "residential", altar, List.of(piece.getBoundingBox()));
        for (int dx = -1; dx <= 1; dx += 2) {
            BlockState onPost = level.getBlockState(altar.offset(dx, 1, -1));
            helper.assertTrue(onPost.is(lantern) && onPost.getValue(LampBlock.LIT), theme + " has " + onPost + " on its post");
            BlockPos pos = altar.offset(dx, 0, 0);
            helper.assertTrue(level.getBlockState(pos).is(brazier), theme + " has no brazier");
            helper.assertFalse(level.getBlockState(pos).getValue(BrazierBlock.LIT), theme + " brazier starts lit");
        }
        for (int dx = -1; dx <= 1; dx += 2) {
            BlockPos pos = altar.offset(dx, 0, 0);
            KingdomRevival.applyQuarterPass(level, level.getChunkAt(pos), quarter, false);
            helper.assertTrue(level.getBlockState(pos).getValue(BrazierBlock.LIT), theme + " brazier stayed cold after revival");
        }
        helper.succeed();
    }

    private static void deadBuilding(GameTestHelper helper, String theme) {
        ServerLevel level = helper.getLevel();
        String template = theme.equals("dominion") ? "kingdom/palace" : "kingdom/landmark_citadel";
        KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template),
                helper.absolutePos(new BlockPos(0, 1, 0)), Rotation.NONE, Constants.MOD_ID + ":palette/" + theme, "palace#0");
        paintYard(level, piece);
        BoundingBox box = piece.getBoundingBox();
        List<BlockPos> lights = BlockPos.betweenClosedStream(box).filter(pos -> {
            Block block = level.getBlockState(pos).getBlock();
            return block instanceof LampBlock || block instanceof KingdomLanternBlock || block instanceof BrazierBlock;
        }).map(BlockPos::immutable).toList();
        helper.assertTrue(lights.size() > 90, template + " only has " + lights.size() + " lights");
        Set<BlockPos> staysLit = level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).getOptional(id("lights_out/" + template)).orElseThrow().list().stream()
                .flatMap(processor -> ((LightsOutProcessor) processor).staysLit().stream())
                .collect(Collectors.toSet());
        Set<BlockPos> burning = lights.stream()
                .filter(pos -> level.getBlockState(pos).getLightEmission() > 0)
                .map(pos -> pos.subtract(piece.templatePosition()))
                .collect(Collectors.toSet());
        helper.assertTrue(burning.equals(staysLit), template + " starts with light at " + burning + ", wanted " + staysLit);
        helper.assertTrue(burning.size() * 6 < lights.size(), template + " keeps " + burning.size() + " of " + lights.size() + " lights, that isn't dead");
        QuarterState palace = new QuarterState("palace#0", "palace", piece.altarPos(), List.of(box));
        ChunkPos.rangeClosed(new ChunkPos(new BlockPos(box.minX(), 0, box.minZ())), new ChunkPos(new BlockPos(box.maxX(), 0, box.maxZ())))
                .forEach(chunk -> KingdomRevival.applyQuarterPass(level, level.getChunk(chunk.x, chunk.z), palace, false));
        for (BlockPos pos : lights) {
            helper.assertTrue(level.getBlockState(pos).getLightEmission() > 0, template + " has " + level.getBlockState(pos) + " after its quarter came back");
        }
        helper.succeed();
    }

    private static void onlyTheLandmarksKeepALight(GameTestHelper helper) {
        Set<ResourceLocation> lists = helper.getLevel().registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).keySet().stream()
                .filter(list -> list.getPath().startsWith("lights_out/"))
                .collect(Collectors.toSet());
        helper.assertTrue(lists.equals(Set.of(id("lights_out/kingdom/palace"), id("lights_out/kingdom/landmark_citadel"))), "lights stay on in " + lists);
        helper.succeed();
    }

    private static void guardianLeaves(GameTestHelper helper, String template, Rotation rotation, int z) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-6144, 30, 6144 + z);
        KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template),
                origin, rotation, Constants.MOD_ID + ":palette/dominion", "gametest#0");
        KingdomBuildingPiece.markQuarters(List.of(piece));
        BlockPos altar = piece.altarPos();
        Direction front = rotation.rotate(Direction.SOUTH);
        BoundingBox plot = piece.getBoundingBox().inflatedBy(10);
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(new BlockPos(plot.minX(), 0, plot.minZ())),
                new ChunkPos(new BlockPos(plot.maxX(), 0, plot.maxZ()))).toList();
        chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        for (BlockPos pos : BlockPos.betweenClosed(plot.minX(), altar.getY() - 1, plot.minZ(), plot.maxX(), altar.getY() - 1, plot.maxZ())) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        paintYard(level, piece);
        level.setBlock(altar, VaelithBlocks.OATH_ALTAR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        BronzeSentinel sentinel = VaelithEntities.BRONZE_SENTINEL.get().create(level, null, altar.above(), MobSpawnType.EVENT, true, false);
        sentinel.setPersistenceRequired();
        level.addFreshEntity(sentinel);
        Vec3 goal = Vec3.atBottomCenterOf(altar.relative(front, 8));
        helper.onEachTick(() -> {
            if (helper.getTick() % 20 == 0) {
                sentinel.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.0);
            }
            if (sentinel.tickCount > 400) {
                helper.fail(template + " " + rotation.getSerializedName() + " sentinel is still " + sentinel.position().subtract(Vec3.atBottomCenterOf(altar)) + " from its altar");
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(sentinel.position().subtract(Vec3.atBottomCenterOf(altar)).horizontalDistance() >= 4,
                    template + " " + rotation.getSerializedName() + " sentinel never got off its altar, ticked " + sentinel.tickCount);
            sentinel.discard();
            chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, false));
        });
    }

    private static void assertGuardianFits(GameTestHelper helper, BlockPos altar, String template) {
        ServerLevel level = helper.getLevel();
        StructureUtils.removeBarriers(helper.getBounds(), level);
        AABB guardian = VaelithEntities.BRONZE_SENTINEL.get().getSpawnAABB(altar.getX() + 0.5, altar.getY() + 1, altar.getZ() + 0.5);
        helper.assertTrue(level.noCollision(guardian), template + " altar has no headroom for a sentinel");
        helper.assertTrue(Direction.Plane.HORIZONTAL.stream()
                .anyMatch(side -> level.noCollision(guardian.expandTowards(side.getStepX() * 2, 0, side.getStepZ() * 2))),
                template + " altar has no way off");
    }

    private static void everyDistrictCovered(GameTestHelper helper) {
        var structures = helper.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (String theme : PALETTES) {
            KingdomStructure kingdom = (KingdomStructure) structures.getOrThrow(ResourceKey.create(Registries.STRUCTURE, id(theme + "_kingdom")));
            helper.assertTrue(INSIDE.contains(kingdom.landmark().getPath()), kingdom.landmark() + " has no altar test");
            helper.assertTrue(EngineRegistry.INSTANCE.get(theme, "palace") != null, theme + " palace has no engines");
            for (KingdomStructure.DistrictEntry district : kingdom.districts()) {
                helper.assertTrue(EngineRegistry.INSTANCE.get(theme, district.name()) != null, theme + " " + district.name() + " has no engines");
                district.hero().ifPresent(hero -> helper.assertTrue(INSIDE.contains(hero.getPath()), hero + " has no altar test"));
                for (KingdomStructure.BuildingEntry b : district.buildings()) {
                    helper.assertTrue(YARD.contains(b.template().getPath()), b.template() + " has no altar test");
                }
            }
        }
        helper.succeed();
    }

    private static void registersWithoutChunks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos c = helper.absolutePos(BlockPos.ZERO).offset(4096, 20, 4096);
        KingdomBuildingPiece palace = building(level, "kingdom/palace", c, Rotation.CLOCKWISE_90, "landmark");
        KingdomBuildingPiece sanctuary = building(level, "kingdom/sanctuary", c.offset(60, 0, 0), Rotation.CLOCKWISE_180, "necropolis#0");
        BlockPos row = c.offset(-60, 0, 0);
        BlockPos tower = c.offset(0, 0, 80);
        List<StructurePiece> pieces = List.of(
                new KingdomCavernPiece(c.getX(), c.getY(), c.getZ(), new KingdomCavern(100, 90, 60, 10, 1),
                        new int[0], new int[0], NO_PALETTE, id("dominion_kingdom")),
                new KingdomRoadPiece(KingdomLayout.RoadKind.PLAZA, true, new BoundingBox(c), c.getY(), new int[]{c.getX() + 5, c.getZ()}, new int[]{c.getX() + 3, c.getZ() - 4},
                        NO_PALETTE, RoadSet.DEFAULT, new int[0]),
                palace, sanctuary,
                building(level, "kingdom/dwelling_row", row, Rotation.NONE, "residential#1"),
                building(level, "kingdom/mausoleum", c.offset(60, 0, 40), Rotation.NONE, "necropolis#0"),
                building(level, "kingdom/dwelling_tower", tower, Rotation.CLOCKWISE_180, "residential#3"));
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getOrThrow(ResourceKey.create(Registries.STRUCTURE, id("dominion_kingdom")));
        ChunkPos chunk = new ChunkPos(c);
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        StructureStart start = StructureStart.loadStaticStart(context,
                new StructureStart(structure, chunk, 0, new PiecesContainer(pieces)).createTag(context, chunk), level.getSeed());

        KingdomRecord record = KingdomRevival.registerFromStructureStart(level, start);
        helper.assertTrue(record.quarters().keySet().equals(Set.of("necropolis#0", "residential#1", "residential#3")), "quarters are " + record.quarters().keySet());
        assertAnchor(helper, record, "landmark", palace.altarPos());
        assertAnchor(helper, record, "necropolis#0", sanctuary.altarPos());
        assertAnchor(helper, record, "residential#1", row.offset(1, 0, 13));
        assertAnchor(helper, record, "residential#3", tower.offset(-1, 0, -12));
        helper.assertTrue(record.quarter("necropolis#0").pieceBounds().size() == 2, "necropolis lost a building");
        List<BlockPos> plazaLamps = List.of(c.offset(3, 1 + RoadSet.DEFAULT.lampPostHeight(), -4));
        helper.assertTrue(record.palace().roadLamps().equals(plazaLamps) && record.palace().pieceBounds().size() == 1, "the palace has lamps at " + record.palace().roadLamps() + ", boxes " + record.palace().pieceBounds());
        for (QuarterState quarter : record.allQuarters()) {
            helper.assertFalse(quarter.engines().isEmpty(), quarter.quarterId() + " has no engines");
            helper.assertFalse(level.isLoaded(quarter.anchorPos()), quarter.quarterId() + " chunk was loaded to find its anchor");
        }
        helper.assertTrue(KingdomRevival.registerFromStructureStart(level, start) == record, "a second chunk registered the kingdom again");
        helper.succeed();
    }

    private static void assertAnchor(GameTestHelper helper, KingdomRecord record, String quarter, BlockPos expected) {
        BlockPos anchor = record.quarter(quarter).anchorPos();
        helper.assertTrue(anchor.equals(expected), quarter + " anchor is " + anchor + ", expected " + expected);
    }

    private static QuarterState quarter(String id, BlockPos anchor) {
        return new QuarterState(id, KingdomRevival.stripDistrictIndex(id), anchor, List.of(new BoundingBox(anchor)));
    }

    private static void templateAltarKept(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3, 2, 3);
        helper.setBlock(pos, VaelithBlocks.OATH_ALTAR.get());
        OathAltarBlockEntity altar = helper.getBlockEntity(pos);
        altar.addRelic(new ItemStack(VaelithItems.BELL_CLAPPER_RELIC.get()));
        QuarterState palace = quarter("landmark", helper.absolutePos(pos));
        KingdomRecord record = new KingdomRecord("dominion:kept_altar", "dominion", palace.anchorPos(), new BoundingBox(palace.anchorPos()),
                palace, Map.of("garrison#0", quarter("garrison#0", helper.absolutePos(new BlockPos(5, 2, 5)))));
        for (int i = 0; i < 2; i++) {
            KingdomRevival.ensureAltar(level, record, palace);
            BlockState state = helper.getBlockState(pos);
            helper.assertTrue(state.is(VaelithBlocks.OATH_ALTAR.get()) && state.getValue(OathAltarBlock.SEALED), "palace altar is " + state);
            helper.assertTrue(helper.getBlockEntity(pos) == altar, "altar block entity was replaced");
            helper.assertTrue(altar.kingdomId().equals("dominion:kept_altar") && altar.quarterId().equals("landmark"), "altar isn't bound");
            helper.assertTrue(altar.placedRelics().size() == 1, "altar lost its relic");
        }
        helper.succeed();
    }

    private static Block themeAltar(String theme) {
        return (theme.equals("celestial") ? VaelithBlocks.CELESTIAL_OATH_ALTAR : VaelithBlocks.OATH_ALTAR).get();
    }

    private static TestFunction paletteAltar(String theme, String template) {
        return test("altar_matches_its_palette_" + theme + "_" + template.replace('/', '_'), Constants.MOD_ID + ":" + template, 20,
                helper -> altarMatchesPalette(helper, theme, template));
    }

    private static void altarMatchesPalette(GameTestHelper helper, String theme, String template) {
        ServerLevel level = helper.getLevel();
        KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template),
                helper.absolutePos(new BlockPos(0, 1, 0)), Rotation.NONE, Constants.MOD_ID + ":palette/" + theme, "landmark");
        paintYard(level, piece);
        BlockPos pos = piece.altarPos();
        Block wanted = themeAltar(theme);
        helper.assertTrue(level.getBlockState(pos).is(wanted), theme + " " + template + " placed " + level.getBlockState(pos));
        BlockEntity placed = level.getBlockEntity(pos);
        QuarterState palace = quarter("landmark", pos);
        KingdomRecord record = new KingdomRecord(theme + ":palette_" + template, theme, pos, new BoundingBox(pos),
                palace, Map.of("garrison#0", quarter("garrison#0", pos.offset(2, 0, 2))));
        KingdomRevival.ensureAltar(level, record, palace);
        helper.assertTrue(level.getBlockState(pos).is(wanted), theme + " " + template + " altar became " + level.getBlockState(pos));
        helper.assertTrue(level.getBlockEntity(pos) == placed, "altar block entity was replaced");
        helper.assertTrue(placed instanceof OathAltarBlockEntity altar && altar.kingdomId().equals(record.kingdomId())
                && altar.quarterId().equals("landmark"), "altar isn't bound");
        helper.succeed();
    }

    private static void yardAltarFollowsTheme(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String theme : PALETTES) {
            BlockPos pos = new BlockPos(theme.equals("celestial") ? 5 : 2, 2, 2);
            QuarterState yard = quarter("residential#0", helper.absolutePos(pos));
            KingdomRecord record = new KingdomRecord(theme + ":yard_altar", theme, yard.anchorPos(), new BoundingBox(yard.anchorPos()),
                    quarter("landmark", helper.absolutePos(new BlockPos(2, 2, 5))), Map.of("residential#0", yard));
            KingdomRevival.ensureAltar(level, record, yard);
            helper.assertBlockPresent(themeAltar(theme), pos);
            OathAltarBlockEntity altar = helper.getBlockEntity(pos);
            helper.assertTrue(altar.kingdomId().equals(record.kingdomId()) && altar.quarterId().equals("residential#0"), theme + " yard altar isn't bound");
        }
        helper.succeed();
    }

    private static void altarsDropThemselves(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = new BlockPos(3, 2, 3);
        for (String theme : PALETTES) {
            Block block = themeAltar(theme);
            helper.setBlock(pos, block);
            List<ItemStack> drops = Block.getDrops(helper.getBlockState(pos), level, helper.absolutePos(pos),
                    level.getBlockEntity(helper.absolutePos(pos)), null, new ItemStack(Items.IRON_PICKAXE));
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()), theme + " altar dropped " + drops);
        }
        helper.succeed();
    }

    private static void appearsOnChunkLoad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos far = helper.absolutePos(BlockPos.ZERO).offset(2048, 40, 2048);
        BlockPos edge = new BlockPos(far.getX() & ~15, far.getY(), far.getZ() & ~15);
        QuarterState garrison = quarter("garrison#0", edge);
        QuarterState palace = quarter("landmark", edge.offset(6, 0, 6));
        KingdomRevivalData.get(level).put(new KingdomRecord("dominion:chunk_load", "dominion", edge,
                BoundingBox.fromCorners(edge, palace.anchorPos()), palace, Map.of("garrison#0", garrison)));
        level.getChunk(edge);
        helper.succeedWhen(() -> {
            for (QuarterState q : List.of(garrison, palace)) {
                helper.assertTrue(level.getBlockEntity(q.anchorPos()) instanceof OathAltarBlockEntity altar && altar.quarterId().equals(q.quarterId()),
                        q.quarterId() + " altar is missing at " + q.anchorPos());
            }
        });
    }

    private static void astrolabePicksDeadTwin(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(BlockPos.ZERO).offset(-4096, 20, -4096);
        QuarterState near = quarter("residential#0", center.offset(20, 0, 0));
        QuarterState away = quarter("residential#3", center.offset(-50, 0, 0));
        Map<String, QuarterState> twins = new LinkedHashMap<>();
        twins.put("residential#3", away);
        twins.put("residential#0", near);
        KingdomRevivalData.get(level).put(new KingdomRecord("celestial:twins", "celestial", center, new BoundingBox(center), quarter("landmark", center), twins));
        EngineRegistry.DistrictEngines residential = EngineRegistry.INSTANCE.get("celestial", "residential");
        List<CompletableFuture<BlockPos>> searches = new ArrayList<>();
        searches.add(DepthAstrolabeItem.resolveQuarterTarget(level, center, residential));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(near.anchorPos().equals(searches.get(0).getNow(null)), "astrolabe should point at the nearer twin"))
                .thenExecute(() -> {
                    near.setRevivalStage(2);
                    searches.add(DepthAstrolabeItem.resolveQuarterTarget(level, center, residential));
                })
                .thenWaitUntil(() -> helper.assertTrue(away.anchorPos().equals(searches.get(1).getNow(null)), "astrolabe should point at the dead twin"))
                .thenSucceed();
    }
}
