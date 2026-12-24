package com.mervyn.vaelith.gametest;

import com.google.gson.JsonParser;
import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.revival.EngineRegistry;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import com.mervyn.vaelith.worldgen.kingdom.RoadSet;
import com.mervyn.vaelith.worldgen.kingdom.WearSet;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Part;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Paving;
import com.mervyn.vaelith.worldgen.kingdom.WearSet.Prop;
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
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;
import static com.mervyn.vaelith.gametest.GameTestKit.PALETTES;
import static com.mervyn.vaelith.gametest.GameTestKit.test;

public class KingdomWearGameTests {

    private static final Map<Rotation, BlockPos> CORNERS = Map.of(
            Rotation.NONE, new BlockPos(1, 2, 1), Rotation.CLOCKWISE_90, new BlockPos(5, 2, 1),
            Rotation.CLOCKWISE_180, new BlockPos(6, 2, 5), Rotation.COUNTERCLOCKWISE_90, new BlockPos(1, 2, 6));

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (String city : PALETTES) {
            tests.add(test(city + "_wear_fits_its_place", FLOOR, 20, helper -> fitsItsPlace(helper, city)));
            tests.add(test(city + "_props_stand", FLOOR, 20, helper -> propsStand(helper, city)));
            tests.add(test(city + "_props_change_with_the_city", FLOOR, 20, helper -> propsChange(helper, city)));
        }
        tests.add(test("street_wears_out", FLOOR, 20, KingdomWearGameTests::streetWearsOut));
        tests.add(test("street_lamps_light_with_their_quarter", FLOOR, 20, KingdomWearGameTests::lampsLightWithTheirQuarter));
        tests.add(test("props_leave_what_a_player_put_there", FLOOR, 20, KingdomWearGameTests::propsSpareThePlayer));
        return tests;
    }

    static KingdomStructure kingdom(ServerLevel level, String city) {
        return (KingdomStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE)
                .getOrThrow(ResourceKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, city + "_kingdom")));
    }

    static List<Prop> roadsides(ServerLevel level, String city) {
        WearSet wear = kingdom(level, city).wear().orElseThrow();
        return wear.roadsides().stream().map(prop -> new Prop(prop.dead(), prop.revived(), prop.rebuilt(), Optional.of(new Paving(wear.paving(), wear.mendedPaving())))).toList();
    }

    private static List<Prop> props(ServerLevel level, String city) {
        WearSet wear = kingdom(level, city).wear().orElseThrow();
        List<Prop> props = new ArrayList<>(roadsides(level, city));
        props.add(wear.fallenLamp());
        wear.litter().forEach(parts -> props.add(new Prop(parts, List.of(), List.of(), Optional.empty())));
        return props;
    }

    private static List<List<Part>> stages(Prop prop) {
        return List.of(prop.dead(), prop.revived(), prop.rebuilt());
    }

    private static void fitsItsPlace(GameTestHelper helper, String city) {
        KingdomStructure kingdom = kingdom(helper.getLevel(), city);
        WearSet wear = kingdom.wear().orElseThrow();
        helper.assertTrue(wear.paving() != wear.mendedPaving(), "the paving never gets mended");
        wear.roadsides().forEach(prop -> {
            helper.assertFalse(prop.revived().isEmpty() || prop.rebuilt().isEmpty(), "a prop goes for good, " + prop);
            stages(prop).forEach(parts -> fits(helper, parts, new BoundingBox(0, 0, 0, 4, 2, 2)));
        });
        Prop lamp = wear.fallenLamp();
        fits(helper, lamp.dead(), new BoundingBox(0, 0, 0, 4, 1, 1));
        int lantern = 1 + kingdom.roads().lampPostHeight();
        fits(helper, lamp.revived(), new BoundingBox(0, 0, 0, 0, lantern, 0));
        helper.assertTrue(lamp.revived().stream().anyMatch(part -> part.pos().getY() == lantern && part.block().getValue(LampBlock.LIT)), "the lamp put back up has no light at " + lantern);
        helper.assertTrue(lamp.rebuilt().equals(lamp.revived()), "rebuilding changes the lamp");
        wear.litter().forEach(parts -> fits(helper, parts, new BoundingBox(0, 0, 0, 3, 1, 2)));
        Stream.concat(lamp.dead().stream(), wear.litter().stream().flatMap(List::stream)).filter(part -> part.pos().getZ() == 1)
                .forEach(part -> helper.assertTrue(part.block().getBlock() instanceof CarpetBlock, "the middle lane has " + part));
        props(helper.getLevel(), city).stream().flatMap(prop -> prop.dead().stream()).forEach(part -> helper.assertTrue(part.block().getLightEmission() == 0, "light in the dead city, " + part));
        BlockState worn = BuiltInRegistries.BLOCK.get(kingdom.roads().street().worn().orElseThrow()).defaultBlockState();
        helper.assertTrue(worn.is(Mending.WEATHERED), "nobody mends " + worn);
        helper.succeed();
    }

    private static void fits(GameTestHelper helper, List<Part> parts, BoundingBox room) {
        Set<BlockPos> taken = new HashSet<>();
        for (Part part : parts) {
            helper.assertTrue(room.isInside(part.pos()), part + " is outside " + room);
            helper.assertTrue(taken.add(part.pos()), "two blocks at " + part.pos());
        }
    }

    private static void propsStand(GameTestHelper helper, String city) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 1));
        for (Prop prop : props(level, city)) {
            for (List<Part> parts : stages(prop)) {
                parts.forEach(part -> level.setBlock(at.offset(part.pos()), part.block(), Block.UPDATE_CLIENTS));
                for (Part part : parts) {
                    BlockPos pos = at.offset(part.pos());
                    BlockState state = level.getBlockState(pos);
                    helper.assertTrue(state == part.block() && state.canSurvive(level, pos) && Block.updateFromNeighbourShapes(state, level, pos).is(state.getBlock()), part + " doesn't stand");
                }
                clear(helper);
            }
        }
        helper.succeed();
    }

    private static void clear(GameTestHelper helper) {
        BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 2, 0)), helper.absolutePos(new BlockPos(7, 6, 7)))
                .forEach(pos -> helper.getLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
        BlockPos.betweenClosed(helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(7, 1, 7)))
                .forEach(pos -> helper.getLevel().setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS));
    }

    private static void propsChange(GameTestHelper helper, String city) {
        ServerLevel level = helper.getLevel();
        for (Prop prop : props(level, city)) {
            CORNERS.forEach((rotation, corner) -> {
                clear(helper);
                BlockPos at = helper.absolutePos(corner);
                KingdomWearPiece piece = lay(helper, at, rotation, prop);
                Set<BlockPos> paved = blocks(helper, prop.paving().map(Paving::worn));
                stands(helper, at, rotation, prop.dead());
                helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.REVIVED, "didn't get to the second stage, " + prop);
                stands(helper, at, rotation, prop.revived());
                helper.assertTrue(blocks(helper, prop.paving().map(Paving::worn)).equals(paved), "mended the paving too early");
                helper.assertTrue(piece.dress(level, KingdomWearPiece.REVIVED, KingdomWearPiece.REBUILT) == KingdomWearPiece.REBUILT, "didn't get to the third stage, " + prop);
                stands(helper, at, rotation, prop.rebuilt());
                if (prop.paving().isPresent()) {
                    helper.assertTrue(paved.size() >= 15, "only " + paved.size() + " slabs");
                    helper.assertTrue(blocks(helper, prop.paving().map(Paving::mended)).equals(paved), "left some paving");
                }
            });
        }
        clear(helper);
        helper.succeed();
    }

    private static KingdomWearPiece lay(GameTestHelper helper, BlockPos at, Rotation rotation, Prop prop) {
        ServerLevel level = helper.getLevel();
        StructurePieceSerializationContext context = StructurePieceSerializationContext.fromLevel(level);
        CompoundTag saved = new KingdomWearPiece(at, rotation, "garrison#0", prop).createTag(context);
        KingdomWearPiece piece = new KingdomWearPiece(saved);
        helper.assertTrue(piece.createTag(context).equals(saved) && piece.quarter().equals("garrison#0") && piece.at().equals(at), "didn't survive a save, " + saved);
        BoundingBox box = piece.getBoundingBox();
        BoundingBox west = new BoundingBox(box.minX(), box.minY(), box.minZ(), box.minX(), box.maxY(), box.maxZ());
        BoundingBox east = new BoundingBox(box.minX() + 1, box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ());
        paint(level, piece, west, at);
        helper.assertTrue(BlockPos.betweenClosedStream(east).allMatch(pos -> pos.getY() < at.getY() ? level.getBlockState(pos).is(Blocks.STONE) : level.isEmptyBlock(pos)), "built past its chunk");
        paint(level, piece, east, at);
        return piece;
    }

    private static void paint(ServerLevel level, KingdomWearPiece piece, BoundingBox box, BlockPos at) {
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(at), at);
    }

    private static Set<BlockPos> blocks(GameTestHelper helper, Optional<Block> paving) {
        return BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(0, 1, 0)), helper.absolutePos(new BlockPos(7, 1, 7)))
                .filter(pos -> paving.isPresent() && helper.getLevel().getBlockState(pos).is(paving.get())).map(BlockPos::immutable).collect(Collectors.toSet());
    }

    private static void stands(GameTestHelper helper, BlockPos at, Rotation rotation, List<Part> parts) {
        ServerLevel level = helper.getLevel();
        parts.forEach(part -> {
            BlockState there = level.getBlockState(at.offset(part.pos().rotate(rotation)));
            helper.assertTrue(there.is(part.block().getBlock()), rotation + " has " + there + " for " + part);
        });
        long all = BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(0, 2, 0)), helper.absolutePos(new BlockPos(7, 6, 7))).filter(pos -> !level.isEmptyBlock(pos)).count();
        helper.assertTrue(all == parts.size(), all + " blocks up instead of " + parts.size());
    }

    private static void streetWearsOut(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        RoadSet roads = RoadSet.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"street\": {\"worn\": \"minecraft:mossy_cobblestone\"}}")).getOrThrow();
        BlockPos min = helper.absolutePos(new BlockPos(0, 1, 2));
        BoundingBox box = new BoundingBox(min.getX(), min.getY(), min.getZ(), min.getX() + 7, min.getY() + 4, min.getZ() + 2);
        BlockPos lit = min.offset(0, 1, 0);
        BlockPos dead = min.offset(2, 1, 2);
        BlockPos fallen = min.offset(3, 1, 0);
        CompoundTag saved = new KingdomRoadPiece(KingdomLayout.RoadKind.STREET, true, box, min.getY() + 1,
                new int[]{lit.getX(), lit.getZ(), dead.getX(), dead.getZ(), fallen.getX(), fallen.getZ()}, new int[0], Constants.MOD_ID + ":gametest/no_palette", roads, new int[0],
                new KingdomRoadPiece.Wear("garrison#0", new int[]{dead.getX(), dead.getZ()}, new int[]{fallen.getX(), fallen.getZ()}, 4)).createTag(StructurePieceSerializationContext.fromLevel(level));
        KingdomRoadPiece piece = new KingdomRoadPiece(saved);
        helper.assertTrue(piece.createTag(StructurePieceSerializationContext.fromLevel(level)).equals(saved), "didn't survive a save, " + saved);
        int lantern = 1 + roads.lampPostHeight();
        helper.assertTrue(piece.quarter().equals("garrison#0") && piece.deadLanterns().equals(List.of(dead.above(lantern))), piece.quarter() + " has dead lanterns at " + piece.deadLanterns());
        helper.assertTrue(Set.copyOf(piece.obstacles()).equals(Set.of(lit, dead, fallen)), "people walk round " + piece.obstacles());
        Set<BlockPos> paved = paving(piece, min.getY());
        List<BlockPos> bare = BlockPos.betweenClosedStream(box).filter(pos -> pos.getY() == min.getY() && !paved.contains(pos)).map(BlockPos::immutable).toList();
        helper.assertTrue(!bare.isEmpty() && bare.stream().allMatch(pos -> pos.getX() > min.getX() + 3) && bare.stream().map(BlockPos::getZ).distinct().count() > 1, "frays at " + bare);

        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
        bare.forEach(pos -> helper.assertTrue(level.getBlockState(pos).is(Blocks.STONE), "paved the frayed end at " + pos));
        paved.forEach(pos -> helper.assertFalse(level.getBlockState(pos).is(Blocks.STONE), "left a hole at " + pos));
        for (int x = 0; x < 4; x++) {
            helper.assertBlockPresent(Blocks.MOSSY_COBBLESTONE, new BlockPos(x, 1, 2));
            helper.assertBlockPresent(VaelithBlocks.PLACEHOLDER_FLOOR.get(), new BlockPos(x, 1, 3));
            helper.assertBlockPresent(Blocks.MOSSY_COBBLESTONE, new BlockPos(x, 1, 4));
        }
        helper.assertTrue(level.getBlockState(lit.above(lantern)).getValue(LampBlock.LIT), "the lit lamp is out");
        helper.assertFalse(level.getBlockState(dead.above(lantern)).getValue(LampBlock.LIT), "the dead lamp burns");
        helper.assertTrue(level.isEmptyBlock(fallen) && level.isEmptyBlock(fallen.above(lantern)), "the fallen lamp stands");

        for (String tag : List.of("Quarter", "DeadLamps", "FallenLamps", "Fray")) {
            saved.remove(tag);
        }
        KingdomRoadPiece old = new KingdomRoadPiece(saved);
        helper.assertTrue(old.quarter().isEmpty() && old.deadLanterns().isEmpty() && paving(old, min.getY()).size() == 24, "an old street is worn, " + old.deadLanterns() + ", " + paving(old, min.getY()).size() + " paved");
        old.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box, new ChunkPos(min), min);
        List.of(lit, dead, fallen).forEach(foot -> helper.assertTrue(level.getBlockState(foot.above(lantern)).getValue(LampBlock.LIT), "an old street has a dead lamp at " + foot));
        helper.succeed();
    }

    private static Set<BlockPos> paving(KingdomRoadPiece piece, int y) {
        return piece.placeholders(Set.of(VaelithBlocks.PLACEHOLDER_WALL_ALT.get(), VaelithBlocks.PLACEHOLDER_FLOOR.get())).keySet().stream().filter(pos -> pos.getY() == y).collect(Collectors.toSet());
    }

    private static void lampsLightWithTheirQuarter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos lamp = new BlockPos(3, 2, 3);
        BlockPos other = new BlockPos(5, 2, 3);
        BlockState out = VaelithBlocks.PLACEHOLDER_LANTERN.get().defaultBlockState().setValue(LampBlock.LIT, false);
        helper.setBlock(lamp, out);
        helper.setBlock(other, out);
        QuarterState garrison = quarter(helper, "garrison#0", 64, lamp);
        QuarterState scholars = quarter(helper, "scholars#1", 128, other);
        QuarterState palace = quarter(helper, "landmark", 192, new BlockPos(7, 2, 3));
        BlockPos middle = helper.absolutePos(lamp);
        KingdomRecord record = new KingdomRecord("dominion:street_lamps", "dominion", middle, new BoundingBox(middle).inflatedBy(200), palace, Map.of("garrison#0", garrison, "scholars#1", scholars));
        EngineRegistry.INSTANCE.get("dominion", "garrison").engines().forEach(engine -> KingdomRevival.resolveEngine(level, record, garrison, engine.id(), EngineStatus.KILLED, null));
        helper.assertTrue(garrison.isRevived(), "the garrison is still dead");
        helper.assertBlockProperty(lamp, LampBlock.LIT, true);
        helper.assertBlockProperty(other, LampBlock.LIT, false);
        helper.succeed();
    }

    private static QuarterState quarter(GameTestHelper helper, String id, int away, BlockPos lamp) {
        BlockPos anchor = helper.absolutePos(lamp).offset(away, 0, 0);
        return new QuarterState(id, KingdomRevival.stripDistrictIndex(id), anchor, List.of(new BoundingBox(anchor)), List.of(helper.absolutePos(lamp)));
    }

    private static void propsSpareThePlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Prop cart = roadsides(level, "dominion").stream().filter(prop -> barrel(prop.revived()).isPresent()).findFirst().orElseThrow();
        BlockPos at = helper.absolutePos(CORNERS.get(Rotation.NONE));
        BlockPos chest = at.offset(cart.revived().stream().map(Part::pos).filter(pos -> cart.dead().stream().noneMatch(part -> part.pos().equals(pos))).findFirst().orElseThrow());

        clear(helper);
        KingdomWearPiece piece = lay(helper, at, Rotation.NONE, cart);
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REBUILT) == KingdomWearPiece.GONE, "didn't give up on the chest");
        helper.assertTrue(level.getBlockState(chest).is(Blocks.CHEST), "the chest is gone");
        level.setBlockAndUpdate(chest, Blocks.AIR.defaultBlockState());
        stands(helper, at, Rotation.NONE, cart.dead());

        clear(helper);
        piece = lay(helper, at, Rotation.NONE, cart);
        cart.dead().stream().limit(cart.dead().size() / 2 + 1).forEach(part -> level.removeBlock(at.offset(part.pos()), false));
        helper.assertTrue(piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED) == KingdomWearPiece.GONE, "put back what a player took down");

        clear(helper);
        piece = lay(helper, at, Rotation.NONE, cart);
        piece.dress(level, KingdomWearPiece.DEAD, KingdomWearPiece.REVIVED);
        BlockPos barrel = at.offset(barrel(cart.revived()).orElseThrow());
        ((Container) level.getBlockEntity(barrel)).setItem(0, new ItemStack(Items.STICK));
        helper.assertTrue(piece.dress(level, KingdomWearPiece.REVIVED, KingdomWearPiece.REBUILT) == KingdomWearPiece.GONE, "didn't give up on the barrel");
        helper.assertTrue(level.getBlockEntity(barrel) instanceof Container container && container.getItem(0).is(Items.STICK), "the stick is gone");
        stands(helper, at, Rotation.NONE, cart.revived());
        clear(helper);
        helper.succeed();
    }

    private static Optional<BlockPos> barrel(List<Part> parts) {
        return parts.stream().filter(part -> part.block().is(Blocks.BARREL)).map(Part::pos).findFirst();
    }
}
