package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.KingdomLanternBlock;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.OathAltarBlockEntity;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.Mending;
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
import com.mervyn.vaelith.worldgen.kingdom.CitySettings;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.StructureUtils;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.NbtUtils;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class AltarGameTests {

    private static final String NO_PALETTE = Constants.MOD_ID + ":gametest/no_palette";
    private static final Map<String, String> COURTS = Map.of("dominion", "kingdom/altar_court_dominion", "celestial", "kingdom/altar_court_celestial");
    private static final List<String> INSIDE = List.of(
            "kingdom/sanctuary", "kingdom/archive", "kingdom/palace", "kingdom/landmark_citadel", "kingdom/altar_court_dominion", "kingdom/altar_court_celestial");

    private static final int FRONT = 9;
    private static final int ROSE = 3;
    private static final int TOWER_TOPS = 18;
    private static final List<String> KEEP_A_LIGHT = List.of("palace", "landmark_citadel", "sanctuary", "archive", "portal", "gatehouse", "altar_court_dominion", "altar_court_celestial", "fallen_gatehouse", "cracked_observatory");

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (Rotation rotation : Rotation.values()) {
            for (String template : INSIDE) {
                tests.add(turned("altar_inside_", template, rotation, AltarGameTests::altarInside));
            }
        }
        tests.add(test("every_quarter_has_one_altar_and_engines", FLOOR, 20, AltarGameTests::everyQuarterCovered));
        tests.add(test("kingdom_registers_without_its_chunks", FLOOR, 20, AltarGameTests::registersWithoutChunks));
        tests.add(test("template_altar_is_kept", FLOOR, 20, AltarGameTests::templateAltarKept));
        tests.add(test("altar_appears_on_chunk_load", FLOOR, 100, AltarGameTests::appearsOnChunkLoad));
        tests.add(test("astrolabe_picks_the_dead_twin", FLOOR, 20, AltarGameTests::astrolabePicksDeadTwin));
        tests.add(test("kingdom_keeps_its_theme_once_restored", FLOOR, 20, AltarGameTests::themeOutlivesTheBiome));
        for (String theme : PALETTES) {
            tests.add(test("dead_building_is_dark_" + theme, Constants.MOD_ID + ":kingdom/" + (theme.equals("dominion") ? "palace" : "landmark_citadel"), 20,
                    helper -> deadBuilding(helper, theme)));
            tests.add(test("altar_court_lights_with_its_quarter_" + theme, Constants.MOD_ID + ":" + COURTS.get(theme), 20, helper -> courtLights(helper, theme)));
            tests.add(test("flanks_light_with_their_quarter_" + theme, FLOOR, 200, helper -> flanksLight(helper, theme)));
        }
        for (String theme : PALETTES) {
            tests.add(paletteAltar(theme, "kingdom/palace"));
            tests.add(paletteAltar(theme, COURTS.get(theme)));
        }
        tests.add(paletteAltar("celestial", "kingdom/landmark_citadel"));
        tests.add(test("only_these_keep_a_light", FLOOR, 20, AltarGameTests::onlyTheseKeepALight));
        tests.add(test("quarter_altar_follows_theme", FLOOR, 20, AltarGameTests::quarterAltarFollowsTheme));
        tests.add(test("altars_drop_themselves", FLOOR, 20, AltarGameTests::altarsDropThemselves));
        for (String theme : PALETTES) {
            for (Rotation rotation : Rotation.values()) {
                int z = (PALETTES.indexOf(theme) * 4 + rotation.ordinal()) * 96;
                tests.add(test("guardian_leaves_altar_court_" + theme + "_" + rotation.getSerializedName(), FLOOR, 6000,
                        helper -> guardianLeaves(helper, theme, rotation, z)));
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

    private static List<BlockPos> lights(ServerLevel level, BoundingBox box) {
        return BlockPos.betweenClosedStream(box).filter(pos -> {
            Block block = level.getBlockState(pos).getBlock();
            return block instanceof LampBlock || block instanceof KingdomLanternBlock || block instanceof BrazierBlock;
        }).map(BlockPos::immutable).toList();
    }

    private static Set<BlockPos> burning(ServerLevel level, KingdomBuildingPiece piece) {
        return lights(level, piece.getBoundingBox()).stream().filter(pos -> level.getBlockState(pos).getLightEmission() > 0).map(pos -> pos.subtract(piece.templatePosition())).collect(Collectors.toSet());
    }

    private static Set<BlockPos> staysLit(ServerLevel level, String template) {
        return level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).getOptional(id("lights_out/" + template)).stream().flatMap(AltarGameTests::staysLit).collect(Collectors.toSet());
    }

    private static Stream<BlockPos> staysLit(StructureProcessorList list) {
        return list.list().stream().filter(LightsOutProcessor.class::isInstance).flatMap(processor -> ((LightsOutProcessor) processor).staysLit().stream());
    }

    private static void bringBack(ServerLevel level, QuarterState quarter) {
        quarter.chunks().forEach(chunk -> KingdomRevival.applyQuarterPass(level, level.getChunk(chunk.x, chunk.z), quarter, false));
    }

    private static void courtLights(GameTestHelper helper, String theme) {
        ServerLevel level = helper.getLevel();
        String template = COURTS.get(theme);
        KingdomBuildingPiece court = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template),
                helper.absolutePos(new BlockPos(0, 1, 0)), Rotation.NONE, Constants.MOD_ID + ":palette/" + theme, "residential#0");
        GameTestKit.draw(level, court);
        List<BlockPos> lights = lights(level, court.getBoundingBox());
        long bowls = lights.stream().filter(pos -> level.getBlockState(pos).getBlock() instanceof BrazierBlock).count();
        boolean dominion = theme.equals("dominion");
        helper.assertTrue(lights.size() - bowls == 5 && bowls == (dominion ? 0 : 2), lights.size() + " lights, " + bowls + " of them bowls");
        helper.assertTrue(burning(level, court).equals(staysLit(level, template)), "starts with light at " + burning(level, court) + ", wanted " + staysLit(level, template));
        Block lantern = (dominion ? VaelithBlocks.ANCIENT_METAL_LANTERN : VaelithBlocks.PALE_STONE_LANTERN).get();
        helper.assertTrue(lights.stream().map(level::getBlockState).allMatch(state -> state.getBlock() instanceof BrazierBlock ? state.is(VaelithBlocks.PALE_STONE_BRAZIER.get()) : state.is(lantern)),
                "burns " + lights.stream().map(level::getBlockState).toList());
        QuarterState quarter = new QuarterState("residential#0", "residential", court.altarPos(), List.of(court.getBoundingBox()), court.deadLights());
        bringBack(level, quarter);
        lights.forEach(pos -> helper.assertTrue(level.getBlockState(pos).getValue(BlockStateProperties.LIT), theme + " still has " + level.getBlockState(pos) + " after its altar was won"));
        helper.succeed();
    }

    private static void flanksLight(GameTestHelper helper, String theme) {
        ServerLevel level = helper.getLevel();
        FolkTheme.Upkeep upkeep = FolkTheme.Loader.INSTANCE.get(theme).works().orElseThrow();
        helper.assertTrue(upkeep.flanks().size() == 5, upkeep.flanks().size() + " homes have flanks");
        int plot = 0;
        for (ResourceLocation home : upkeep.flanks().keySet().stream().sorted().toList()) {
            for (Rotation rotation : Rotation.values()) {
                BlockPos corner = helper.absolutePos(BlockPos.ZERO).offset(-8192, 30, (PALETTES.indexOf(theme) * 20 + plot++) * 32);
                BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), home, rotation, corner.getX(), corner.getY(), corner.getZ());
                KingdomBuildingPiece fresh = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), home, pos, rotation, Constants.MOD_ID + ":palette/" + theme, "residential#0", upkeep.flanks().get(home).keySet());
                StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
                KingdomBuildingPiece piece = new KingdomBuildingPiece(context, fresh.createTag(context));
                String name = home + " " + rotation;
                helper.assertTrue(piece.flanks().equals(fresh.flanks()), name + " lost its flanks in a save");
                GameTestKit.draw(level, piece);
                List<BlockPos> lights = lights(level, piece.getBoundingBox());
                helper.assertTrue(!lights.isEmpty() && lights.containsAll(piece.deadLights()), name + " has no light at " + piece.deadLights().stream().filter(light -> !lights.contains(light)).toList());
                helper.assertTrue(burning(level, piece).isEmpty(), name + " burns in the dead city at " + burning(level, piece));
                upkeep.flanks().get(home).values().stream().flatMap(List::stream).forEach(fixture -> helper.assertTrue(
                        level.getBlockState(piece.toWorld(fixture.pos())).isAir() == NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block()).isAir(),
                        name + " has " + level.getBlockState(piece.toWorld(fixture.pos())) + " at " + fixture.pos()));
                bringBack(level, new QuarterState("residential#0", "residential", corner, List.of(piece.getBoundingBox()), piece.deadLights()));
                lights.forEach(light -> helper.assertTrue(level.getBlockState(light).getValue(BlockStateProperties.LIT), name + " stays dark at " + light.subtract(corner)));
                Mending mending = new Mending(piece, upkeep);
                while (!mending.isDone(1, 1)) {
                    mending.clean(level, 1, 1);
                }
                helper.assertTrue(BlockPos.betweenClosedStream(piece.getBoundingBox()).noneMatch(spot -> level.getBlockState(spot).is(Mending.WEATHERED)), name + " is still weathered");
            }
        }
        helper.succeed();
    }
    private static void deadBuilding(GameTestHelper helper, String theme) {
        ServerLevel level = helper.getLevel();
        String template = theme.equals("dominion") ? "kingdom/palace" : "kingdom/landmark_citadel";
        KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template),
                helper.absolutePos(new BlockPos(0, 1, 0)), Rotation.NONE, Constants.MOD_ID + ":palette/" + theme, "palace#0");
        GameTestKit.draw(level, piece);
        BoundingBox box = piece.getBoundingBox();
        List<BlockPos> lights = lights(level, box);
        helper.assertTrue(lights.size() > 90, template + " only has " + lights.size() + " lights");
        Set<BlockPos> staysLit = staysLit(level, template);
        Set<BlockPos> burning = burning(level, piece);
        helper.assertTrue(burning.equals(staysLit), template + " starts with light at " + burning + ", wanted " + staysLit);
        Predicate<BlockPos> behindTheFront = pos -> pos.getY() <= TOWER_TOPS && (pos.getZ() < box.getZSpan() - FRONT || Math.abs(pos.getX() - box.getXSpan() / 2) > ROSE);
        long inside = lights.stream().map(pos -> pos.subtract(piece.templatePosition())).filter(behindTheFront).count();
        long stillBurning = burning.stream().filter(behindTheFront).count();
        helper.assertTrue(stillBurning * 6 < inside, template + " keeps " + stillBurning + " of " + inside + " lights behind its front, that isn't dead");
        QuarterState palace = new QuarterState("palace#0", "palace", piece.altarPos(), List.of(box));
        bringBack(level, palace);
        for (BlockPos pos : lights) {
            helper.assertTrue(level.getBlockState(pos).getLightEmission() > 0, template + " has " + level.getBlockState(pos) + " after its quarter came back");
        }
        helper.succeed();
    }

    private static void onlyTheseKeepALight(GameTestHelper helper) {
        Set<ResourceLocation> lists = helper.getLevel().registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).entrySet().stream()
                .filter(entry -> entry.getKey().location().getPath().startsWith("lights_out/") && staysLit(entry.getValue()).findAny().isPresent())
                .map(entry -> entry.getKey().location())
                .collect(Collectors.toSet());
        helper.assertTrue(lists.equals(KEEP_A_LIGHT.stream().map(name -> id("lights_out/kingdom/" + name)).collect(Collectors.toSet())), "lights stay on in " + lists);
        helper.succeed();
    }

    private static void guardianLeaves(GameTestHelper helper, String theme, Rotation rotation, int z) {
        String template = COURTS.get(theme);
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(BlockPos.ZERO).offset(-6144, 30, 6144 + z);
        KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), id(template),
                origin, rotation, Constants.MOD_ID + ":palette/" + theme, "gametest#0");
        BlockPos altar = piece.altarPos();
        Direction front = rotation.rotate(Direction.SOUTH);
        BoundingBox plot = piece.getBoundingBox().inflatedBy(10);
        List<ChunkPos> chunks = ChunkPos.rangeClosed(new ChunkPos(new BlockPos(plot.minX(), 0, plot.minZ())),
                new ChunkPos(new BlockPos(plot.maxX(), 0, plot.maxZ()))).toList();
        chunks.forEach(chunk -> level.setChunkForced(chunk.x, chunk.z, true));
        for (BlockPos pos : BlockPos.betweenClosed(plot.minX(), piece.level() - 1, plot.minZ(), plot.maxX(), piece.level() - 1, plot.maxZ())) {
            level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        GameTestKit.draw(level, piece);
        level.setBlock(altar, VaelithBlocks.OATH_ALTAR.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        BronzeSentinel sentinel = VaelithEntities.BRONZE_SENTINEL.get().create(level, null, altar.above(), MobSpawnType.EVENT, true, false);
        sentinel.setPersistenceRequired();
        level.addFreshEntity(sentinel);
        Vec3 goal = Vec3.atBottomCenterOf(altar.relative(front, 8).atY(piece.level()));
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

    private static void everyQuarterCovered(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String theme : PALETTES) {
            KingdomStructure kingdom = GameTestKit.kingdom(level, theme);
            helper.assertTrue(INSIDE.contains(kingdom.landmark().getPath()), kingdom.landmark() + " has no altar test");
            helper.assertTrue(altarsIn(level, kingdom.landmark()) == 1, kingdom.landmark() + " has " + altarsIn(level, kingdom.landmark()) + " altars");
            helper.assertTrue(EngineRegistry.INSTANCE.get(theme, "palace") != null, theme + " palace has no engines");
            ResourceLocation court = kingdom.city().altarCourt();
            helper.assertTrue(court.equals(id(COURTS.get(theme))) && altarsIn(level, court) == 1, theme + " has " + altarsIn(level, court) + " altars in its court " + court);
            for (CitySettings.DistrictEntry district : kingdom.districts()) {
                helper.assertTrue(EngineRegistry.INSTANCE.get(theme, district.name()) != null, theme + " " + district.name() + " has no engines");
                district.hero().ifPresent(hero -> helper.assertTrue(INSIDE.contains(hero.template().getPath()) && altarsIn(level, hero.template()) == 1, hero.template() + " has no altar test, or not one altar"));
                for (CitySettings.BuildingEntry b : Stream.concat(district.anchors().stream(), kingdom.city().homes(district).stream()).toList()) {
                    helper.assertTrue(altarsIn(level, b.template()) == 0, b.template() + " gives its quarter a second altar");
                }
            }
        }
        helper.succeed();
    }

    private static int altarsIn(ServerLevel level, ResourceLocation template) {
        return level.getStructureManager().getOrCreate(template).filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), VaelithBlocks.OATH_ALTAR.get()).size();
    }

    private static void themeOutlivesTheBiome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String theme : PALETTES) {
            BlockPos c = helper.absolutePos(BlockPos.ZERO).offset(-12288, 20, 4096 + PALETTES.indexOf(theme) * 512);
            KingdomCavernPiece cavern = GameTestKit.cavern(level, theme, c, 40, 40);
            helper.assertTrue(cavern.biome().equals(id(theme + "_kingdom")), theme + " city lies in " + cavern.biome());
            List<StructurePiece> pieces = List.of(cavern,
                    building(level, GameTestKit.kingdom(level, theme).landmark().getPath(), c, Rotation.NONE, "landmark"),
                    building(level, COURTS.get(theme), c.offset(50, 0, 0), Rotation.NONE, "residential#0"));
            LevelChunk chunk = level.getChunkAt(c);
            BlockPos middle = chunk.getPos().getMiddleBlockPosition(c.getY());
            chunk.fillBiomesFromNoise((x, y, z, sampler) -> level.registryAccess().registryOrThrow(Registries.BIOME)
                    .getHolderOrThrow(ResourceKey.create(Registries.BIOME, id(theme + "_kingdom"))), level.getChunkSource().randomState().sampler());
            KingdomRecord record = KingdomRevival.registerFromStructureStart(level, start(level, theme, c, pieces));
            helper.assertTrue(record != null && record.theme().equals(theme), theme + " city isn't registered as one");
            KingdomRevival.applyBiomeSwap(level, chunk, record);
            helper.assertTrue(level.getBiome(middle).is(id(theme + "_kingdom_restored")), "the biome is still " + level.getBiome(middle));
            StructureStart loaded = start(level, theme, c.offset(16, 0, 0), pieces);
            KingdomRecord again = KingdomRevival.registerFromStructureStart(level, loaded);
            helper.assertTrue(again != null && again != record && again.theme().equals(theme), "the theme went with the biome in the restored " + theme + " city");
            helper.assertTrue(FolkTheme.Loader.INSTANCE.get(again.theme()) != null, "no folk for " + again.theme());
        }
        helper.succeed();
    }

    private static StructureStart start(ServerLevel level, String theme, BlockPos at, List<StructurePiece> pieces) {
        var structure = level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, id(theme + "_kingdom")));
        ChunkPos chunk = new ChunkPos(at);
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        return StructureStart.loadStaticStart(context, new StructureStart(structure, chunk, 0, new PiecesContainer(pieces)).createTag(context, chunk), level.getSeed());
    }
    private static void registersWithoutChunks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos c = helper.absolutePos(BlockPos.ZERO).offset(4096, 20, 4096);
        KingdomBuildingPiece palace = building(level, "kingdom/palace", c, Rotation.CLOCKWISE_90, "landmark");
        KingdomBuildingPiece sanctuary = building(level, "kingdom/sanctuary", c.offset(60, 0, 0), Rotation.CLOCKWISE_180, "necropolis#0");
        KingdomBuildingPiece west = building(level, COURTS.get("dominion"), c.offset(-60, 0, 0), Rotation.NONE, "residential#1");
        KingdomBuildingPiece south = building(level, COURTS.get("dominion"), c.offset(0, 0, 80), Rotation.CLOCKWISE_180, "residential#3");
        Rect floor = new Rect(-8, -8, 8, 8);
        KingdomGround ground = new KingdomGround.Draft(floor).paint(floor, KingdomGround.Kind.PLAZA, 0, KingdomGround.LANDMARK).build();
        List<StructurePiece> pieces = List.of(
                GameTestKit.cavern(level, "dominion", c, 100, 90),
                GameTestKit.ground(level, "dominion", c, ground, KingdomGround.LANDMARK, "landmark",
                        GameTestKit.lamps(new Lamp(new Point(5, 0), 0, true), new Lamp(new Point(3, -4), 0, false))),
                palace, sanctuary, west,
                building(level, "kingdom/home_gabled", c.offset(-60, 0, 20), Rotation.NONE, "residential#1"),
                building(level, "kingdom/mausoleum", c.offset(60, 0, 40), Rotation.NONE, "necropolis#0"),
                south);
        StructureStart start = start(level, "dominion", c, pieces);
        List<BlockPos> dead = pieces.get(1) instanceof Mendable part ? part.deadLights() : List.of();

        KingdomRecord record = KingdomRevival.registerFromStructureStart(level, start);
        helper.assertTrue(record != null, "the kingdom isn't registered");
        helper.assertTrue(record.quarters().keySet().equals(Set.of("necropolis#0", "residential#1", "residential#3")), "quarters are " + record.quarters().keySet());
        assertAnchor(helper, record, "landmark", palace.altarPos());
        assertAnchor(helper, record, "necropolis#0", sanctuary.altarPos());
        assertAnchor(helper, record, "residential#1", west.templatePosition().offset(5, 1, 5));
        assertAnchor(helper, record, "residential#3", south.templatePosition().offset(-5, 1, -5));
        helper.assertTrue(record.quarter("necropolis#0").pieceBounds().size() == 2, "necropolis lost a building");
        int lantern = GameTestKit.kingdom(level, "dominion").lamp().stream().mapToInt(lamp -> lamp.pos().getY()).max().orElseThrow();
        helper.assertTrue(dead.equals(List.of(c.offset(3, lantern, -4))), "the plaza has dead lamps at " + dead);
        helper.assertTrue(record.palace().deadLights().equals(dead) && record.palace().pieceBounds().size() == 1, "the palace has lamps at " + record.palace().deadLights() + ", boxes " + record.palace().pieceBounds());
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
        GameTestKit.draw(level, piece);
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

    private static void quarterAltarFollowsTheme(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (String theme : PALETTES) {
            BlockPos pos = new BlockPos(theme.equals("celestial") ? 5 : 2, 2, 2);
            QuarterState outer = quarter("residential#0", helper.absolutePos(pos));
            KingdomRecord record = new KingdomRecord(theme + ":quarter_altar", theme, outer.anchorPos(), new BoundingBox(outer.anchorPos()),
                    quarter("landmark", helper.absolutePos(new BlockPos(2, 2, 5))), Map.of("residential#0", outer));
            KingdomRevival.ensureAltar(level, record, outer);
            helper.assertBlockPresent(themeAltar(theme), pos);
            OathAltarBlockEntity altar = helper.getBlockEntity(pos);
            helper.assertTrue(altar.kingdomId().equals(record.kingdomId()) && altar.quarterId().equals("residential#0"), theme + " quarter altar isn't bound");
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
