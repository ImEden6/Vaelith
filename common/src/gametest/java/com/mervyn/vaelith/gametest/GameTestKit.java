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
import com.mervyn.vaelith.gametest.mixin.GameTestHelperAccessor;
import com.mervyn.vaelith.gametest.mixin.GameTestInfoAccessor;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ThreadedLevelLightEngine;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Stream;

public final class GameTestKit {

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
        return new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "vault-breaker"));
    }

    static ServerPlayer listener(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    static ServerPlayer mockPlayer(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "test-mock-player")) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return true;
            }
        };
        level.getServer().getPlayerList().placeNewPlayer(connection(), player);
        return player;
    }

    static Connection connection() {
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        return connection;
    }

    private static StructureBlockEntity structureBlock(GameTestHelper helper) {
        return ((GameTestInfoAccessor) ((GameTestHelperAccessor) helper).vaelith$test()).vaelith$structureBlock();
    }

    static Rotation rotation(GameTestHelper helper) {
        return ((GameTestHelperAccessor) helper).vaelith$test().getRotation();
    }

    static BoundingBox box(GameTestHelper helper) {
        return box(structureBlock(helper));
    }

    public static BoundingBox box(StructureBlockEntity block) {
        BlockPos origin = block.getBlockPos().offset(block.getStructurePos());
        BlockPos corner = StructureTemplate.transform(origin.offset(block.getStructureSize()).offset(-1, -1, -1), Mirror.NONE, block.getRotation(), origin);
        return BoundingBox.fromCorners(origin, corner);
    }

    public static Stream<ChunkPos> chunks(BoundingBox box) {
        return ChunkPos.rangeClosed(new ChunkPos(SectionPos.blockToSectionCoord(box.minX()), SectionPos.blockToSectionCoord(box.minZ())),
                new ChunkPos(SectionPos.blockToSectionCoord(box.maxX()), SectionPos.blockToSectionCoord(box.maxZ())));
    }

    static String lootTable(BlockEntity container) {
        return container.saveWithoutMetadata().getString(RandomizableContainerBlockEntity.LOOT_TABLE_TAG);
    }

    static <T extends Entity> List<? extends T> entities(GameTestHelper helper, EntityType<T> type) {
        return helper.getLevel().getEntities(type, AABB.of(box(helper)), Entity::isAlive);
    }

    public static void addBarriers(BoundingBox box, ServerLevel level) {
        barriers(box).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.BARRIER.defaultBlockState()));
    }

    static void removeBarriers(BoundingBox box, ServerLevel level) {
        barriers(box).filter(pos -> level.getBlockState(pos).is(Blocks.BARRIER)).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
    }

    private static Stream<BlockPos> barriers(BoundingBox box) {
        return BlockPos.betweenClosedStream(box.minX() - 1, box.minY(), box.minZ() - 1, box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1)
                .filter(pos -> !box.isInside(pos));
    }

    static BlockHitResult hit(GameTestHelper helper, BlockPos pos) {
        BlockPos abs = helper.absolutePos(pos);
        return new BlockHitResult(Vec3.atCenterOf(abs), Direction.UP, abs, false);
    }

    static KingdomStructure kingdom(ServerLevel level, String city) {
        return (KingdomStructure) level.registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(ResourceKey.create(Registries.STRUCTURE, kingdomId(city)));
    }

    static void lightUp(ServerLevel level, ChunkPos chunk) {
        ThreadedLevelLightEngine light = level.getChunkSource().getLightEngine();
        CompletableFuture<?> done = light.lightChunk(level.getChunk(chunk.x, chunk.z), true);
        while (!done.isDone()) {
            light.tryScheduleUpdate();
            Thread.yield();
        }
    }

    static List<ResourceLocation> outfit(ServerLevel level, String city, ResourceLocation home, int rank) {
        return kingdom(level, city).outfits() instanceof Dressing.ByRank ranks
                ? ranks.templates().getOrDefault(home, List.of()).stream().flatMap(layer -> layer.options().get(rank % layer.options().size()).get(0).apply().stream()).toList() : List.of();
    }

    private static ResourceLocation kingdomId(String city) {
        return new ResourceLocation(Constants.MOD_ID, city + "_kingdom");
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
        StructureTemplate structure = level.getStructureManager().getOrCreate(new ResourceLocation(Constants.MOD_ID, template));
        StructureProcessorList processors = level.registryAccess().registryOrThrow(Registries.PROCESSOR_LIST)
                .getOrThrow(ResourceKey.create(Registries.PROCESSOR_LIST, new ResourceLocation(Constants.MOD_ID, "palette/" + palette)));
        StructurePlaceSettings settings = new StructurePlaceSettings();
        processors.list().forEach(settings::addProcessor);
        BoundingBox box = box(helper);
        BlockPos origin = new BlockPos(box.minX(), box.minY(), box.minZ());
        structure.placeInWorld(level, origin, origin, settings, level.getRandom(), Block.UPDATE_CLIENTS);
    }
}
