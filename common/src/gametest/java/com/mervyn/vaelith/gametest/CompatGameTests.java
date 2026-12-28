package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.Constants;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import static com.mervyn.vaelith.gametest.GameTestKit.FLOOR;

public class CompatGameTests {

    private static final int ROOM = 20;

    @GameTestGenerator
    public static Collection<TestFunction> compat() {
        return GameTestKit.PALETTES.stream().map(city -> {
            String name = "vaelith.compat_nothing_spawns_in_" + city + "_restored";
            return new TestFunction(name, name, FLOOR, 400, 0, true, helper -> darkRoom(helper, city));
        }).toList();
    }

    private static void darkRoom(GameTestHelper helper, String city) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(0, 1, 0));
        BoundingBox room = BoundingBox.fromCorners(corner, corner.offset(ROOM, 5, ROOM));
        BoundingBox inside = room.inflatedBy(-1);
        BlockPos.betweenClosedStream(room).forEach(pos -> level.setBlock(pos, inside.isInside(pos) ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS));
        BlockPos middle = corner.offset(ROOM / 2, 1, ROOM / 2);
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.moveTo(middle.getX() + ROOM * 2, middle.getY(), middle.getZ());
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(level.getRawBrightness(middle, 0) == 0, "still light in there"))
                .thenExecute(() -> {
                    Map<EntityType<?>, Integer> dead = spawns(level, room, middle, city + "_kingdom");
                    Map<EntityType<?>, Integer> restored = spawns(level, room, middle, city + "_kingdom_restored");
                    fillBiome(level, room, Biomes.PLAINS.location());
                    level.getServer().getPlayerList().remove(player);
                    BlockPos.betweenClosedStream(room).forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS));
                    Constants.LOG.info("COMPAT {} spawns {} dead and {} restored", city, dead, restored);
                    helper.assertFalse(dead.isEmpty(), "nothing spawns in the dead city either");
                    helper.assertTrue(restored.isEmpty(), "the restored city spawns " + restored);
                }).thenSucceed();
    }

    private static Map<EntityType<?>, Integer> spawns(ServerLevel level, BoundingBox room, BlockPos middle, String biome) {
        fillBiome(level, room, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, biome));
        Map<EntityType<?>, Integer> spawned = new HashMap<>();
        for (int i = 0; i < 500; i++) {
            NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, level.getChunk(middle), middle, (type, pos, chunk) -> true, (mob, chunk) -> {
                spawned.merge(mob.getType(), 1, Integer::sum);
                mob.discard();
            });
        }
        return spawned;
    }

    private static void fillBiome(ServerLevel level, BoundingBox box, ResourceLocation biome) {
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level),
                String.format("fillbiome %d %d %d %d %d %d %s", box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ(), biome));
    }
}
