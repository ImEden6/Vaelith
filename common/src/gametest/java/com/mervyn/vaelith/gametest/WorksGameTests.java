package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Fixture;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.folk.Mending;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;

public class WorksGameTests {

    private record Site(String city, String building) {
    }

    private static final List<Site> SITES = Stream.concat(
            Stream.of("kingdom/palace", "kingdom/archive", "kingdom/sanctuary", "kingdom/scriptorium", "kingdom/dwelling_row", "kingdom/dwelling_tower", "kingdom/mausoleum",
                    "kingdom/home_gabled", "kingdom/home_eaves", "kingdom/home_tall", "kingdom/home_turret", "kingdom/home_turret_w",
                    "crypt/tier1_burial_chamber", "shrine/tier1_shrine", "outpost/tier1_subterranean_outpost", "vault/tier1_sealed_vault").map(building -> new Site("dominion", building)),
            Stream.of("kingdom/landmark_citadel", "kingdom/dwelling_row", "kingdom/dwelling_tower",
                    "kingdom/home_domed", "kingdom/home_loggia", "kingdom/home_observatory", "kingdom/home_rotunda", "kingdom/home_rotunda_w",
                    "crypt/tier1_burial_chamber", "shrine/tier1_shrine",
                    "outpost/tier1_subterranean_outpost", "vault/tier1_sealed_vault").map(building -> new Site("celestial", building))).toList();
    private static final int SHARES = 4;

    @GameTestGenerator
    public static Collection<TestFunction> tests() {
        List<TestFunction> tests = new ArrayList<>();
        for (Site site : SITES) {
            for (Rotation rotation : Rotation.values()) {
                tests.add(new TestFunction("vaelith_mending", "vaelith.mend_" + site.city() + "_" + site.building().substring(site.building().indexOf('/') + 1) + "_" + rotation.getSerializedName(),
                        FLOOR, 200, 0, true, helper -> mend(helper, site, rotation)));
            }
        }
        return tests;
    }

    private static void mend(GameTestHelper helper, Site site, Rotation rotation) {
        ServerLevel level = helper.getLevel();
        ResourceLocation template = id(site.building());
        String palette = Constants.MOD_ID + ":palette/" + site.city();
        BlockPos corner = helper.absolutePos(BlockPos.ZERO).atY(0).offset(0, 0, -512 - (SITES.indexOf(site) * 4 + rotation.ordinal()) * 64);
        BlockPos pos = KingdomBuildingPiece.anchor(level.getStructureManager(), template, rotation, corner.getX(), corner.getY(), corner.getZ());
        KingdomBuildingPiece piece = new KingdomBuildingPiece(level.getStructureManager(), level.registryAccess(), template, pos, rotation, palette, "residential#0");
        KingdomBuildingPiece.markQuarters(List.of(piece));
        BoundingBox box = piece.getBoundingBox();
        KingdomBuildingPiece.put(level, template, box, rotation, palette);

        Upkeep upkeep = FolkTheme.Loader.INSTANCE.get(site.city()).works().orElseThrow();
        Set<Block> weatherable = new HashSet<>();
        upkeep.clean().keySet().forEach(block -> weatherable.add(BuiltInRegistries.BLOCK.get(block)));
        Map<BlockPos, Block> walls = piece.placeholders(weatherable);
        List<BlockPos> worn = walls.keySet().stream().filter(wall -> level.getBlockState(wall).is(Mending.WEATHERED)).sorted().toList();
        helper.assertTrue(worn.size() > 50, "only " + worn.size() + " weathered blocks to begin with");
        List<BlockPos> empty = BlockPos.betweenClosedStream(box).filter(spot -> level.getBlockState(spot).isAir()).map(BlockPos::immutable).toList();

        List<List<Fixture>> groups = upkeep.adds().getOrDefault(template, List.of());
        Set<BlockPos> hangs = groups.stream().flatMap(List::stream).map(fixture -> piece.toWorld(fixture.pos())).collect(Collectors.toSet());
        List<BlockPos> bare = worn.stream().filter(wall -> Direction.stream().noneMatch(side -> hangs.contains(wall.relative(side)))).toList();
        BlockPos hole = bare.getFirst();
        BlockPos door = bare.get(bare.size() / 2);
        BlockPos chest = bare.getLast();
        BlockPos own = empty.getLast();
        level.setBlock(hole, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(door, Blocks.OAK_PLANKS.defaultBlockState(), 2);
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 2);
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(3, VaelithBlocks.DOMINION_BANNER.get().asItem().getDefaultInstance());
        level.setBlock(own, VaelithBlocks.CRACKED_ANCIENT_STONE_BRICKS.get().defaultBlockState(), 2);

        BlockPos taken = groups.isEmpty() ? null : piece.toWorld(groups.get(rotation.ordinal() % groups.size()).getFirst().pos());
        if (taken != null) {
            level.setBlock(taken, Blocks.GLASS.defaultBlockState(), 2);
        }
        Map<BlockPos, BlockState> before = new HashMap<>();
        Map<BlockPos, Tag> contents = new HashMap<>();
        BlockPos.betweenClosedStream(box).map(BlockPos::immutable).forEach(spot -> {
            before.put(spot, level.getBlockState(spot));
            if (level.getBlockEntity(spot) != null) {
                contents.put(spot, level.getBlockEntity(spot).saveWithFullMetadata(level.registryAccess()));
            }
        });

        List<BlockPos> pads = walls.keySet().stream().filter(wall -> wall.getY() < box.minY()).toList();
        helper.assertTrue(pads.size() == (piece.hasYardAltar() ? 5 : 0), pads.size() + " blocks under the yard altar");
        pads.forEach(pad -> level.setBlock(pad, VaelithBlocks.TARNISHED_ANCIENT_METAL_BRICKS.get().defaultBlockState(), 2));

        Mending half = new Mending(piece, upkeep);
        for (int share = 1; share <= SHARES / 2; share++) {
            while (!half.isDone(share, SHARES)) {
                half.clean(level, share, SHARES);
            }
        }
        helper.assertTrue(worn.stream().anyMatch(wall -> level.getBlockState(wall).is(Mending.WEATHERED)), "half the loads mended all of it");
        Mending rest = new Mending(piece, upkeep);
        while (!rest.isDone(SHARES, SHARES)) {
            rest.clean(level, SHARES, SHARES);
        }
        rest.hang(level, groups);

        Map<BlockPos, BlockState> hung = new HashMap<>();
        groups.stream().filter(group -> group.stream().noneMatch(fixture -> piece.toWorld(fixture.pos()).equals(taken))).flatMap(List::stream).forEach(fixture ->
                hung.put(piece.toWorld(fixture.pos()), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), fixture.block()).rotate(rotation)));
        before.forEach((spot, was) -> {
            BlockState now = level.getBlockState(spot);
            String ctx = site + " " + rotation + " " + spot.subtract(corner) + " was " + was + ", is " + now;
            if (hung.containsKey(spot)) {
                helper.assertTrue(now.is(hung.get(spot).getBlock()), ctx + ", wanted " + hung.get(spot));
            } else if (walls.containsKey(spot) && was.is(Mending.WEATHERED)) {
                helper.assertTrue(BuiltInRegistries.BLOCK.getKey(now.getBlock()).equals(upkeep.clean().get(BuiltInRegistries.BLOCK.getKey(walls.get(spot)))), ctx);
            } else {
                helper.assertTrue(now == was || now.is(was.getBlock()) && hung.keySet().stream().anyMatch(light -> light.distManhattan(spot) == 1), ctx);
            }
        });
        contents.forEach((spot, was) -> helper.assertTrue(was.equals(level.getBlockEntity(spot).saveWithFullMetadata(level.registryAccess())), "touched what's in " + spot.subtract(corner)));
        helper.assertTrue(level.getBlockState(own).is(Mending.WEATHERED), "cleaned a brick that isn't the city's");
        pads.forEach(pad -> {
            helper.assertTrue(level.getBlockState(pad).is(BuiltInRegistries.BLOCK.get(upkeep.clean().get(BuiltInRegistries.BLOCK.getKey(walls.get(pad))))), "the altar stands on " + level.getBlockState(pad));
            level.setBlock(pad, Blocks.AIR.defaultBlockState(), 2);
        });
        BlockPos.betweenClosedStream(box).forEach(spot -> {
            level.setBlock(spot, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        });
        helper.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, path);
    }
}
