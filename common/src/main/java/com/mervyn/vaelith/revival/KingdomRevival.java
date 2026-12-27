package com.mervyn.vaelith.revival;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BrazierBlock;
import com.mervyn.vaelith.block.LampBlock;
import com.mervyn.vaelith.block.OathAltarBlock;
import com.mervyn.vaelith.block.OathAltarBlockEntity;
import com.mervyn.vaelith.block.VaultSealBlock;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineProgress;
import com.mervyn.vaelith.revival.KingdomRevivalData.EngineStatus;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.revival.KingdomRevivalData.Resolution;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavern;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGlowPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import com.mervyn.vaelith.worldgen.kingdom.Mendable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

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
        if (KingdomLayout.LANDMARK.equals(label)) {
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
        if (!(start.getPieces().get(0) instanceof KingdomCavernPiece cavern)) {
            return null;
        }
        String theme = FolkTheme.Loader.INSTANCE.themeOf(cavern.biome());
        if (theme == null) {
            return null;
        }
        String id = KingdomRevivalData.kingdomId(theme, start.getChunkPos());
        KingdomRevivalData data = KingdomRevivalData.get(level);
        KingdomRecord existing = data.findById(id);
        if (existing != null) {
            return existing;
        }

        BlockPos center = new BlockPos(cavern.centerX(), cavern.floorY(), cavern.centerZ());
        BoundingBox cavernBounds = cavern.getBoundingBox();

        Map<String, List<KingdomBuildingPiece>> grouped = new LinkedHashMap<>();
        for (StructurePiece piece : start.getPieces()) {
            if (piece instanceof KingdomBuildingPiece building) {
                grouped.computeIfAbsent(building.district(), k -> new ArrayList<>()).add(building);
            }
        }
        List<KingdomBuildingPiece> landmark = grouped.remove(KingdomLayout.LANDMARK);
        Map<String, List<Mendable>> parts = start.getPieces().stream().filter(Mendable.class::isInstance).map(Mendable.class::cast).collect(Collectors.groupingBy(Mendable::quarter));
        QuarterState palace = buildQuarterState(KingdomLayout.LANDMARK, theme, landmark, parts.getOrDefault(KingdomLayout.LANDMARK, List.of()));
        if (palace == null) {
            return null;
        }
        Map<String, QuarterState> quarters = new LinkedHashMap<>();
        grouped.forEach((quarterId, buildings) -> {
            QuarterState quarter = buildQuarterState(quarterId, theme, buildings, parts.getOrDefault(quarterId, List.of()));
            if (quarter != null) {
                quarters.put(quarterId, quarter);
            }
        });

        KingdomRecord record = new KingdomRecord(id, theme, center, cavernBounds, palace, quarters);
        data.put(record);
        return record;
    }

    @Nullable
    private static QuarterState buildQuarterState(String quarterId, String theme, List<KingdomBuildingPiece> buildings, List<Mendable> parts) {
        BlockPos altar = buildings.stream().map(KingdomBuildingPiece::altarPos).filter(Objects::nonNull).findFirst().orElse(null);
        if (altar == null) {
            Constants.LOG.error("No building in {} at {} has an altar", quarterId, buildings.get(0).getBoundingBox().getCenter());
            return null;
        }
        String districtType = stripDistrictIndex(quarterId);
        List<BoundingBox> boxes = buildings.stream().map(StructurePiece::getBoundingBox).toList();
        QuarterState qs = new QuarterState(quarterId, districtType, altar, boxes, gather(parts, Mendable::deadLights), gather(parts, Mendable::dryBasins),
                new HashSet<>(gather(parts, Mendable::staysDark)), gather(parts, Mendable::glows), gather(parts, Mendable::moorings));
        EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get(theme, districtType);
        if (mapping != null) {
            for (EngineRegistry.EngineEntry entry : mapping.engines()) {
                qs.engines().put(entry.id(), new EngineProgress());
            }
        }
        return qs;
    }

    private static <T> List<T> gather(List<Mendable> parts, Function<Mendable, List<T>> each) {
        return parts.stream().flatMap(part -> each.apply(part).stream()).toList();
    }

    public static void queueChunk(ServerLevel level, LevelChunk chunk) {
        level.getChunkSource().addRegionTicket(TicketType.UNKNOWN, chunk.getPos(), 0, chunk.getPos());
        level.getServer().tell(new TickTask(0, () -> onChunkLoad(level, chunk)));
    }

    public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        ChunkPos chunkPos = chunk.getPos();
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (entry.getKey().type() == VaelithStructures.KINGDOM.get()) {
                for (long packed : entry.getValue()) {
                    ChunkPos startPos = new ChunkPos(packed);
                    StructureStart start = level.getChunk(startPos.x, startPos.z, ChunkStatus.STRUCTURE_STARTS).getStartForStructure(entry.getKey());
                    if (start != null) {
                        registerFromStructureStart(level, start);
                    }
                }
            }
        }

        KingdomRevivalData data = KingdomRevivalData.get(level);
        if (data.all().isEmpty()) {
            return;
        }
        int minX = chunkPos.getMinBlockX();
        int maxX = chunkPos.getMaxBlockX();
        int minZ = chunkPos.getMinBlockZ();
        int maxZ = chunkPos.getMaxBlockZ();

        for (KingdomRecord record : data.all()) {
            if (!biomeBounds(record).intersects(minX, minZ, maxX, maxZ) && !isLitOutside(record, chunkPos)) {
                continue;
            }
            for (QuarterState q : record.allQuarters()) {
                BlockPos anchor = q.anchorPos();
                if (anchor.getX() >= minX && anchor.getX() <= maxX && anchor.getZ() >= minZ && anchor.getZ() <= maxZ) {
                    ensureAltar(level, record, q);
                }
            }
            refresh(level, chunk, record);
        }
    }

    private static boolean isLitOutside(KingdomRecord record, ChunkPos chunk) {
        return chunk.getChessboardDistance(new ChunkPos(record.center())) <= ChunkStatus.MAX_STRUCTURE_DISTANCE && record.allQuarters().stream().anyMatch(quarter -> quarter.intersectsChunk(chunk));
    }

    private static BoundingBox biomeBounds(KingdomRecord record) {
        return record.cavernBounds().inflatedBy(KingdomCavern.BIOME_EDGE - KingdomCavern.SHELL);
    }

    private static void refresh(ServerLevel level, LevelChunk chunk, KingdomRecord record) {
        long chunkLong = chunk.getPos().toLong();
        if (record.chunkRevisions().getOrDefault(chunkLong, 0) >= record.revision()) {
            return;
        }
        for (QuarterState q : record.allQuarters()) {
            if (q.isRevived() && q.intersectsChunk(chunk.getPos())) {
                applyQuarterPass(level, chunk, q, record.isRestored());
            }
        }
        if (record.isRestored()) {
            applyBiomeSwap(level, chunk, record);
        }
        record.chunkRevisions().put(chunkLong, record.revision());
        KingdomRevivalData.get(level).setDirty();
    }

    public static void refreshLoaded(ServerLevel level, KingdomRecord record) {
        BoundingBox cb = biomeBounds(record);
        Stream<ChunkPos> hall = ChunkPos.rangeClosed(new ChunkPos(cb.minX() >> 4, cb.minZ() >> 4), new ChunkPos(cb.maxX() >> 4, cb.maxZ() >> 4));
        List<LevelChunk> loaded = Stream.concat(hall, record.allQuarters().stream().flatMap(quarter -> quarter.chunks().stream())).distinct()
                .map(at -> level.getChunkSource().getChunkNow(at.x, at.z)).filter(Objects::nonNull).toList();
        loaded.forEach(chunk -> refresh(level, chunk, record));
    }

    public static void ensureAltar(ServerLevel level, KingdomRecord record, QuarterState quarter) {
        FolkTheme theme = FolkTheme.Loader.INSTANCE.get(record.theme());
        if (theme == null) {
            return;
        }
        BlockPos pos = quarter.anchorPos();
        BlockState altar = BuiltInRegistries.BLOCK.get(theme.altar()).defaultBlockState()
                .trySetValue(OathAltarBlock.LIT, quarter.isRevived())
                .trySetValue(OathAltarBlock.SEALED, quarter == record.palace() && !record.allOuterQuartersRevived());
        if (level.getBlockState(pos) != altar) {
            level.setBlock(pos, altar, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        if (level.getBlockEntity(pos) instanceof OathAltarBlockEntity entity) {
            entity.bind(record.kingdomId(), quarter.quarterId());
        }
    }

    public static void applyQuarterPass(ServerLevel level, LevelChunk chunk, QuarterState quarter, boolean restored) {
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
                        if (!quarter.staysDark().contains(pos)) {
                            relight(level, pos, state);
                        }
                        if (state.getBlock() instanceof VaultSealBlock && !state.getValue(VaultSealBlock.UNLOCKED)) {
                            VaultSealBlock.unlock(level, pos.immutable());
                        } else if (restored && state.is(Blocks.SPAWNER)) {
                            // In a chunk that hasn't ticked yet the spawner is still waiting to be made, asking for it takes it off that list
                            chunk.getBlockEntity(pos.immutable());
                            level.removeBlock(pos.immutable(), false);
                        }
                    }
                }
            }
        }
        for (BlockPos light : quarter.deadLights()) {
            if (new ChunkPos(light).equals(cp) && !quarter.staysDark().contains(light)) {
                relight(level, light, level.getBlockState(light));
            }
        }
        for (BlockPos basin : quarter.dryBasins()) {
            if (new ChunkPos(basin).equals(cp) && level.isEmptyBlock(basin)) {
                level.setBlock(basin, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        int stage = quarter.revivalStage() == KingdomRevivalData.REBUILT ? KingdomWearPiece.REBUILT : KingdomWearPiece.REVIVED;
        quarter.glows().stream().filter(glow -> new ChunkPos(glow.pos()).equals(cp)).forEach(glow -> KingdomGlowPiece.turn(level, glow, stage));
        if (stage == KingdomWearPiece.REBUILT) {
            quarter.moorings().removeIf(mooring -> new ChunkPos(mooring.pos()).equals(cp) && mooring.berth(level));
        }
    }

    private static void relight(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof BrazierBlock) {
            if (!state.getValue(BrazierBlock.LIT)) {
                BrazierBlock.flare(level, pos.immutable(), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        } else if ((state.getBlock() instanceof CandleBlock || state.getBlock() instanceof CampfireBlock) && !state.getValue(BlockStateProperties.LIT)
                || LampBlock.canLight(state)) {
            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    public static void applyBiomeSwap(ServerLevel level, LevelChunk chunk, KingdomRecord record) {
        ResourceLocation targetId = new ResourceLocation(Constants.MOD_ID, record.theme() + "_kingdom_restored");
        Holder<Biome> restored = level.registryAccess().registryOrThrow(Registries.BIOME)
                .getHolderOrThrow(ResourceKey.create(Registries.BIOME, targetId));
        ResourceLocation deadId = new ResourceLocation(Constants.MOD_ID, record.theme() + "_kingdom");
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> {
            Holder<Biome> current = chunk.getNoiseBiome(x, y, z);
            return current.is(deadId) ? restored : current;
        }, level.getChunkSource().randomState().sampler());
        chunk.setUnsaved(true);
        level.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
    }

    public static void followBosses(KingdomRecord record, QuarterState quarter) {
        EngineRegistry.DistrictEngines mapping = EngineRegistry.INSTANCE.get(record.theme(), quarter.districtType());
        if (mapping == null || quarter.isRevived()) {
            return;
        }
        Set<String> current = mapping.engines().stream().map(EngineRegistry.EngineEntry::id).collect(Collectors.toSet());
        quarter.engines().entrySet().removeIf(entry -> !entry.getValue().isResolved() && !current.contains(entry.getKey()));
        current.forEach(id -> quarter.engines().computeIfAbsent(id, k -> new EngineProgress()));
    }

    public static boolean resolveEngine(
            ServerLevel level,
            KingdomRecord record,
            QuarterState quarter,
            String engineId,
            EngineStatus status,
            @Nullable UUID boundUuid
    ) {
        followBosses(record, quarter);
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

            quarter.chunks().forEach(chunk -> {
                LevelChunk loaded = level.getChunkSource().getChunkNow(chunk.x, chunk.z);
                if (loaded != null) {
                    applyQuarterPass(level, loaded, quarter, record.isRestored());
                    record.chunkRevisions().put(chunk.toLong(), record.revision());
                }
            });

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
        KingdomRevivalData.get(level).life(level, record);
        refreshLoaded(level, record);
        BoundingBox cb = record.cavernBounds();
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
        EngineRegistry.EngineEntry entry = EngineRegistry.INSTANCE.find(entity);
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
        Entity entity = type.create(level, null, null, pos, MobSpawnType.EVENT, true, false);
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
            FolkTheme theme = FolkTheme.Loader.INSTANCE.get(wave.record.theme());
            if (theme != null && BuiltInRegistries.PARTICLE_TYPE.get(theme.waveParticle()) instanceof ParticleOptions particle) {
                for (int i = 0; i < 12; i++) {
                    double angle = (i / 12.0) * Math.PI * 2.0 + wave.tick * 0.1;
                    double px = c.getX() + 0.5 + Math.cos(angle) * radius;
                    double pz = c.getZ() + 0.5 + Math.sin(angle) * radius;
                    level.sendParticles(particle, px, c.getY() + 2.0, pz, 2, 0.2, 0.4, 0.2, 0.02);
                }
            }
            if (wave.tick >= WAVE_TICKS) {
                it.remove();
            }
        }

        FolkLife.onLevelTick(level);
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
                            } else if (mob.getTarget() == null || !mob.getTarget().isAlive()) {
                                List<Monster> hostiles = level.getEntitiesOfClass(Monster.class, new AABB(anchor).inflate(16),
                                        m -> m != mob && m.isAlive() && !m.getTags().contains(TAG_TAMED));
                                if (!hostiles.isEmpty()) {
                                    mob.setTarget(hostiles.get(0));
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
