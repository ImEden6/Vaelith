package com.mervyn.vaelith.gametest;

import com.mervyn.vaelith.worldgen.kingdom.Dressing;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGroundPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomStructure;
import com.mervyn.vaelith.Constants;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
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
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

final class GameTestKit {

    static final String FLOOR = "vaelith:gametest/floor";
    static final String PALACE = "kingdom/palace";
    static final List<String> PALETTES = List.of("dominion", "celestial");
    static final List<String> TEMPLATES = List.of(
            "catacomb/corridor_corner", "catacomb/corridor_straight", "catacomb/hub_rotunda", "catacomb/junction_cross",
            "catacomb/junction_t", "catacomb/room_ossuary", "catacomb/room_reliquary", "catacomb/room_treasury",
            "catacomb/term_alcove", "catacomb/term_collapsed", "crypt/tier1_burial_chamber",
            "kingdom/altar_court_celestial", "kingdom/altar_court_dominion", "kingdom/archive",
            "kingdom/bench_gardener", "kingdom/bench_glassblower", "kingdom/bench_mason",
            "kingdom/dwelling_row", "kingdom/dwelling_tower",
            "kingdom/home_gabled", "kingdom/home_eaves", "kingdom/home_tall", "kingdom/home_turret", "kingdom/home_turret_w",
            "kingdom/home_domed", "kingdom/home_loggia", "kingdom/home_observatory", "kingdom/home_rotunda", "kingdom/home_rotunda_w",
            "kingdom/landmark_citadel", "kingdom/mausoleum",
            "kingdom/palace", "kingdom/sanctuary", "kingdom/scriptorium", "kingdom/stall_chandler", "kingdom/stall_gardener", "kingdom/stall_glassblower",
            "kingdom/stall_mason", "kingdom/stall_provisioner", "kingdom/stall_stonecutter", "outpost/tier1_subterranean_outpost",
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

    static KingdomStructure kingdom(ServerLevel level, String city) {
        return (KingdomStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, kingdomId(city)));
    }

    static KingdomStructure withWayUp(ServerLevel level, String city) {
        KingdomStructure kingdom = kingdom(level, city);
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        JsonObject json = KingdomStructure.CODEC.codec().encodeStart(ops, kingdom).getOrThrow().getAsJsonObject();
        if (!json.has("way_up")) {
            json.add("way_up", JsonParser.parseReader(new InputStreamReader(GameTestKit.class.getResourceAsStream("/way_up/" + city + "/way_up.json"), StandardCharsets.UTF_8)));
        }
        return KingdomStructure.CODEC.codec().parse(ops, json).getOrThrow();
    }

    static void lightUp(ServerLevel level, ChunkPos chunk) {
        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        CompletableFuture<?> done = light.waitForPendingTasks(chunk.x, chunk.z);
        while (!done.isDone()) {
            light.tryScheduleUpdate();
            Thread.yield();
        }
    }

    static List<ResourceLocation> outfit(ServerLevel level, String city, ResourceLocation home, int rank) {
        return kingdom(level, city).outfits() instanceof Dressing.ByRank ranks
                ? ranks.templates().getOrDefault(home, List.of()).stream().flatMap(layer -> layer.options().get(rank % layer.options().size()).getFirst().apply().stream()).toList() : List.of();
    }

    private static ResourceLocation kingdomId(String city) {
        return ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, city + "_kingdom");
    }

    static KingdomCavernPiece cavern(ServerLevel level, String city, BlockPos origin, int radiusX, int radiusZ) {
        Rect floor = Rect.centered(0, 0, radiusX * 2, radiusZ * 2);
        return cavern(level, city, origin, new KingdomGround.Draft(floor).paint(floor, KingdomGround.Kind.BARE, 0, KingdomGround.LANDMARK).build(), radiusX, radiusZ);
    }

    static KingdomCavernPiece cavern(ServerLevel level, String city, BlockPos origin, KingdomGround ground, int radiusX, int radiusZ) {
        KingdomCavern cavern = new KingdomCavern(kingdom(level, city).city().cavern(), radiusX, radiusZ, 10, 1, 0, 0, List.of());
        return new KingdomCavernPiece(origin, cavern, ground, new Portal(new Point(0, radiusZ), 0, 0, 0), List.of(), Constants.MOD_ID + ":palette/" + city, kingdomId(city));
    }

    static KingdomGroundPiece ground(ServerLevel level, String city, BlockPos origin, KingdomGround ground, int district, String quarter, KingdomGroundPiece.Contents contents) {
        KingdomStructure kingdom = kingdom(level, city);
        KingdomGroundPiece.Style style = new KingdomGroundPiece.Style(kingdom.roads(), kingdom.city().cavern().ground(), kingdom.city().layout().bed(), kingdom.lamp());
        return new KingdomGroundPiece(origin, district, quarter, ground.crop(ground.bounds(district).inflate(1)), contents, style, Constants.MOD_ID + ":palette/" + city);
    }

    static KingdomGroundPiece.Contents lamps(KingdomLayout.Lamp... lamps) {
        return new KingdomGroundPiece.Contents(List.of(lamps), List.of(), List.of(), Optional.empty(), Optional.empty(), Optional.empty());
    }

    static void draw(ServerLevel level, StructurePiece piece) {
        BlockPos middle = piece.getBoundingBox().getCenter();
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), piece.getBoundingBox(), new ChunkPos(middle), middle);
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
