package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.entity.BronzeSentinel;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithCreativeTabs;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.worldgen.LightsOutProcessor;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomFixturePiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.TEMPLATES;
import static com.mervyn.vaelith.gametest.GameTestKit.place;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class TemplateGameTests {

    private static final String ROOM_TO_TURN = Constants.MOD_ID + ":outpost/tier1_subterranean_outpost";
    private static final String ROOM_FOR_A_HOME = Constants.MOD_ID + ":kingdom/palace";
    private static final BlockPos ARCHIVE_ALTAR = new BlockPos(12, 2, 15);
    private static final Map<String, List<String>> STALLS = Map.of("dominion", List.of("provisioner", "chandler", "stonecutter"),
            "celestial", List.of("glassblower", "mason", "gardener"));
    private static final List<Altar> ALTARS = List.of(
            new Altar("kingdom/sanctuary", new BlockPos(13, 2, 16), false),
            new Altar("kingdom/archive", ARCHIVE_ALTAR, false),
            new Altar("kingdom/altar_court_dominion", new BlockPos(5, 2, 5), false),
            new Altar("kingdom/altar_court_celestial", new BlockPos(5, 2, 5), false),
            new Altar("kingdom/palace", new BlockPos(17, 2, 17), true),
            new Altar("kingdom/landmark_citadel", new BlockPos(17, 4, 10), true)
    );
    private static final List<Window> CITADEL_WINDOWS = List.of(
            new Window(new BlockPos(15, 14, 28), new BlockPos(19, 18, 28), Direction.NORTH, 13),
            new Window(new BlockPos(16, 19, 6), new BlockPos(18, 21, 6), Direction.SOUTH, 5),
            new Window(new BlockPos(5, 19, 31), new BlockPos(7, 21, 31), Direction.NORTH, 6),
            new Window(new BlockPos(6, 13, 31), new BlockPos(6, 15, 31), Direction.NORTH, 3)
    );

    private static final List<Placed> FIXTURES = List.of(
            new Placed("altar_court_dominion", "dominion"),
            new Placed("altar_court_celestial", "celestial"),
            new Placed("gatehouse", "dominion"),
            new Placed("wall_tower", "dominion"),
            new Placed("portal", "dominion"),
            new Placed("portal", "celestial"),
            new Placed("street_arch", "dominion"),
            new Placed("street_arch_narrow", "dominion"),
            new Placed("arcade_bay", "celestial"),
            new Placed("landing", "celestial"),
            new Placed("landing_dead", "celestial"),
            new Placed("market_fountain", "dominion")
    );

    private static final List<Placed> RUINS = List.of(
            new Placed("fallen_gatehouse", "dominion"),
            new Placed("cracked_observatory", "celestial")
    );

    private record Placed(String template, String palette) {

        ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom/" + template);
        }
    }

    private record Altar(String template, BlockPos pos, boolean sealed) {
    }

    private record Window(BlockPos from, BlockPos to, Direction behind, int panes) {
    }

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (String template : TEMPLATES) {
            for (String palette : PALETTES) {
                tests.add(test("palette_" + palette + "_" + template.replace('/', '_'), Constants.MOD_ID + ":" + template, 20,
                        helper -> noPlaceholdersLeft(helper, template, palette)));
            }
        }
        for (Placed placed : FIXTURES) {
            String name = placed.template() + "_" + placed.palette();
            tests.add(test("palette_" + name, placed.id().toString(), 20, helper -> noPlaceholdersLeft(helper, placed.id().getPath(), placed.palette())));
            for (Rotation rotation : Rotation.values()) {
                String turned = name + "_" + rotation.getSerializedName();
                String room = rotation == Rotation.NONE || rotation == Rotation.CLOCKWISE_180 ? placed.id().toString() : ROOM_TO_TURN;
                tests.add(test("fixture_in_any_chunk_order_" + turned, room, 20, helper -> fixtureInAnyChunkOrder(helper, placed, rotation)));
                tests.add(test("fixture_lights_" + turned, room, 20, helper -> fixtureLights(helper, placed, rotation)));
                tests.add(test("fixture_survives_a_save_" + turned, room, 20, helper -> fixtureSurvivesASave(helper, placed, rotation)));
            }
        }
        for (Placed ruin : RUINS) {
            tests.add(test("palette_" + ruin.template() + "_" + ruin.palette(), ruin.id().toString(), 20, helper -> noPlaceholdersLeft(helper, ruin.id().getPath(), ruin.palette())));
            tests.add(test("lights_out_names_lamps_" + ruin.template(), ruin.id().toString(), 20, helper -> lightsOutNamesLamps(helper, ruin)));
        }
        for (String city : PALETTES) {
            for (Rotation rotation : Rotation.values()) {
                String name = city + "_" + rotation.getSerializedName();
                tests.add(test("torn_homes_in_any_chunk_order_" + name, ROOM_FOR_A_HOME, 200, helper -> eachTorn(helper, city, rotation, piece -> tornInAnyChunkOrder(helper, piece))));
                tests.add(test("torn_homes_survive_a_save_" + name, ROOM_FOR_A_HOME, 200, helper -> eachTorn(helper, city, rotation, piece -> tornSurvivesASave(helper, piece))));
            }
        }
        for (Altar altar : ALTARS) {
            for (String palette : PALETTES) {
                tests.add(test("oath_altar_" + palette + "_" + altar.template().replace('/', '_'), Constants.MOD_ID + ":" + altar.template(), 20,
                        helper -> altarInPlace(helper, altar, palette)));
            }
        }
        STALLS.forEach((city, stalls) -> stalls.forEach(stall -> {
            for (Rotation rotation : Rotation.values()) {
                tests.add(test("stall_holds_together_" + stall + "_" + rotation.getSerializedName(), FLOOR, 300, helper -> stallHoldsTogether(helper, stall, city, rotation)));
            }
        }));
        tests.add(test("citadel_chests_clear_the_dais", Constants.MOD_ID + ":kingdom/landmark_citadel", 20, TemplateGameTests::citadelChestsClearTheDais));
        tests.add(test("citadel_windows_have_lamps", Constants.MOD_ID + ":kingdom/landmark_citadel", 20, TemplateGameTests::citadelWindowsHaveLamps));
        tests.add(test("archive_sentinel_leaves_altar", Constants.MOD_ID + ":kingdom/archive", 200, TemplateGameTests::archiveSentinelLeavesAltar));
        tests.add(test("creative_tab_hides_placeholders", FLOOR, 20, TemplateGameTests::creativeTabHidesPlaceholders));
        return tests;
    }

    private static KingdomFixturePiece fixture(GameTestHelper helper, Placed placed, Rotation rotation, boolean lit) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(0, 1, 0));
        BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), placed.id(), rotation, corner.getX(), corner.getY(), corner.getZ());
        return new KingdomFixturePiece(level.getStructureManager(), level.registryAccess(), placed.id(), pos, rotation, Constants.MOD_ID + ":palette/" + placed.palette(), "test#0", lit);
    }

    private static void clear(ServerLevel level, BoundingBox box) {
        BlockPos.betweenClosedStream(box).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
    }

    private static void draw(ServerLevel level, StructurePiece piece, BoundingBox box) {
        BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
    }

    private static Map<BlockPos, BlockState> states(ServerLevel level, BoundingBox box) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos.betweenClosedStream(box).filter(pos -> !level.getBlockState(pos).isAir()).forEach(pos -> states.put(pos.immutable(), level.getBlockState(pos)));
        return states;
    }

    private static void fixtureInAnyChunkOrder(GameTestHelper helper, Placed placed, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        KingdomFixturePiece piece = fixture(helper, placed, rotation, false);
        BoundingBox box = piece.getBoundingBox();
        BlockPos middle = box.getXSpan() > 1 ? new BlockPos(box.minX() + box.getXSpan() / 2, box.minY(), box.minZ()) : new BlockPos(box.minX(), box.minY(), box.minZ() + box.getZSpan() / 2);
        BoundingBox east = new BoundingBox(middle.getX(), middle.getY(), middle.getZ(), box.maxX(), box.maxY(), box.maxZ());
        BoundingBox west = box.getXSpan() > 1
                ? new BoundingBox(box.minX(), box.minY(), box.minZ(), middle.getX() - 1, box.maxY(), box.maxZ())
                : new BoundingBox(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), middle.getZ() - 1);
        clear(level, box);
        draw(level, piece, west);
        helper.assertTrue(states(level, east).isEmpty(), "drew " + states(level, east).size() + " blocks outside its chunk");
        draw(level, piece, east);
        Map<BlockPos, BlockState> westFirst = states(level, box);
        clear(level, box);
        draw(level, piece, east);
        draw(level, piece, west);
        Map<BlockPos, BlockState> eastFirst = states(level, box);
        helper.assertTrue(!westFirst.isEmpty() && westFirst.equals(eastFirst), "the order of the chunks changes the blocks");
        Set<Block> walls = Set.of(VaelithBlocks.PLACEHOLDER_WALL.get());
        piece.placeholders(walls).keySet().forEach(pos -> helper.assertTrue(westFirst.containsKey(pos), "no wall at " + pos.toShortString()));
        helper.succeed();
    }

    private static void fixtureSurvivesASave(GameTestHelper helper, Placed placed, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        for (boolean lit : new boolean[]{false, true}) {
            KingdomFixturePiece piece = fixture(helper, placed, rotation, lit);
            CompoundTag saved = piece.createTag(context);
            KingdomFixturePiece loaded = (KingdomFixturePiece) piece.getType().load(context, saved);
            helper.assertTrue(loaded.createTag(context).equals(saved), "the piece changed in a save");
            helper.assertTrue(loaded.deadLights().equals(piece.deadLights()) && loaded.dryBasins().equals(piece.dryBasins()), "the lights or the water moved in a save");
            BoundingBox box = piece.getBoundingBox();
            clear(level, box);
            draw(level, piece, box);
            Map<BlockPos, BlockState> before = states(level, box);
            clear(level, box);
            draw(level, loaded, box);
            helper.assertTrue(!before.isEmpty() && before.equals(states(level, box)), "the piece looks different after a save");
        }
        helper.succeed();
    }

    private static void eachTorn(GameTestHelper helper, String city, Rotation rotation, Consumer<KingdomBuildingPiece> body) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(1, 1, 1));
        WorksGameTests.allTorn(helper, city, city).forEach(torn -> {
            BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), torn.home(), rotation, corner.getX(), corner.getY(), corner.getZ());
            KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), torn.home(), pos, rotation, Constants.MOD_ID + ":palette/" + city, "test#0", EnumSet.allOf(Side.class), torn.outfits(), torn.wounds());
            body.accept(piece);
            clear(level, room(piece));
        });
        helper.succeed();
    }

    private static BoundingBox room(KingdomBuildingPiece piece) {
        BoundingBox box = piece.getBoundingBox();
        return BoundingBox.encapsulatingBoxes(List.of(box, BoundingBox.encapsulatingPositions(piece.gaps().keySet()).orElse(box))).orElseThrow();
    }

    private static Map<BlockPos, BlockState> drawn(ServerLevel level, StructurePiece piece, List<BoundingBox> order) {
        BoundingBox whole = BoundingBox.encapsulatingBoxes(order).orElseThrow();
        clear(level, whole);
        order.forEach(box -> draw(level, piece, box));
        return states(level, whole);
    }

    private static void tornInAnyChunkOrder(GameTestHelper helper, KingdomBuildingPiece piece) {
        BoundingBox box = room(piece);
        BlockPos middle = box.getCenter();
        BoundingBox northWest = new BoundingBox(box.minX(), box.minY(), box.minZ(), middle.getX(), box.maxY(), middle.getZ());
        BoundingBox northEast = new BoundingBox(middle.getX() + 1, box.minY(), box.minZ(), box.maxX(), box.maxY(), middle.getZ());
        BoundingBox southWest = new BoundingBox(box.minX(), box.minY(), middle.getZ() + 1, middle.getX(), box.maxY(), box.maxZ());
        BoundingBox southEast = new BoundingBox(middle.getX() + 1, box.minY(), middle.getZ() + 1, box.maxX(), box.maxY(), box.maxZ());
        Map<BlockPos, BlockState> first = drawn(helper.getLevel(), piece, List.of(northWest, northEast, southWest, southEast));
        for (List<BoundingBox> order : List.of(List.of(southEast, southWest, northEast, northWest), List.of(southWest, northEast, northWest, southEast))) {
            Map<BlockPos, BlockState> other = drawn(helper.getLevel(), piece, order);
            BlockPos.betweenClosedStream(box).forEach(pos -> helper.assertTrue(first.get(pos) == other.get(pos),
                    piece.wounds() + " " + piece.getRotation() + " has " + first.get(pos) + " or " + other.get(pos) + " at " + pos.subtract(piece.templatePosition())));
        }
        piece.gaps().forEach((pos, gap) -> helper.assertTrue(first.getOrDefault(pos, Blocks.AIR.defaultBlockState()).is(gap.left().getBlock()),
                piece.wounds() + " " + piece.getRotation() + " has " + first.get(pos) + ", wanted " + gap.left()));
    }

    private static void tornSurvivesASave(GameTestHelper helper, KingdomBuildingPiece piece) {
        ServerLevel level = helper.getLevel();
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = piece.createTag(context);
        KingdomBuildingPiece loaded = (KingdomBuildingPiece) piece.getType().load(context, saved);
        List<BoundingBox> whole = List.of(room(piece));
        helper.assertTrue(loaded.createTag(context).equals(saved) && loaded.gaps().equals(piece.gaps()), piece.wounds() + " changed in a save");
        helper.assertTrue(drawn(level, piece, whole).equals(drawn(level, loaded, whole)), piece.wounds() + " looks different after a save");

        CompoundTag old = saved.copy();
        old.remove("Wounds");
        KingdomBuildingPiece unhurt = (KingdomBuildingPiece) piece.getType().load(context, old);
        helper.assertTrue(unhurt.wounds().isEmpty() && unhurt.gaps().isEmpty(), "an old save came back with " + unhurt.wounds());
        Map<BlockPos, BlockState> before = drawn(level, unhurt, whole);
        piece.gaps().forEach((pos, gap) -> helper.assertTrue(!gap.left().isAir() || gap.placeholder().isAir() || before.containsKey(pos), "an old save is torn at " + pos.subtract(piece.templatePosition())));

        old.putString("Wound", piece.wounds().getFirst().toString());
        KingdomBuildingPiece hurt = (KingdomBuildingPiece) piece.getType().load(context, old);
        helper.assertTrue(hurt.wounds().equals(piece.wounds().subList(0, 1)) && !hurt.gaps().isEmpty(), "an old save lost its wound, " + hurt.wounds());
    }

    private static void fixtureLights(GameTestHelper helper, Placed placed, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        for (boolean lit : new boolean[]{false, true}) {
            KingdomFixturePiece piece = fixture(helper, placed, rotation, lit);
            clear(level, piece.getBoundingBox());
            draw(level, piece, piece.getBoundingBox());
            Set<BlockPos> dark = states(level, piece.getBoundingBox()).entrySet().stream()
                    .filter(at -> at.getValue().hasProperty(LampBlock.LIT) && !(at.getValue().getBlock() instanceof OathAltarBlock) && !at.getValue().getValue(LampBlock.LIT))
                    .map(Map.Entry::getKey).collect(Collectors.toSet());
            helper.assertTrue(dark.equals(Set.copyOf(piece.deadLights())), dark.size() + " dark lights, but the piece names " + piece.deadLights().size());
            helper.assertTrue(!lit || dark.isEmpty(), dark.size() + " dark lights in a lit piece");
        }
        helper.succeed();
    }

    private static void stallHoldsTogether(GameTestHelper helper, String stall, String city, Rotation rotation) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "kingdom/stall_" + stall);
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(1, 2, 1));
        BoundingBox box = BoundingBox.fromCorners(corner, corner.offset(4, 4, 4));
        KingdomBuildingPiece.put(level, id, box, rotation, Constants.MOD_ID + ":palette/" + city);
        int written = level.getStructureManager().getOrCreate(id).save(new CompoundTag()).getList("blocks", Tag.TAG_COMPOUND).size();
        Map<BlockPos, BlockState> before = new HashMap<>();
        BlockPos.betweenClosedStream(box).filter(pos -> !level.getBlockState(pos).isAir() && !level.getBlockState(pos).is(Blocks.BARRIER)).forEach(pos -> before.put(pos.immutable(), level.getBlockState(pos)));
        helper.assertTrue(written > 40 && before.size() == written, before.size() + " blocks placed of " + written);
        BlockPos middle = corner.offset(2, 0, 2);
        BlockPos front = middle.relative(rotation.rotate(Direction.SOUTH), 4);
        int bright = (city.equals("celestial") ? VaelithBlocks.PALE_STONE_LANTERN : VaelithBlocks.ANCIENT_METAL_LANTERN).get().defaultBlockState().getLightEmission() - middle.distManhattan(front) - 1;
        helper.startSequence().thenIdle(200).thenExecute(() -> {
            before.forEach((pos, state) -> helper.assertTrue(level.getBlockState(pos) == state, state + " turned into " + level.getBlockState(pos)));
            helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, AABB.of(box).inflate(2)).isEmpty(), "something fell off");
        }).thenExecute(() -> {
            lightUp(level, middle);
            lightUp(level, front);
            int light = level.getBrightness(LightLayer.BLOCK, front);
            helper.assertTrue(light >= bright, "light in front is " + light + " of " + bright);
        }).thenSucceed();
    }

    static void lightUp(ServerLevel level, BlockPos pos) {
        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        CompletableFuture<?> done = light.waitForPendingTasks(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        while (!done.isDone()) {
            light.tryScheduleUpdate();
            Thread.yield();
        }
    }

    private static void noPlaceholdersLeft(GameTestHelper helper, String template, String palette) {
        place(helper, template, palette);
        List<String> left = new ArrayList<>();
        helper.forEveryBlockInStructure(pos -> {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(helper.getBlockState(pos).getBlock());
            if (id.getNamespace().equals(Constants.MOD_ID) && id.getPath().startsWith("placeholder_")) {
                left.add(id.getPath() + " at " + pos.toShortString());
            }
        });
        helper.assertTrue(left.isEmpty(), palette + " left " + left.size() + " placeholders in " + template + ": " + left.stream().limit(5).toList());
        helper.succeed();
    }

    private static void lightsOutNamesLamps(GameTestHelper helper, Placed placed) {
        List<BlockPos> burning = helper.getLevel().registryAccess().registryOrThrow(Registries.PROCESSOR_LIST).get(placed.id().withPrefix("lights_out/")).list().stream()
                .filter(LightsOutProcessor.class::isInstance).flatMap(out -> ((LightsOutProcessor) out).staysLit().stream()).toList();
        helper.assertTrue(!burning.isEmpty() && burning.stream().allMatch(pos -> helper.getBlockState(pos.above()).hasProperty(LampBlock.LIT)), "no lamps at " + burning);
        helper.succeed();
    }

    private static void altarInPlace(GameTestHelper helper, Altar altar, String palette) {
        place(helper, altar.template(), palette);
        helper.assertBlockPresent((palette.equals("celestial") ? VaelithBlocks.CELESTIAL_OATH_ALTAR : VaelithBlocks.OATH_ALTAR).get(), altar.pos());
        helper.assertBlockProperty(altar.pos(), OathAltarBlock.LIT, false);
        helper.assertBlockProperty(altar.pos(), OathAltarBlock.SEALED, altar.sealed());
        helper.succeed();
    }

    private static void citadelChestsClearTheDais(GameTestHelper helper) {
        place(helper, "kingdom/landmark_citadel", "celestial");
        helper.assertBlockPresent(Blocks.CHEST, new BlockPos(12, 2, 9));
        helper.assertBlockPresent(Blocks.CHEST, new BlockPos(22, 2, 9));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(13, 2, 9));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(21, 2, 9));
        helper.succeed();
    }

    private static void citadelWindowsHaveLamps(GameTestHelper helper) {
        place(helper, "kingdom/landmark_citadel", "celestial");
        for (Window window : CITADEL_WINDOWS) {
            int panes = 0;
            for (BlockPos pos : BlockPos.betweenClosed(window.from(), window.to())) {
                if (helper.getBlockState(pos).getBlock() instanceof StainedGlassPaneBlock) {
                    BlockState behind = helper.getBlockState(pos.relative(window.behind()));
                    helper.assertTrue(behind.getLightEmission() > 0, behind + " behind the pane at " + pos.toShortString());
                    panes++;
                }
            }
            helper.assertTrue(panes == window.panes(), panes + " panes in the window at " + window.from().toShortString() + ", not " + window.panes());
        }
        helper.succeed();
    }

    private static void archiveSentinelLeavesAltar(GameTestHelper helper) {
        place(helper, "kingdom/archive", "dominion");
        BronzeSentinel sentinel = helper.spawnWithNoFreeWill(VaelithEntities.BRONZE_SENTINEL.get(), Vec3.atBottomCenterOf(ARCHIVE_ALTAR.above()));
        Vec3 goal = helper.absoluteVec(Vec3.atBottomCenterOf(new BlockPos(12, 2, 20)));
        helper.onEachTick(() -> {
            if (helper.getTick() % 20 == 0) {
                sentinel.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.0);
            }
        });
        helper.succeedWhen(() -> helper.assertTrue(sentinel.onGround() && Math.abs(sentinel.getY() - goal.y) < 0.01 && sentinel.distanceToSqr(goal) < 4,
                "sentinel is at " + helper.relativeVec(sentinel.position()) + ", not on the floor south of the altar"));
    }

    private static void creativeTabHidesPlaceholders(GameTestHelper helper) {
        CreativeModeTab tab = VaelithCreativeTabs.MAIN.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(helper.getLevel().enabledFeatures(), false, helper.getLevel().registryAccess()));
        List<String> shown = tab.getDisplayItems().stream().map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()).toList();
        helper.assertTrue(shown.stream().noneMatch(name -> name.startsWith("placeholder_")), "placeholders in the creative tab: " + shown.stream().filter(name -> name.startsWith("placeholder_")).limit(5).toList());
        helper.assertTrue(shown.contains("ancient_stone_bricks") && shown.contains("vault_seal") && shown.contains("dominion_halberd"), "creative tab lost real items: " + shown.size() + " shown");
        helper.succeed();
    }
}
