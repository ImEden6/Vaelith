package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.Constants;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

final class GameTestKit {

    static final String FLOOR = "vaelith:gametest/floor";
    static final String PALACE = "kingdom/palace";
    static final List<String> PALETTES = List.of("dominion", "celestial");
    static final List<String> TEMPLATES = List.of(
            "catacomb/corridor_corner", "catacomb/corridor_straight", "catacomb/hub_rotunda", "catacomb/junction_cross",
            "catacomb/junction_t", "catacomb/room_ossuary", "catacomb/room_reliquary", "catacomb/room_treasury",
            "catacomb/term_alcove", "catacomb/term_collapsed", "crypt/tier1_burial_chamber", "kingdom/archive",
            "kingdom/bench_gardener", "kingdom/bench_glassblower", "kingdom/bench_mason",
            "kingdom/dwelling_row", "kingdom/dwelling_tower",
            "kingdom/home_gabled", "kingdom/home_eaves", "kingdom/home_tall", "kingdom/home_turret", "kingdom/home_turret_w",
            "kingdom/home_domed", "kingdom/home_loggia", "kingdom/home_observatory", "kingdom/home_rotunda", "kingdom/home_rotunda_w",
            "kingdom/landmark_citadel", "kingdom/mausoleum",
            "kingdom/palace", "kingdom/sanctuary", "kingdom/scriptorium", "kingdom/stall_chandler", "kingdom/stall_provisioner",
            "kingdom/stall_stonecutter", "outpost/tier1_subterranean_outpost",
            "shrine/tier1_shrine", "vault/tier1_sealed_vault"
    );

    static ServerPlayer survivor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        return new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "vault-breaker"), ClientInformation.createDefault());
    }

    static ServerPlayer listener(GameTestHelper helper) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    static BlockHitResult hit(GameTestHelper helper, BlockPos pos) {
        BlockPos abs = helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
    }

    static KingdomCavernPiece cavern(ServerLevel level, String city, BlockPos origin, int radiusX, int radiusZ) {
        ResourceLocation kingdom = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, city + "_kingdom");
        KingdomStructure structure = (KingdomStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, kingdom));
        KingdomCavern cavern = new KingdomCavern(structure.city().cavern(), radiusX, radiusZ, 10, 1, 0, 0, List.of());
        Rect floor = Rect.centered(0, 0, radiusX * 2, radiusZ * 2);
        return new KingdomCavernPiece(origin, cavern, new KingdomGround.Draft(floor).paint(floor, KingdomGround.Kind.BARE, 0, KingdomGround.LANDMARK).build(),
                new Portal(new Point(0, radiusZ), 0, 0, 0), List.of(), Constants.MOD_ID + ":palette/" + city, kingdom);
    }

    static TestFunction test(String name, String structure, int ticks, Consumer<GameTestHelper> body) {
        return new TestFunction("vaelith", "vaelith." + name, structure, ticks, 0, true, body);
    }

    static void place(GameTestHelper helper, String template, String palette) {
        ServerLevel level = helper.getLevel();
        StructureTemplate structure = level.getStructureManager().getOrCreate(ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, template));
        StructureProcessorList processors = level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST)
                .getOrThrow(ResourceKey.create(Registries.PROCESSOR_LIST, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "palette/" + palette)));
        StructurePlaceSettings settings = new StructurePlaceSettings();
        processors.list().forEach(settings::addProcessor);
        BlockPos origin = BlockPos.containing(helper.getBounds().minX, helper.getBounds().minY, helper.getBounds().minZ);
        structure.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
    }
}
