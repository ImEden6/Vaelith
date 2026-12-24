package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.Constants;
import com.mervyn.vaelith.block.BedrollBlock;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.FolkTheme.Guest;
import com.mervyn.vaelith.folk.FolkTheme.Job;
import com.mervyn.vaelith.folk.FolkTheme.Lodge;
import com.mervyn.vaelith.folk.FolkTheme.Upkeep;
import com.mervyn.vaelith.folk.Rota.Leg;
import com.mervyn.vaelith.folk.Rota.Worksite;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Town.Stall;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import com.mervyn.vaelith.revival.KingdomRevivalData.QuarterState;
import com.mervyn.vaelith.worldgen.kingdom.KingdomBuildingPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomCavernPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomRoadPiece;
import com.mervyn.vaelith.worldgen.kingdom.KingdomWearPiece;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

public final class FolkLife {

    public static final TagKey<Block> PRODUCE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(Constants.MOD_ID, "market_produce"));
    private static final int HOUSEHOLD = 2;
    private static final int APPEARS_WITHIN = 64;
    private static final int LEAVES_BEYOND = 80;
    private static final int TICK_EVERY = 10;
    private static final int STAND_IN_REACH = 8;
    private static final double BARE_FLOOR = 0.78;
    private static final int NOBODY = -1;

    private final KingdomRecord record;
    private final FolkTheme theme;
    private final Town town;
    private final Rota rota;
    private final String palette;
    private final KingdomFolk[] bodies;
    @Nullable
    private final Works works;
    private final List<Hut> lots;
    private final List<KingdomWearPiece> wear;
    private int desk = NOBODY;

    private FolkLife(KingdomRecord record, FolkTheme theme, Town town, String palette, @Nullable Works works, List<Hut> lots, List<KingdomWearPiece> wear) {
        this.record = record;
        this.theme = theme;
        this.town = town;
        this.rota = new Rota(town, theme, record.folk(), day -> works == null ? Worksite.NONE : works.site(day));
        this.palette = palette;
        this.bodies = new KingdomFolk[record.folk().size()];
        this.works = works;
        this.lots = lots;
        this.wear = wear;
    }

    public Rota rota() {
        return rota;
    }

    public Town town() {
        return town;
    }

    @Nullable
    public Works works() {
        return works;
    }

    @Nullable
    public KingdomFolk body(int who) {
        return bodies[who];
    }

    @Nullable
    public static FolkLife open(ServerLevel level, KingdomRecord record) {
        FolkTheme theme = FolkTheme.Loader.INSTANCE.get(record.theme());
        StructureStart start = theme == null ? null : start(level, record);
        Town town = start == null ? null : Town.of(start.getPieces(), theme, record.stalls());
        if (town == null) {
            return null;
        }
        int rounds = theme.jobs().stream().filter(Job::perQuarter).mapToInt(job -> town.rounds(job.id()).size()).max().orElse(0);
        if (record.folk() == null) {
            record.settle(settle(record.kingdomId(), town, theme));
            KingdomRevival.refreshLoaded(level, record);
        }
        staff(record.folk(), theme, rounds);
        fillDesks(record.folk(), record.kingdomId(), town, theme);
        seatGuests(record.folk(), record.kingdomId(), town, theme);
        if (!record.isCharted()) {
            theme.jobs().stream().flatMap(job -> FolkTrades.INSTANCE.chart(record.theme(), job.id(), level.registryAccess()).stream()).findFirst()
                    .ifPresent(chart -> record.setChart(chart.draw(level, record.center())));
        }
        KingdomRevivalData.get(level).setDirty();
        String palette = start.getPieces().stream().filter(p -> p instanceof KingdomRoadPiece).map(p -> ((KingdomRoadPiece) p).palette()).findFirst().orElseThrow();
        List<StructurePiece> pieces = start.getPieces();
        List<Hut> lots = record.hut() == null ? theme.works().map(works -> lots(pieces, town, works)).orElse(List.of()) : List.of();
        return new FolkLife(record, theme, town, palette, theme.works().isPresent() ? new Works(level, record, theme, pieces, Commission.Loader.INSTANCE) : null, lots,
                pieces.stream().filter(KingdomWearPiece.class::isInstance).map(KingdomWearPiece.class::cast).toList());
    }

    public static List<Hut> lots(List<StructurePiece> pieces, Town town, Upkeep works) {
        KingdomCavernPiece cavern = pieces.stream().filter(KingdomCavernPiece.class::isInstance).map(KingdomCavernPiece.class::cast).findFirst().orElse(null);
        if (cavern == null || works.hut().isEmpty()) {
            return List.of();
        }
        Lodge lodge = works.hut().get();
        List<BoundingBox> roads = pieces.stream().filter(KingdomRoadPiece.class::isInstance).map(StructurePiece::getBoundingBox).toList();
        List<BoundingBox> buildings = pieces.stream().filter(KingdomBuildingPiece.class::isInstance).map(StructurePiece::getBoundingBox).toList();
        BlockPos near = town.work(works.postedBy().getFirst().getFirst()).stream().map(Stop::spot).findFirst().orElse(town.square().getCenter());
        return Hut.plan(town.square(), roads, buildings, town.streets(), pos -> isBare(cavern, pos.getX() - cavern.centerX(), pos.getZ() - cavern.centerZ()), near, lodge.size(), lodge.door());
    }

    private static boolean isBare(KingdomCavernPiece cavern, int dx, int dz) {
        return cavern.cavern().depth(dx, dz) < BARE_FLOOR && !cavern.pillarNear(dx, dz);
    }

    @Nullable
    private static StructureStart start(ServerLevel level, KingdomRecord record) {
        ChunkPos chunk = record.startChunk();
        if (chunk == null) {
            return null;
        }
        return level.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS).getAllStarts().values().stream()
                .filter(start -> start.isValid() && start.getStructure().type() == VaelithStructures.KINGDOM.get())
                .findFirst().orElse(null);
    }

    public static List<Resident> settle(String kingdomId, Town town, FolkTheme theme) {
        RandomSource random = RandomSource.create(kingdomId.hashCode());
        List<String> houses = Util.toShuffledList(theme.houseNames().stream(), random);
        List<String> names = Util.toShuffledList(theme.givenNames().stream(), random);
        List<Town.Place> dwellings = town.places().stream().filter(p -> p.homes().size() >= HOUSEHOLD)
                .limit(Math.min(theme.households(), houses.size())).toList();
        String spare = theme.jobs().getLast().id();
        List<Resident> folk = new ArrayList<>();
        for (int adult = 0; adult < HOUSEHOLD; adult++) {
            for (int i = 0; i < dwellings.size(); i++) {
                folk.add(new Resident(houses.get(i), dwellings.get(i).homes().get(adult), names.get(folk.size() % names.size()), spare, random.nextInt()));
            }
        }
        return folk;
    }

    public static void fillDesks(List<Resident> folk, String kingdomId, Town town, FolkTheme theme) {
        for (Job job : theme.jobs()) {
            if (!job.liveIn()) {
                continue;
            }
            for (Town.Place place : town.places()) {
                if (count(folk, job.id()) >= job.count() || place.homes().isEmpty() || !place.work().containsKey(job.id())
                        || folk.stream().anyMatch(r -> r.home().equals(place.homes().getFirst()))) {
                    continue;
                }
                Stop home = place.homes().getFirst();
                RandomSource random = RandomSource.create(kingdomId.hashCode() * 31L + home.spot().asLong());
                folk.add(new Resident("", home, freeName(folk, theme, random), job.id(), random.nextInt()));
            }
        }
    }

    public static void seatGuests(List<Resident> folk, String kingdomId, Town town, FolkTheme theme) {
        List<Stop> free = town.places().stream().filter(p -> p.homes().size() >= HOUSEHOLD).skip(theme.households()).flatMap(p -> p.homes().stream()).toList();
        for (int i = 0; i < Math.min(theme.guests().size(), free.size()); i++) {
            Guest guest = theme.guests().get(i);
            if (folk.stream().noneMatch(r -> r.job().equals(guest.job()) && r.name().equals(guest.name()))) {
                folk.add(new Resident(guest.house(), free.get(i), guest.name(), guest.job(), kingdomId.hashCode() * 31 + guest.name().hashCode()));
            }
        }
    }

    private static String freeName(List<Resident> folk, FolkTheme theme, RandomSource random) {
        List<String> taken = folk.stream().map(Resident::name).toList();
        List<String> free = theme.givenNames().stream().filter(name -> !taken.contains(name)).toList();
        return Util.getRandom(free.isEmpty() ? theme.givenNames() : free, random);
    }

    public static void staff(List<Resident> folk, FolkTheme theme, int rounds) {
        String spare = theme.jobs().getLast().id();
        for (Job job : theme.jobs()) {
            while (!job.liveIn() && count(folk, job.id()) < job.count() && (hire(folk, spare, job.id()) || hireExtra(folk, theme, job.id()))) {
            }
        }
        for (Job job : theme.jobs()) {
            while (job.perQuarter() && count(folk, job.id()) < rounds && count(folk, job.id()) < count(folk, spare) && hire(folk, spare, job.id())) {
            }
        }
    }

    private static boolean hire(List<Resident> folk, String spare, String job) {
        for (Resident resident : folk) {
            if (resident.job().equals(spare)) {
                resident.takeJob(job);
                return true;
            }
        }
        return false;
    }

    private static boolean hireExtra(List<Resident> folk, FolkTheme theme, String job) {
        return theme.jobs().stream().anyMatch(other -> other.perQuarter() && count(folk, other.id()) > other.count() && hire(folk, other.id(), job));
    }

    private static long count(List<Resident> folk, String job) {
        return folk.stream().filter(r -> r.job().equals(job)).count();
    }

    public static void onLevelTick(ServerLevel level) {
        if (level.getGameTime() % TICK_EVERY != 0) {
            return;
        }
        KingdomRevivalData data = KingdomRevivalData.get(level);
        for (KingdomRecord record : List.copyOf(data.all())) {
            if (!record.isRestored()) {
                continue;
            }
            boolean visited = level.players().stream().anyMatch(p -> record.cavernBounds().inflatedBy(LEAVES_BEYOND).isInside(p.blockPosition()));
            FolkLife life = visited ? data.life(level, record) : data.lifeIfOpen(record);
            if (life != null && !life.layStalls(level)) {
                life.leave();
                data.closeLife(record);
            } else if (life != null) {
                life.tick(level);
                if (life.works != null && life.works.mend(level, () -> life.areBuildersOnTheWay(level))) {
                    life.rota.forget();
                }
            }
        }
    }

    private boolean areBuildersOnTheWay(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) && Arrays.stream(bodies).noneMatch(body -> body != null && body.isHammering())
                && rota.areBuildersOnTheWay(level.getDayTime());
    }

    private void tick(ServerLevel level) {
        long time = level.getDayTime();
        long today = today(level);
        if (works != null && works.startDay(level)) {
            rota.forget();
        }
        layHut(level);
        dressStreets(level);
        for (int who = 0; who < bodies.length; who++) {
            Resident resident = record.folk().get(who);
            layBed(level, resident);
            if (bodies[who] != null && bodies[who].isRemoved()) {
                bodies[who] = null;
            }
            if (resident.isAway() && !movesIn(level, who, today)) {
                continue;
            }
            Leg leg = rota.legAt(who, time);
            KingdomFolk body = bodies[who];
            if (body == null) {
                bodies[who] = appear(level, who, leg, time);
            } else if (!playerNear(level, body.blockPosition(), LEAVES_BEYOND)) {
                body.discard();
                bodies[who] = null;
            } else {
                body.follow(leg, town.streets());
                if (rota.job(who).perQuarter()) {
                    body.tendBraziers();
                }
                putToWork(body, who, today, leg.to());
            }
        }
    }

    private void putToWork(KingdomFolk body, int who, long today, Stop to) {
        int place = works == null ? -1 : works.hut().indexOf(to);
        body.restAt(place < 0 ? null : to, place > 0);
        body.build(rota.isBuilding(who, today, to) ? to : null);
    }

    private boolean layStalls(ServerLevel level) {
        boolean allUp = true;
        for (Stall stall : town.stalls()) {
            BoundingBox box = stall.box();
            if (record.stalls().containsKey(stall.job()) || !level.hasChunksAt(box.minX(), box.minZ(), box.maxX(), box.maxZ())
                    || !level.getEntitiesOfClass(Player.class, AABB.of(box)).isEmpty()) {
                continue;
            }
            Optional<BlockPos> standIn = Optional.empty();
            if (hasRoom(level, box, Set.of())) {
                KingdomBuildingPiece.put(level, stall.template(), box, stall.rotation(), palette);
                stock(level, box, produce());
            } else {
                standIn = Optional.of(standIn(level, stall));
                allUp = false;
            }
            record.stalls().put(stall.job(), standIn);
            KingdomRevivalData.get(level).setDirty();
        }
        return allUp;
    }

    private void layHut(ServerLevel level) {
        if (record.hut() != null || works == null || works.lodge() == null || rota.isCrewless()) {
            return;
        }
        for (Hut lot : lots) {
            BoundingBox box = lot.box();
            BoundingBox room = new BoundingBox(box.minX() - 1, box.minY(), box.minZ() - 1, box.maxX() + 1, box.maxY(), box.maxZ() + 1);
            if (!level.hasChunksAt(room.minX(), room.minZ(), room.maxX(), room.maxZ()) || !level.getEntitiesOfClass(Player.class, AABB.of(room)).isEmpty()) {
                return;
            }
            List<KingdomWearPiece> inTheWay = wear.stream().filter(spot -> spot.getBoundingBox().intersects(room) && stage(spot) < KingdomWearPiece.GONE).toList();
            Set<BlockPos> movable = inTheWay.stream().flatMap(spot -> spot.standing(level, stage(spot)).stream()).collect(Collectors.toSet());
            if (hasRoom(level, room, movable)) {
                inTheWay.forEach(spot -> {
                    spot.clear(level, stage(spot));
                    record.wear().put(spot.at(), KingdomWearPiece.GONE);
                });
                KingdomBuildingPiece.put(level, works.lodge().template(), box, lot.rotation(), palette);
                record.setHut(Optional.of(lot));
                rota.forget();
                KingdomRevivalData.get(level).setDirty();
                return;
            }
        }
        record.setHut(Optional.empty());
        KingdomRevivalData.get(level).setDirty();
    }

    private int stage(KingdomWearPiece spot) {
        return record.wear().getOrDefault(spot.at(), KingdomWearPiece.DEAD);
    }

    private void dressStreets(ServerLevel level) {
        for (KingdomWearPiece spot : wear) {
            QuarterState quarter = record.quarter(spot.quarter());
            int wanted = quarter != null && quarter.revivalStage() == KingdomRevivalData.REBUILT ? KingdomWearPiece.REBUILT : KingdomWearPiece.REVIVED;
            BoundingBox box = spot.getBoundingBox();
            if (stage(spot) >= wanted || !level.hasChunksAt(box.minX(), box.minZ(), box.maxX(), box.maxZ()) || !level.getEntitiesOfClass(Player.class, AABB.of(box)).isEmpty()) {
                continue;
            }
            record.wear().put(spot.at(), spot.dress(level, stage(spot), wanted));
            KingdomRevivalData.get(level).setDirty();
        }
    }

    public static List<Block> produce() {
        Map<String, Block> crates = new LinkedHashMap<>();
        BuiltInRegistries.BLOCK.getTagOrEmpty(PRODUCE).forEach(crate -> crates.putIfAbsent(crate.unwrapKey().orElseThrow().location().getPath(), crate.value()));
        return List.copyOf(crates.values());
    }

    public static void stock(ServerLevel level, BoundingBox box, List<Block> produce) {
        List<Block> crates = Util.toShuffledList(produce.stream(), RandomSource.create(Mth.getSeed(box.minX(), box.minY(), box.minZ())));
        List<BlockPos> bins = BlockPos.betweenClosedStream(box).filter(pos -> level.getBlockState(pos).is(Blocks.COMPOSTER) || level.getBlockState(pos).is(Blocks.PUMPKIN))
                .map(BlockPos::immutable).toList();
        for (int i = 0; i < Math.min(bins.size(), crates.size()); i++) {
            level.setBlockAndUpdate(bins.get(i), crates.get(i).defaultBlockState());
        }
    }

    private static boolean hasRoom(ServerLevel level, BoundingBox box, Set<BlockPos> movable) {
        return BlockPos.betweenClosedStream(box).allMatch(pos -> (level.getBlockState(pos).canBeReplaced() || movable.contains(pos))
                && (pos.getY() > box.minY() || level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)));
    }

    private BlockPos standIn(ServerLevel level, Stall stall) {
        BlockPos stand = stall.stand().spot();
        return BlockPos.betweenClosedStream(stall.box().inflatedBy(STAND_IN_REACH)).filter(pos -> pos.getY() == stand.getY())
                .filter(pos -> (stall.indoors() ? stall.box().isInside(pos) : town.streets().isOpen(pos.getX(), pos.getZ())) && level.isLoaded(pos) && canStand(level, pos))
                .map(BlockPos::immutable).min(Comparator.comparingDouble(stand::distSqr)).orElse(stand);
    }

    private static boolean canStand(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && level.noCollision(VaelithEntities.KINGDOM_FOLK.get().getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
    }

    private void leave() {
        for (int who = 0; who < bodies.length; who++) {
            if (bodies[who] != null) {
                bodies[who].discard();
                bodies[who] = null;
            }
        }
    }

    public MerchantOffers offers(ServerLevel level, int who) {
        Resident resident = record.folk().get(who);
        long today = today(level);
        MerchantOffers offers = new MerchantOffers();
        if (posts(who) && !isDeskTaken(who)) {
            desk = who;
            offers.addAll(works.post());
        }
        int rows = offers.size();
        offers.addAll(FolkTrades.INSTANCE.get(record.theme(), resident.job(), level.registryAccess()));
        if (record.chart() != null) {
            FolkTrades.INSTANCE.chart(record.theme(), resident.job(), level.registryAccess()).ifPresent(chart -> offers.add(chart.offer(record.chart())));
        }
        if (posts(who)) {
            offers.addAll(works.wares());
        }
        for (int i = rows; i < offers.size(); i++) {
            for (int used = resident.used(i - rows, today); used > 0; used--) {
                offers.get(i).increaseUses();
            }
        }
        return offers;
    }

    public boolean posts(int who) {
        return works != null && works.posters(record.folk()).contains(record.folk().get(who).job());
    }

    public boolean isAtDesk(int who) {
        return desk == who;
    }

    private boolean isDeskTaken(int who) {
        return desk != NOBODY && desk != who && bodies[desk] != null && bodies[desk].getTradingPlayer() != null;
    }

    public boolean sold(ServerLevel level, int who, int offer) {
        KingdomRevivalData.get(level).setDirty();
        if (isAtDesk(who)) {
            if (offer < works.rows()) {
                return works.handIn(offer);
            }
            offer -= works.rows();
        }
        record.folk().get(who).use(offer, today(level));
        return false;
    }

    static long today(ServerLevel level) {
        return Math.floorDiv(level.getDayTime(), Rota.DAY);
    }

    private void layBed(ServerLevel level, Resident resident) {
        BlockPos head = resident.home().spot();
        BlockPos foot = head.relative(resident.home().facing());
        if (resident.bedLaid() || !level.isLoaded(head) || !level.isLoaded(foot)) {
            return;
        }
        BlockState bed = BuiltInRegistries.BLOCK.get(theme.bedroll()).defaultBlockState().trySetValue(BedrollBlock.FACING, resident.home().facing());
        if (level.getBlockState(head).isAir() && level.getBlockState(foot).isAir() && bed.canSurvive(level, head)) {
            level.setBlock(head, bed, Block.UPDATE_ALL);
            if (works != null) {
                works.furnish(level, theme, head);
            }
        }
        resident.setBedLaid();
        KingdomRevivalData.get(level).setDirty();
    }

    private boolean movesIn(ServerLevel level, int who, long today) {
        Resident resident = record.folk().get(who);
        if (theme.guests().stream().anyMatch(guest -> guest.job().equals(resident.job()))) {
            return false;
        }
        if (resident.awayUntilDay() > today + theme.awayDays()) {
            resident.leaveUntil(today + theme.awayDays());
            KingdomRevivalData.get(level).setDirty();
        }
        if (resident.awayUntilDay() > today) {
            return false;
        }
        RandomSource random = RandomSource.create(record.kingdomId().hashCode() * 31L + who * 7919L + resident.awayUntilDay());
        resident.moveIn(freeName(record.folk(), theme, random), random.nextInt());
        KingdomRevivalData.get(level).setDirty();
        return true;
    }

    @Nullable
    private KingdomFolk appear(ServerLevel level, int who, Leg leg, long time) {
        List<BlockPos> points = leg.trip().points();
        int at = leg.reached(time);
        if (!playerNear(level, points.get(at), APPEARS_WITHIN)) {
            return null;
        }
        List<Integer> places = new ArrayList<>(IntStream.range(at, points.size()).boxed().toList());
        for (int i = at - 1; i >= 0; i--) {
            places.add(i);
        }
        for (int i : places) {
            BlockPos pos = points.get(i);
            if (!level.isPositionEntityTicking(pos)) {
                return null;
            }
            if (level.noCollision(VaelithEntities.KINGDOM_FOLK.get().getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) {
                KingdomFolk body = VaelithEntities.KINGDOM_FOLK.get().create(level);
                Resident resident = record.folk().get(who);
                body.embody(this, who, resident, theme.houseNames().indexOf(resident.house()));
                body.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360, 0);
                body.walk(leg.trip().from(i), leg.to());
                putToWork(body, who, today(level), leg.to());
                level.addFreshEntity(body);
                return body;
            }
        }
        return null;
    }

    public void died(ServerLevel level, int who) {
        record.folk().get(who).leaveUntil(today(level) + theme.awayDays());
        bodies[who] = null;
        KingdomRevivalData.get(level).setDirty();
    }

    private static boolean playerNear(ServerLevel level, BlockPos pos, int blocks) {
        return level.players().stream().anyMatch(p -> p.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) < blocks * blocks);
    }
}
