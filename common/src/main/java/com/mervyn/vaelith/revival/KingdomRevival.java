package com.mervyn.vaelith.revival;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.OathAltarBlockEntity;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithParticles;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.revival.KingdomRevivalData.Resolution;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class KingdomRevival {

    public static final String TAG_TAMED = "vaelith:tamed";
    public static final String TAG_ENGINE_ID_PREFIX = "vaelith:engine_id=";
    public static final String TAG_BOUND_KINGDOM_PREFIX = "vaelith:bound_kingdom=";
    public static final String TAG_BOUND_DISTRICT_PREFIX = "vaelith:bound_district=";

    private static final int WAVE_TICKS = 60;
    private static final List<RestorationWave> ACTIVE_WAVES = new ArrayList<>();

    private static final class RestorationWave {
        final ServerLevel level;
        final KingdomRecord record;
        int tick;

        RestorationWave(ServerLevel level, KingdomRecord record) {
            this.level = level;
            this.record = record;
        }
    }

    private KingdomRevival() {
    }

    public static String stripDistrictIndex(String label) {
        if ("landmark".equals(label)) {
            return "palace";
        }
        int hash = label.indexOf('#');
        return hash >= 0 ? label.substring(0, hash) : label;
    }

    @Nullable
    public static KingdomRecord registerFromStructureStart(ServerLevel level, StructureStart start) {
        if (start == null || !start.isValid() || start.getPieces().isEmpty()) {
            return null;
        }
        if (!(start.getPieces().getFirst() instanceof KingdomCavernPiece cavern)) {
            return null;
        }
        ResourceLocation biomeId = cavern.biome();
        String theme = biomeId != null && biomeId.getPath().contains("celestial") ? "celestial" : "dominion";
        String id = KingdomRevivalData.kingdomId(theme, start.getChunkPos());
        KingdomRevivalData data = KingdomRevivalData.get(level);
        KingdomRecord existing = data.findById(id);
        if (existing != null) {
            return existing;
        }

        BlockPos center = new BlockPos(cavern.centerX(), cavern.floorY(), cavern.centerZ());
        BoundingBox cavernBounds = cavern.getBoundingBox();

        Map<String, List<BoundingBox>> grouped = new LinkedHashMap<>();
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof KingdomBuildingPiece building) {
                grouped.computeIfAbsent(building.district(), k -> new ArrayList<>()).add(building.getBoundingBox());
            }
        }

        List<BoundingBox> palaceBoxes = grouped.remove("landmark");
        if (palaceBoxes == null) {
            palaceBoxes = List.of(new BoundingBox(center.getX() - 4, center.getY(), center.getZ() - 4, center.getX() + 4, center.getY() + 8, center.getZ() + 4));
        }
        QuarterState palace = buildQuarterState("landmark", "palace", theme, palaceBoxes, center);

        Map<String, QuarterState> quarters = new LinkedHashMap<>();
        for (var entry : grouped.entrySet()) {
            String qId = entry.getKey();
            String dType = stripDistrictIndex(qId);
            QuarterState qs = buildQuarterState(qId, dType, theme, entry.getValue(), center);
            quarters.put(qId, qs);
        }

        KingdomRecord record = new KingdomRecord(id, theme, center, cavernBounds, palace, quarters);
        data.put(record);
        return record;
    }

    private static QuarterState buildQuarterState(String quarterId, String districtType, String theme, List<BoundingBox> boxes, BlockPos fallbackCenter) {
        BoundingBox first = boxes.getFirst();
        BlockPos anchor = new BlockPos(
                (first.minX() + first.maxX()) / 2,
                first.minY() + 1,
                (first.minZ() + first.maxZ()) / 2
        );
        if (boxes.isEmpty()) {
            anchor = fallbackCenter;
        }
        QuarterState qs = new QuarterState(quarterId, districtType, anchor, boxes);
        EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get(theme, districtType);
        if (mapping != null) {
            for (EngineRegistry.EngineEntry entry : mapping.engines()) {
                qs.engines().put(entry.id(), new EngineProgress());
            }
        }
        return qs;
    }

    public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        ChunkPos chunkPos = chunk.getPos();
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (entry.getKey().type() == VaelithStructures.KINGDOM.get()) {
                for (long packed : entry.getValue()) {
                    ChunkPos startPos = new ChunkPos(packed);
                    var startChunk = level.getChunk(startPos.x, startPos.z, ChunkStatus.STRUCTURE_STARTS, false);
                    if (startChunk != null) {
                        StructureStart start = startChunk.getStartForStructure(entry.getKey());
                        if (start != null) {
                            registerFromStructureStart(level, start);
                        }
                    }
                }
            }
        }

        KingdomRevivalData data = KingdomRevivalData.get(level);
        if (data.all().isEmpty()) {
            return;
        }
        long chunkLong = chunkPos.toLong();
        int minX = chunkPos.getMinBlockX();
        int maxX = chunkPos.getMaxBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int maxZ = chunkPos.getMaxBlockZ();

        for (KingdomRecord record : data.all()) {
            BoundingBox cb = record.cavernBounds();
            if (cb.maxX() < minX || cb.minX() > maxX || cb.maxZ() < minZ || cb.minZ() > maxZ) {
                continue;
            }
            for (QuarterState q : record.allQuarters()) {
                BlockPos anchor = q.anchorPos();
                if (anchor.getX() >= minX && anchor.getX() <= maxX && anchor.getZ() >= minZ && anchor.getZ() <= maxZ) {
                    ensureAltar(level, record, q);
                }
            }
            int lastRev = record.chunkRevisions().getOrDefault(chunkLong, 0);
            if (lastRev < record.revision()) {
                for (QuarterState q : record.allQuarters()) {
                    if (q.isRevived() && q.intersectsChunk(chunkPos)) {
                        applyQuarterPass(level, chunk, q);
                    }
                }
                if (record.isRestored()) {
                    applyBiomeSwap(level, chunk, record);
                }
                record.chunkRevisions().put(chunkLong, record.revision());
                data.setDirty();
            }
        }
    }

    public static void ensureAltar(ServerLevel level, KingdomRecord record, QuarterState quarter) {
        BlockPos pos = quarter.anchorPos();
        BlockState current = level.getBlockState(pos);
        boolean isPalace = quarter == record.palace();
        boolean sealed = isPalace && !record.allOuterQuartersRevived();
        boolean lit = quarter.isRevived();
        if (!(current.getBlock() instanceof OathAltarBlock)) {
            level.setBlock(pos, VaelithBlocks.OATH_ALTAR.get().defaultBlockState()
                    .setValue(OathAltarBlock.LIT, lit)
                    .setValue(OathAltarBlock.SEALED, sealed), Block.UPDATE_ALL);
        } else if (current.getValue(OathAltarBlock.LIT) != lit || current.getValue(OathAltarBlock.SEALED) != sealed) {
            level.setBlock(pos, current.setValue(OathAltarBlock.LIT, lit).setValue(OathAltarBlock.SEALED, sealed), Block.UPDATE_ALL);
        }
        if (level.getBlockEntity(pos) instanceof OathAltarBlockEntity altar) {
            altar.bind(record.kingdomId(), quarter.quarterId());
        }
    }

    public static void applyQuarterPass(ServerLevel level, LevelChunk chunk, QuarterState quarter) {
        ChunkPos cp = chunk.getPos();
        int cMinX = cp.getMinBlockX();
        int cMaxX = cp.getMaxBlockX();
        int cMinZ = cp.getMinBlockZ();
        int cMaxZ = cp.getMaxBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (BoundingBox box : quarter.pieceBounds()) {
            int x0 = Math.max(box.minX(), cMinX);
            int x1 = Math.min(box.maxX(), cMaxX);
            int z0 = Math.max(box.minZ(), cMinZ);
            int z1 = Math.min(box.maxZ(), cMaxZ);
            if (x0 > x1 || z0 > z1) {
                continue;
            }
            for (int x = x0; x <= x1; x++) {
                for (int z = z0; z <= z1; z++) {
                    for (int y = box.minY(); y <= box.maxY(); y++) {
                        pos.set(x, y, z);
                        BlockState state = level.getBlockState(pos);
                        if (state.getBlock() instanceof BrazierBlock && !state.getValue(BrazierBlock.LIT)) {
                            BrazierBlock.light(level, pos.immutable(), null);
                        } else if ((state.getBlock() instanceof CandleBlock || state.getBlock() instanceof CampfireBlock)
                                && state.hasProperty(BlockStateProperties.LIT) && !state.getValue(BlockStateProperties.LIT)) {
                            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, true), Block.UPDATE_ALL);
                        } else if (state.getBlock() instanceof VaultSealBlock && !state.getValue(VaultSealBlock.UNLOCKED)) {
                            VaultSealBlock.unlock(level, pos.immutable());
                        }
                    }
                }
            }
        }
    }

    public static void applyBiomeSwap(ServerLevel level, LevelChunk chunk, KingdomRecord record) {
        ResourceLocation targetId = ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, record.theme() + "_kingdom_restored");
        Holder<Biome> restored = level.registryAccess().registryOrThrow(Registries.BIOME)
                .getHolderOrThrow(ResourceKey.create(Registries.BIOME, targetId));
        BoundingBox cb = record.cavernBounds();
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            int bx = QuartPos.toBlock(x) + 2;
            int by = QuartPos.toBlock(y) + 2;
            int bz = QuartPos.toBlock(z) + 2;
            return cb.isInside(bx, by, bz) ? restored : chunk.getNoiseBiome(x, y, z);
        }, level.getChunkSource().randomState().sampler());
        chunk.setUnsaved(true);
        level.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
    }

    public static boolean resolveEngine(
            ServerLevel level,
            KingdomRecord record,
            QuarterState quarter,
            String engineId,
            EngineStatus status,
            @Nullable UUID boundUuid
    ) {
        EngineProgress progress = quarter.engines().computeIfAbsent(engineId, k -> new EngineProgress());
        if (progress.isResolved()) {
            return false;
        }
        progress.setStatus(status);
        if (boundUuid != null) {
            progress.setBoundEntityUuid(boundUuid);
        }

        boolean allDone = quarter.engines().values().stream().allMatch(EngineProgress::isResolved);
        if (allDone) {
            boolean anyKilled = quarter.engines().values().stream().anyMatch(p -> p.status() == EngineStatus.KILLED);
            boolean anyTamed = quarter.engines().values().stream().anyMatch(p -> p.status() == EngineStatus.TAMED);
            quarter.setResolution(anyKilled && anyTamed ? Resolution.MIXED : (anyTamed ? Resolution.TAMED : Resolution.KILLED));
            quarter.setRevivalStage(2);
            record.incrementRevision();

            for (BoundingBox box : quarter.pieceBounds()) {
                int minCx = box.minX() >> 4;
                int maxCx = box.maxX() >> 4;
                int minCz = box.minZ() >> 4;
                int maxCz = box.maxZ() >> 4;
                for (int cx = minCx; cx <= maxCx; cx++) {
                    for (int cz = minCz; cz <= maxCz; cz++) {
                        LevelChunk loaded = level.getChunkSource().getChunkNow(cx, cz);
                        if (loaded != null) {
                            applyQuarterPass(level, loaded, quarter);
                            record.chunkRevisions().put(loaded.getPos().toLong(), record.revision());
                        }
                    }
                }
            }

            if (level.isLoaded(quarter.anchorPos())) {
                BlockState altarState = level.getBlockState(quarter.anchorPos());
                if (altarState.getBlock() instanceof OathAltarBlock) {
                    level.setBlock(quarter.anchorPos(), altarState.setValue(OathAltarBlock.LIT, true), Block.UPDATE_ALL);
                }
            }

            if (quarter != record.palace() && record.allOuterQuartersRevived() && level.isLoaded(record.palace().anchorPos())) {
                BlockState palaceState = level.getBlockState(record.palace().anchorPos());
                if (palaceState.getBlock() instanceof OathAltarBlock && palaceState.getValue(OathAltarBlock.SEALED)) {
                    level.setBlock(record.palace().anchorPos(), palaceState.setValue(OathAltarBlock.SEALED, false), Block.UPDATE_ALL);
                }
            }

            if (quarter == record.palace() && !record.isRestored()) {
                triggerFullRestoration(level, record);
            }
        }
        KingdomRevivalData.get(level).setDirty();
        return true;
    }

    public static void triggerFullRestoration(ServerLevel level, KingdomRecord record) {
        record.setRestored(true);
        record.incrementRevision();
        BoundingBox cb = record.cavernBounds();
        int minCx = cb.minX() >> 4;
        int maxCx = cb.maxX() >> 4;
        int minCz = cb.minZ() >> 4;
        int maxCz = cb.maxZ() >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk loaded = level.getChunkSource().getChunkNow(cx, cz);
                if (loaded != null) {
                    applyBiomeSwap(level, loaded, record);
                    record.chunkRevisions().put(loaded.getPos().toLong(), record.revision());
                }
            }
        }
        ACTIVE_WAVES.add(new RestorationWave(level, record));
        Component title = Component.translatable("message.vaelith.revival.restored." + record.theme())
                .withStyle(ChatFormatting.GOLD);
        for (ServerPlayer player : level.players()) {
            if (cb.isInside(player.blockPosition())) {
                player.connection.send(new ClientboundSetTitleTextPacket(title));
                level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, 1.0f, 1.0f);
            }
        }
        KingdomRevivalData.get(level).setDirty();
    }

    public static void onEntityDeath(LivingEntity entity, DamageSource source) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        if (!entity.getType().is(EngineRegistry.KINGDOM_ENGINES)) {
            return;
        }
        EngineRegistry.EngineEntry entry = null;
        String taggedId = getTagValue(entity, TAG_ENGINE_ID_PREFIX);
        if (taggedId != null) {
            entry = EngineRegistry.INSTANCE.findById(taggedId);
        }
        if (entry == null) {
            entry = EngineRegistry.INSTANCE.findByEntityType(entity.getType());
        }
        if (entry == null) {
            return;
        }
        Item relic = BuiltInRegistries.ITEM.get(entry.relicItem());
        if (relic != null) {
            entity.spawnAtLocation(new ItemStack(relic));
        }
    }

    @Nullable
    public static Entity spawnFallbackGuardian(ServerLevel level, KingdomRecord record, QuarterState quarter, EngineRegistry.EngineEntry entry) {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(entry.entityType());
        BlockPos pos = quarter.anchorPos().above();
        Entity entity = type.create(level, null, pos, MobSpawnType.EVENT, true, false);
        if (entity == null) {
            return null;
        }
        if (entity instanceof Mob mob) {
            mob.setPersistenceRequired();
        }
        entity.setCustomName(Component.translatable(entry.displayName()));
        entity.addTag(TAG_ENGINE_ID_PREFIX + entry.id());
        entity.addTag(TAG_BOUND_KINGDOM_PREFIX + record.kingdomId());
        entity.addTag(TAG_BOUND_DISTRICT_PREFIX + quarter.quarterId());
        level.addFreshEntity(entity);

        EngineProgress progress = quarter.engines().computeIfAbsent(entry.id(), k -> new EngineProgress());
        progress.setBoundEntityUuid(entity.getUUID());
        KingdomRevivalData.get(level).setDirty();
        return entity;
    }

    public static void onLevelTick(ServerLevel level) {
        Iterator<RestorationWave> it = ACTIVE_WAVES.iterator();
        while (it.hasNext()) {
            RestorationWave wave = it.next();
            if (wave.level != level) {
                continue;
            }
            wave.tick++;
            double radius = (wave.tick / (double) WAVE_TICKS) * 64.0;
            BlockPos c = wave.record.center();
            var particle = "celestial".equals(wave.record.theme()) ? VaelithParticles.MOTE.get() : VaelithParticles.EMBER.get();
            for (int i = 0; i < 12; i++) {
                double angle = (i / 12.0) * Math.PI * 2.0 + wave.tick * 0.1;
                double px = c.getX() + 0.5 + Math.cos(angle) * radius;
                double pz = c.getZ() + 0.5 + Math.sin(angle) * radius;
                level.sendParticles(particle, px, c.getY() + 2.0, pz, 2, 0.2, 0.4, 0.2, 0.02);
            }
            if (wave.tick >= WAVE_TICKS) {
                it.remove();
            }
        }

        if (level.getGameTime() % 20 == 0) {
            KingdomRevivalData data = KingdomRevivalData.get(level);
            for (KingdomRecord record : data.all()) {
                for (QuarterState quarter : record.allQuarters()) {
                    for (EngineProgress prog : quarter.engines().values()) {
                        if (prog.status() != EngineStatus.TAMED || prog.boundEntityUuid() == null) {
                            continue;
                        }
                        Entity e = level.getEntity(prog.boundEntityUuid());
                        if (e instanceof Mob mob && mob.isAlive()) {
                            BlockPos anchor = quarter.anchorPos();
                            if (mob.blockPosition().distSqr(anchor) > 32 * 32) {
                                mob.teleportTo(anchor.getX() + 0.5, anchor.getY() + 1.0, anchor.getZ() + 0.5);
                            } else if (mob.getTarget() == null) {
                                List<Monster> hostiles = level.getEntitiesOfClass(Monster.class, new AABB(anchor).inflate(16));
                                if (!hostiles.isEmpty()) {
                                    mob.setTarget(hostiles.getFirst());
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Nullable
    public static String getTagValue(Entity entity, String prefix) {
        for (String tag : entity.getTags()) {
            if (tag.startsWith(prefix)) {
                return tag.substring(prefix.length());
            }
        }
        return null;
    }
}
