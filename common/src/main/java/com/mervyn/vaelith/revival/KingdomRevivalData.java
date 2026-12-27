package com.mervyn.vaelith.revival;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.folk.Chart;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Resident;
import com.mervyn.vaelith.worldgen.kingdom.Glow;
import com.mervyn.vaelith.worldgen.kingdom.Mooring;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class KingdomRevivalData extends SavedData {

    public static final String DATA_NAME = "vaelith_kingdom_revival";
    public static final int POPULATED = 3;
    public static final int REBUILT = 4;

    public enum Resolution {
        NONE, KILLED, TAMED, MIXED
    }

    public enum EngineStatus {
        PENDING, KILLED, TAMED
    }

    public static final class EngineProgress {
        private EngineStatus status;
        @Nullable
        private UUID boundEntityUuid;

        public EngineProgress() {
            this(EngineStatus.PENDING, null);
        }

        public EngineProgress(EngineStatus status, @Nullable UUID boundEntityUuid) {
            this.status = status;
            this.boundEntityUuid = boundEntityUuid;
        }

        public EngineStatus status() {
            return status;
        }

        public void setStatus(EngineStatus status) {
            this.status = status;
        }

        @Nullable
        public UUID boundEntityUuid() {
            return boundEntityUuid;
        }

        public void setBoundEntityUuid(@Nullable UUID boundEntityUuid) {
            this.boundEntityUuid = boundEntityUuid;
        }

        public boolean isResolved() {
            return status != EngineStatus.PENDING;
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Status", status.name());
            if (boundEntityUuid != null) {
                tag.putUUID("BoundUuid", boundEntityUuid);
            }
            return tag;
        }

        public static EngineProgress load(CompoundTag tag) {
            EngineStatus status = EngineStatus.valueOf(tag.getString("Status"));
            UUID uuid = tag.hasUUID("BoundUuid") ? tag.getUUID("BoundUuid") : null;
            return new EngineProgress(status, uuid);
        }
    }

    public static final class QuarterState {
        private final String quarterId;
        private final String districtType;
        private final BlockPos anchorPos;
        private final List<BoundingBox> pieceBounds;
        private final List<BlockPos> deadLights;
        private final List<BlockPos> dryBasins;
        private final Set<BlockPos> staysDark;
        private final List<Glow> glows;
        private final List<Mooring> moorings;
        private int revivalStage;
        private Resolution resolution;
        private final Map<String, EngineProgress> engines;

        public QuarterState(String quarterId, String districtType, BlockPos anchorPos, List<BoundingBox> pieceBounds) {
            this(quarterId, districtType, anchorPos, pieceBounds, List.of());
        }

        public QuarterState(String quarterId, String districtType, BlockPos anchorPos, List<BoundingBox> pieceBounds, List<BlockPos> deadLights) {
            this(quarterId, districtType, anchorPos, pieceBounds, deadLights, List.of());
        }

        public QuarterState(String quarterId, String districtType, BlockPos anchorPos, List<BoundingBox> pieceBounds, List<BlockPos> deadLights, List<BlockPos> dryBasins) {
            this(quarterId, districtType, anchorPos, pieceBounds, deadLights, dryBasins, Set.of(), List.of(), List.of());
        }

        public QuarterState(String quarterId, String districtType, BlockPos anchorPos, List<BoundingBox> pieceBounds, List<BlockPos> deadLights, List<BlockPos> dryBasins,
                            Set<BlockPos> staysDark, List<Glow> glows, List<Mooring> moorings) {
            this(quarterId, districtType, anchorPos, new ArrayList<>(pieceBounds), deadLights, dryBasins, staysDark, glows, new ArrayList<>(moorings), 0, Resolution.NONE, new LinkedHashMap<>());
        }

        private QuarterState(String quarterId, String districtType, BlockPos anchorPos, List<BoundingBox> pieceBounds, List<BlockPos> deadLights, List<BlockPos> dryBasins,
                             Set<BlockPos> staysDark, List<Glow> glows, List<Mooring> moorings, int revivalStage, Resolution resolution, Map<String, EngineProgress> engines) {
            this.quarterId = quarterId;
            this.districtType = districtType;
            this.anchorPos = anchorPos;
            this.pieceBounds = pieceBounds;
            this.deadLights = deadLights;
            this.dryBasins = dryBasins;
            this.staysDark = staysDark;
            this.glows = glows;
            this.moorings = moorings;
            this.revivalStage = revivalStage;
            this.resolution = resolution;
            this.engines = engines;
        }

        public String quarterId() {
            return quarterId;
        }

        public String districtType() {
            return districtType;
        }

        public BlockPos anchorPos() {
            return anchorPos;
        }

        public List<BoundingBox> pieceBounds() {
            return pieceBounds;
        }

        public List<BlockPos> deadLights() {
            return deadLights;
        }

        public List<BlockPos> dryBasins() {
            return dryBasins;
        }

        public Set<BlockPos> staysDark() {
            return staysDark;
        }

        public List<Glow> glows() {
            return glows;
        }

        public List<Mooring> moorings() {
            return moorings;
        }

        private Stream<BlockPos> loose() {
            return Stream.of(deadLights.stream(), dryBasins.stream(), glows.stream().map(Glow::pos), moorings.stream().map(Mooring::pos)).flatMap(cells -> cells);
        }

        public int revivalStage() {
            return revivalStage;
        }

        public void setRevivalStage(int revivalStage) {
            this.revivalStage = revivalStage;
        }

        public Resolution resolution() {
            return resolution;
        }

        public void setResolution(Resolution resolution) {
            this.resolution = resolution;
        }

        public Map<String, EngineProgress> engines() {
            return engines;
        }

        public boolean isRevived() {
            return revivalStage >= 2;
        }

        public boolean contains(BlockPos pos) {
            for (BoundingBox box : pieceBounds) {
                if (box.isInside(pos)) {
                    return true;
                }
            }
            return false;
        }

        public boolean intersectsChunk(ChunkPos chunk) {
            int minX = chunk.getMinBlockX();
            int maxX = chunk.getMaxBlockX();
            int minZ = chunk.getMinBlockZ();
            int maxZ = chunk.getMaxBlockZ();
            for (BoundingBox box : pieceBounds) {
                if (box.maxX() >= minX && box.minX() <= maxX && box.maxZ() >= minZ && box.minZ() <= maxZ) {
                    return true;
                }
            }
            return loose().anyMatch(pos -> new ChunkPos(pos).equals(chunk));
        }

        public Set<ChunkPos> chunks() {
            Set<ChunkPos> chunks = new HashSet<>();
            loose().forEach(pos -> chunks.add(new ChunkPos(pos)));
            pieceBounds.forEach(box -> ChunkPos.rangeClosed(new ChunkPos(new BlockPos(box.minX(), 0, box.minZ())), new ChunkPos(new BlockPos(box.maxX(), 0, box.maxZ())))
                    .forEach(chunks::add));
            return chunks;
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("QuarterId", quarterId);
            tag.putString("DistrictType", districtType);
            tag.putInt("AnchorX", anchorPos.getX());
            tag.putInt("AnchorY", anchorPos.getY());
            tag.putInt("AnchorZ", anchorPos.getZ());
            ListTag boxes = new ListTag();
            for (BoundingBox b : pieceBounds) {
                boxes.add(writeBox(b));
            }
            tag.put("PieceBounds", boxes);
            tag.putLongArray("DeadLights", deadLights.stream().mapToLong(BlockPos::asLong).toArray());
            tag.putLongArray("DryBasins", dryBasins.stream().mapToLong(BlockPos::asLong).toArray());
            tag.putLongArray("StaysDark", staysDark.stream().mapToLong(BlockPos::asLong).toArray());
            tag.put("Glows", Glow.CODEC.listOf().encodeStart(NbtOps.INSTANCE, glows).getOrThrow(false, Constants.LOG::error));
            tag.put("Moorings", Mooring.CODEC.listOf().encodeStart(NbtOps.INSTANCE, moorings).getOrThrow(false, Constants.LOG::error));
            tag.putInt("RevivalStage", revivalStage);
            tag.putString("Resolution", resolution.name());
            CompoundTag engTag = new CompoundTag();
            for (var entry : engines.entrySet()) {
                engTag.put(entry.getKey(), entry.getValue().save());
            }
            tag.put("Engines", engTag);
            return tag;
        }

        public static QuarterState load(CompoundTag tag) {
            String quarterId = tag.getString("QuarterId");
            String districtType = tag.getString("DistrictType");
            BlockPos anchor = new BlockPos(tag.getInt("AnchorX"), tag.getInt("AnchorY"), tag.getInt("AnchorZ"));
            List<BoundingBox> boxes = new ArrayList<>();
            ListTag boxList = tag.getList("PieceBounds", Tag.TAG_COMPOUND);
            for (int i = 0; i < boxList.size(); i++) {
                boxes.add(readBox(boxList.getCompound(i)));
            }
            List<BlockPos> deadLights = Arrays.stream(tag.getLongArray("DeadLights")).mapToObj(BlockPos::of).toList();
            List<BlockPos> dryBasins = Arrays.stream(tag.getLongArray("DryBasins")).mapToObj(BlockPos::of).toList();
            Set<BlockPos> staysDark = Arrays.stream(tag.getLongArray("StaysDark")).mapToObj(BlockPos::of).collect(Collectors.toSet());
            List<Glow> glows = Glow.CODEC.listOf().parse(NbtOps.INSTANCE, tag.getList("Glows", Tag.TAG_COMPOUND)).getOrThrow(false, Constants.LOG::error);
            List<Mooring> moorings = new ArrayList<>(Mooring.CODEC.listOf().parse(NbtOps.INSTANCE, tag.getList("Moorings", Tag.TAG_COMPOUND)).getOrThrow(false, Constants.LOG::error));
            int stage = tag.getInt("RevivalStage");
            Resolution res = Resolution.valueOf(tag.getString("Resolution"));
            Map<String, EngineProgress> engines = new LinkedHashMap<>();
            CompoundTag engTag = tag.getCompound("Engines");
            for (String key : engTag.getAllKeys()) {
                engines.put(key, EngineProgress.load(engTag.getCompound(key)));
            }
            return new QuarterState(quarterId, districtType, anchor, boxes, deadLights, dryBasins, staysDark, glows, moorings, stage, res, engines);
        }
    }

    public static final class WorkOrder {
        private final String quarterId;
        private final String file;
        private int loads;
        private final Set<Integer> mended = new TreeSet<>();
        private boolean finished;

        public WorkOrder(String quarterId, String file) {
            this.quarterId = quarterId;
            this.file = file;
        }

        public String quarterId() {
            return quarterId;
        }

        public String file() {
            return file;
        }

        public int loads() {
            return loads;
        }

        public void addLoad() {
            loads++;
        }

        public Set<Integer> mended() {
            return mended;
        }

        public boolean isFinished() {
            return finished;
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("Quarter", quarterId);
            tag.putString("File", file);
            tag.putInt("Loads", loads);
            tag.putIntArray("Mended", List.copyOf(mended));
            tag.putBoolean("Finished", finished);
            return tag;
        }

        public static WorkOrder load(CompoundTag tag) {
            WorkOrder order = new WorkOrder(tag.getString("Quarter"), tag.getString("File"));
            order.loads = tag.getInt("Loads");
            for (int building : tag.getIntArray("Mended")) {
                order.mended.add(building);
            }
            order.finished = tag.getBoolean("Finished");
            return order;
        }
    }

    public static final class KingdomRecord {
        private final String kingdomId;
        private final String theme;
        private final BlockPos center;
        private final BoundingBox cavernBounds;
        private boolean restored;
        private int revision;
        private final QuarterState palace;
        private final Map<String, QuarterState> quarters;
        private final Map<Long, Integer> chunkRevisions;
        private final List<WorkOrder> commissions = new ArrayList<>();
        private final NavigableMap<Long, String> sites = new TreeMap<>();
        private final Map<Long, Long> doneAt = new HashMap<>();
        @Nullable
        private List<Resident> folk;
        private final Map<String, Optional<BlockPos>> stalls = new LinkedHashMap<>();
        private boolean charted;
        @Nullable
        private Chart.Drawn chart;
        @Nullable
        private Optional<Hut> hut;
        private int taken;
        private final Map<BlockPos, Integer> wear = new HashMap<>();

        public KingdomRecord(String kingdomId, String theme, BlockPos center, BoundingBox cavernBounds,
                             QuarterState palace, Map<String, QuarterState> quarters) {
            this(kingdomId, theme, center, cavernBounds, false, 0, palace, new LinkedHashMap<>(quarters), new HashMap<>());
        }

        private KingdomRecord(String kingdomId, String theme, BlockPos center, BoundingBox cavernBounds,
                              boolean restored, int revision, QuarterState palace, Map<String, QuarterState> quarters,
                              Map<Long, Integer> chunkRevisions) {
            this.kingdomId = kingdomId;
            this.theme = theme;
            this.center = center;
            this.cavernBounds = cavernBounds;
            this.restored = restored;
            this.revision = revision;
            this.palace = palace;
            this.quarters = quarters;
            this.chunkRevisions = chunkRevisions;
        }

        public String kingdomId() {
            return kingdomId;
        }

        public String theme() {
            return theme;
        }

        public BlockPos center() {
            return center;
        }

        public BoundingBox cavernBounds() {
            return cavernBounds;
        }

        public boolean isRestored() {
            return restored;
        }

        public void setRestored(boolean restored) {
            this.restored = restored;
        }

        public int revision() {
            return revision;
        }

        public void incrementRevision() {
            this.revision++;
        }

        public QuarterState palace() {
            return palace;
        }

        public Map<String, QuarterState> quarters() {
            return quarters;
        }

        public Map<Long, Integer> chunkRevisions() {
            return chunkRevisions;
        }

        public List<WorkOrder> commissions() {
            return commissions;
        }

        @Nullable
        public WorkOrder commission(String quarterId, String file) {
            return commissions.stream().filter(order -> order.quarterId.equals(quarterId) && order.file.equals(file)).findFirst().orElse(null);
        }

        public void finish(WorkOrder order) {
            order.finished = true;
            commissions.remove(order);
            commissions.add((int) commissions.stream().filter(WorkOrder::isFinished).count(), order);
        }

        public Map<BlockPos, Integer> wear() {
            return wear;
        }

        public NavigableMap<Long, String> sites() {
            return sites;
        }

        public Map<Long, Long> doneAt() {
            return doneAt;
        }

        @Nullable
        public List<Resident> folk() {
            return folk;
        }

        public Map<String, Optional<BlockPos>> stalls() {
            return stalls;
        }

        public boolean isCharted() {
            return charted;
        }

        @Nullable
        public Chart.Drawn chart() {
            return chart;
        }

        public void setChart(@Nullable Chart.Drawn chart) {
            this.chart = chart;
            this.charted = true;
        }

        @Nullable
        public Optional<Hut> hut() {
            return hut;
        }

        public void setHut(Optional<Hut> hut) {
            this.hut = hut;
        }

        public int taken() {
            return taken;
        }

        public void setTaken(int taken) {
            this.taken = taken;
        }

        public void settle(List<Resident> folk) {
            this.folk = folk;
            allQuarters().forEach(q -> q.setRevivalStage(POPULATED));
            incrementRevision();
        }

        @Nullable
        public ChunkPos startChunk() {
            String[] parts = kingdomId.split(":");
            if (parts.length != 3) {
                return null;
            }
            return new ChunkPos(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
        }

        @Nullable
        public QuarterState quarter(String quarterId) {
            if (palace.quarterId().equals(quarterId)) {
                return palace;
            }
            return quarters.get(quarterId);
        }

        public List<QuarterState> allQuarters() {
            List<QuarterState> all = new ArrayList<>(quarters.size() + 1);
            all.addAll(quarters.values());
            all.add(palace);
            return all;
        }

        public boolean allOuterQuartersRevived() {
            for (QuarterState q : quarters.values()) {
                if (!q.isRevived()) {
                    return false;
                }
            }
            return !quarters.isEmpty();
        }

        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("KingdomId", kingdomId);
            tag.putString("Theme", theme);
            tag.putInt("CenterX", center.getX());
            tag.putInt("CenterY", center.getY());
            tag.putInt("CenterZ", center.getZ());
            tag.put("CavernBounds", writeBox(cavernBounds));
            tag.putBoolean("Restored", restored);
            tag.putInt("Revision", revision);
            tag.put("Palace", palace.save());
            ListTag qList = new ListTag();
            for (QuarterState q : quarters.values()) {
                qList.add(q.save());
            }
            tag.put("Quarters", qList);
            ListTag revList = new ListTag();
            for (var entry : chunkRevisions.entrySet()) {
                CompoundTag r = new CompoundTag();
                r.putLong("Chunk", entry.getKey());
                r.putInt("Rev", entry.getValue());
                revList.add(r);
            }
            tag.put("ChunkRevisions", revList);
            ListTag orders = new ListTag();
            commissions.forEach(order -> orders.add(order.save()));
            tag.put("Commissions", orders);
            ListTag siteList = new ListTag();
            sites.forEach((day, place) -> {
                CompoundTag s = new CompoundTag();
                s.putLong("Day", day);
                s.putString("Place", place);
                if (doneAt.containsKey(day)) {
                    s.putLong("Done", doneAt.get(day));
                }
                siteList.add(s);
            });
            tag.put("Sites", siteList);
            if (folk != null) {
                ListTag folkList = new ListTag();
                folk.forEach(r -> folkList.add(r.save()));
                tag.put("Folk", folkList);
            }
            ListTag stallList = new ListTag();
            stalls.forEach((job, standIn) -> {
                CompoundTag s = new CompoundTag();
                s.putString("Job", job);
                standIn.ifPresent(pos -> s.putLong("StandIn", pos.asLong()));
                stallList.add(s);
            });
            tag.put("Stalls", stallList);
            ListTag wearList = new ListTag();
            wear.forEach((at, stage) -> {
                CompoundTag w = new CompoundTag();
                w.putLong("At", at.asLong());
                w.putInt("Stage", stage);
                wearList.add(w);
            });
            tag.put("Wear", wearList);
            tag.putBoolean("Charted", charted);
            if (chart != null) {
                tag.put("Chart", chart.save());
            }
            if (hut != null) {
                CompoundTag h = new CompoundTag();
                hut.ifPresent(stands -> {
                    h.put("Box", writeBox(stands.box()));
                    h.putString("Rot", stands.rotation().name());
                    h.putInt("Taken", taken);
                });
                tag.put("Hut", h);
            }
            return tag;
        }

        public static KingdomRecord load(CompoundTag tag) {
            String id = tag.getString("KingdomId");
            String theme = tag.getString("Theme");
            BlockPos center = new BlockPos(tag.getInt("CenterX"), tag.getInt("CenterY"), tag.getInt("CenterZ"));
            BoundingBox bounds = readBox(tag.getCompound("CavernBounds"));
            boolean restored = tag.getBoolean("Restored");
            int revision = tag.getInt("Revision");
            QuarterState palace = QuarterState.load(tag.getCompound("Palace"));
            Map<String, QuarterState> quarters = new LinkedHashMap<>();
            ListTag qList = tag.getList("Quarters", Tag.TAG_COMPOUND);
            for (int i = 0; i < qList.size(); i++) {
                QuarterState q = QuarterState.load(qList.getCompound(i));
                quarters.put(q.quarterId(), q);
            }
            Map<Long, Integer> chunkRevs = new HashMap<>();
            ListTag revList = tag.getList("ChunkRevisions", Tag.TAG_COMPOUND);
            for (int i = 0; i < revList.size(); i++) {
                CompoundTag r = revList.getCompound(i);
                chunkRevs.put(r.getLong("Chunk"), r.getInt("Rev"));
            }
            KingdomRecord record = new KingdomRecord(id, theme, center, bounds, restored, revision, palace, quarters, chunkRevs);
            tag.getList("Commissions", Tag.TAG_COMPOUND).forEach(order -> record.commissions.add(WorkOrder.load((CompoundTag) order)));
            ListTag siteList = tag.getList("Sites", Tag.TAG_COMPOUND);
            for (int i = 0; i < siteList.size(); i++) {
                CompoundTag s = siteList.getCompound(i);
                record.sites.put(s.getLong("Day"), s.getString("Place"));
                if (s.contains("Done")) {
                    record.doneAt.put(s.getLong("Day"), s.getLong("Done"));
                }
            }
            if (tag.contains("Folk")) {
                record.folk = new ArrayList<>();
                tag.getList("Folk", Tag.TAG_COMPOUND).forEach(r -> record.folk.add(Resident.load((CompoundTag) r)));
            }
            ListTag stallList = tag.getList("Stalls", Tag.TAG_COMPOUND);
            for (int i = 0; i < stallList.size(); i++) {
                CompoundTag s = stallList.getCompound(i);
                record.stalls.put(s.getString("Job"), s.contains("StandIn") ? Optional.of(BlockPos.of(s.getLong("StandIn"))) : Optional.empty());
            }
            ListTag wearList = tag.getList("Wear", Tag.TAG_COMPOUND);
            for (int i = 0; i < wearList.size(); i++) {
                CompoundTag w = wearList.getCompound(i);
                record.wear.put(BlockPos.of(w.getLong("At")), w.getInt("Stage"));
            }
            record.charted = tag.getBoolean("Charted");
            record.chart = tag.contains("Chart") ? Chart.Drawn.load(tag.getCompound("Chart")) : null;
            if (tag.contains("Hut")) {
                CompoundTag h = tag.getCompound("Hut");
                record.hut = h.isEmpty() ? Optional.empty() : Optional.of(new Hut(readBox(h.getCompound("Box")), Rotation.valueOf(h.getString("Rot"))));
                record.taken = h.getInt("Taken");
            }
            return record;
        }
    }

    private final Map<String, KingdomRecord> kingdoms = new LinkedHashMap<>();
    private final Map<KingdomRecord, Optional<FolkLife>> lives = new HashMap<>();

    public static String kingdomId(String theme, ChunkPos startChunk) {
        return theme + ":" + startChunk.x + ":" + startChunk.z;
    }

    public static KingdomRevivalData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(
                KingdomRevivalData::load, KingdomRevivalData::new,
                DATA_NAME
        );
    }

    public Collection<KingdomRecord> all() {
        return kingdoms.values();
    }

    @Nullable
    public KingdomRecord findById(String kingdomId) {
        return kingdoms.get(kingdomId);
    }

    public void put(KingdomRecord record) {
        kingdoms.put(record.kingdomId(), record);
        setDirty();
    }

    @Nullable
    public FolkLife life(ServerLevel level, KingdomRecord record) {
        if (!lives.containsKey(record)) {
            lives.put(record, Optional.ofNullable(FolkLife.open(level, record)));
        }
        return lives.get(record).orElse(null);
    }

    public void closeLife(KingdomRecord record) {
        lives.remove(record);
    }

    @Nullable
    public FolkLife lifeIfOpen(KingdomRecord record) {
        return lives.getOrDefault(record, Optional.empty()).orElse(null);
    }

    @Nullable
    public KingdomRecord findAt(BlockPos pos) {
        for (KingdomRecord r : kingdoms.values()) {
            if (r.cavernBounds().isInside(pos)) {
                return r;
            }
        }
        return null;
    }

    public record QuarterMatch(KingdomRecord kingdom, QuarterState quarter) {
    }

    @Nullable
    public QuarterMatch findQuarterAt(BlockPos pos) {
        for (KingdomRecord r : kingdoms.values()) {
            if (!r.cavernBounds().isInside(pos)) {
                continue;
            }
            for (QuarterState q : r.allQuarters()) {
                if (q.contains(pos)) {
                    return new QuarterMatch(r, q);
                }
            }
        }
        return null;
    }

    @Nullable
    public KingdomRecord findNearest(BlockPos pos, String district) {
        KingdomRecord best = null;
        double bestDist = Double.MAX_VALUE;
        for (KingdomRecord r : kingdoms.values()) {
            if (r.allQuarters().stream().noneMatch(q -> q.districtType().equals(district))) {
                continue;
            }
            double d = r.center().distSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = r;
            }
        }
        return best;
    }

    public boolean isRestoredAt(BlockPos pos) {
        KingdomRecord r = findAt(pos);
        return r != null && r.isRestored();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        for (KingdomRecord record : kingdoms.values()) {
            list.add(record.save());
        }
        tag.put("Kingdoms", list);
        return tag;
    }

    public static KingdomRevivalData load(CompoundTag tag) {
        KingdomRevivalData data = new KingdomRevivalData();
        ListTag list = tag.getList("Kingdoms", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            KingdomRecord record = KingdomRecord.load(list.getCompound(i));
            data.kingdoms.put(record.kingdomId(), record);
        }
        return data;
    }

    private static CompoundTag writeBox(BoundingBox b) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("MinX", b.minX());
        tag.putInt("MinY", b.minY());
        tag.putInt("MinZ", b.minZ());
        tag.putInt("MaxX", b.maxX());
        tag.putInt("MaxY", b.maxY());
        tag.putInt("MaxZ", b.maxZ());
        return tag;
    }

    private static BoundingBox readBox(CompoundTag tag) {
        return new BoundingBox(
                tag.getInt("MinX"), tag.getInt("MinY"), tag.getInt("MinZ"),
                tag.getInt("MaxX"), tag.getInt("MaxY"), tag.getInt("MaxZ")
        );
    }
}
