package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.block.BedrollBlock;
import com.mervyn.vaelith.entity.KingdomFolk;
import com.mervyn.vaelith.folk.FolkTheme.Job;
import com.mervyn.vaelith.folk.Rota.Leg;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.registry.VaelithBlocks;
import com.mervyn.vaelith.registry.VaelithEntities;
import com.mervyn.vaelith.registry.VaelithStructures;
import com.mervyn.vaelith.revival.KingdomRevival;
import com.mervyn.vaelith.revival.KingdomRevivalData;
import com.mervyn.vaelith.revival.KingdomRevivalData.KingdomRecord;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

public final class FolkLife {

    private static final int HOUSEHOLD = 2;
    private static final int APPEARS_WITHIN = 64;
    private static final int LEAVES_BEYOND = 80;
    private static final int TICK_EVERY = 10;

    private final KingdomRecord record;
    private final FolkTheme theme;
    private final Town town;
    private final Rota rota;
    private final KingdomFolk[] bodies;

    private FolkLife(KingdomRecord record, FolkTheme theme, Town town) {
        this.record = record;
        this.theme = theme;
        this.town = town;
        this.rota = new Rota(town, theme, record.folk());
        this.bodies = new KingdomFolk[record.folk().size()];
    }

    public Rota rota() {
        return rota;
    }

    public Town town() {
        return town;
    }

    @Nullable
    public KingdomFolk body(int who) {
        return bodies[who];
    }

    @Nullable
    public static FolkLife open(ServerLevel level, KingdomRecord record) {
        FolkTheme theme = FolkTheme.Loader.INSTANCE.get(record.theme());
        StructureStart start = theme == null ? null : start(level, record);
        Town town = start == null ? null : Town.of(start.getPieces(), theme);
        if (town == null) {
            return null;
        }
        int rounds = theme.jobs().stream().filter(Job::perQuarter).mapToInt(job -> town.rounds(job.id()).size()).max().orElse(0);
        if (record.folk() == null) {
            record.settle(settle(record.kingdomId(), town, theme));
            staff(record.folk(), theme, rounds);
            KingdomRevivalData.get(level).setDirty();
            KingdomRevival.refreshLoaded(level, record);
        } else {
            staff(record.folk(), theme, rounds);
        }
        return new FolkLife(record, theme, town);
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

    public static void staff(List<Resident> folk, FolkTheme theme, int rounds) {
        String spare = theme.jobs().getLast().id();
        for (Job job : theme.jobs()) {
            while (count(folk, job.id()) < job.count() && hire(folk, spare, job.id())) {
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
            if (life != null) {
                life.tick(level);
            }
        }
    }

    private void tick(ServerLevel level) {
        long time = level.getDayTime();
        long today = Math.floorDiv(time, Rota.DAY);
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
            }
        }
    }

    private void layBed(ServerLevel level, Resident resident) {
        BlockPos head = resident.home().spot();
        BlockPos foot = head.relative(resident.home().facing());
        if (resident.bedLaid() || !level.isLoaded(head) || !level.isLoaded(foot)) {
            return;
        }
        BlockState bed = VaelithBlocks.BEDROLL.get().defaultBlockState().setValue(BedrollBlock.FACING, resident.home().facing());
        if (level.getBlockState(head).isAir() && level.getBlockState(foot).isAir() && bed.canSurvive(level, head)) {
            level.setBlock(head, bed, Block.UPDATE_ALL);
        }
        resident.setBedLaid();
        KingdomRevivalData.get(level).setDirty();
    }

    private boolean movesIn(ServerLevel level, int who, long today) {
        Resident resident = record.folk().get(who);
        if (resident.awayUntilDay() > today + theme.awayDays()) {
            resident.leaveUntil(today + theme.awayDays());
            KingdomRevivalData.get(level).setDirty();
        }
        if (resident.awayUntilDay() > today) {
            return false;
        }
        RandomSource random = RandomSource.create(record.kingdomId().hashCode() * 31L + who * 7919L + resident.awayUntilDay());
        List<String> taken = record.folk().stream().map(Resident::name).toList();
        List<String> free = theme.givenNames().stream().filter(name -> !taken.contains(name)).toList();
        resident.moveIn(Util.getRandom(free.isEmpty() ? theme.givenNames() : free, random), random.nextInt());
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
                level.addFreshEntity(body);
                return body;
            }
        }
        return null;
    }

    public void died(ServerLevel level, int who) {
        record.folk().get(who).leaveUntil(Math.floorDiv(level.getDayTime(), Rota.DAY) + theme.awayDays());
        bodies[who] = null;
        KingdomRevivalData.get(level).setDirty();
    }

    private static boolean playerNear(ServerLevel level, BlockPos pos, int blocks) {
        return level.players().stream().anyMatch(p -> p.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) < blocks * blocks);
    }
}
