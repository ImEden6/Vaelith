package com.mervyn.vaelith.folk;

import com.mervyn.vaelith.folk.FolkTheme.Job;
import com.mervyn.vaelith.folk.FolkTheme.Slot;
import com.mervyn.vaelith.folk.FolkTheme.Where;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongFunction;
import java.util.stream.IntStream;

public final class Rota {

    public static final int DAY = 24000;
    public static final int LATEST_START = 400;
    private static final int PAUSE = 100;
    private static final int WORTH_IT = 1000;

    public record Worksite(List<Stop> wall, long done, List<Stop> hut) {

        public static final long NOT_YET = Long.MAX_VALUE;
        public static final Worksite NONE = new Worksite(List.of(), NOT_YET, List.of());
    }

    public record Leg(Trip trip, Stop to, long leaves) {

        public int reached(long time) {
            return trip.reachedAfter(Math.max(0, time - leaves));
        }

        public long arrives() {
            return leaves + trip.ticks();
        }

        private Leg later(long ticks) {
            return ticks == 0 ? this : new Leg(trip, to, leaves + ticks);
        }
    }

    private record Shift(long starts, Leg before, List<Leg> legs, boolean round) {

        Leg legAt(long time) {
            if (time < legs.get(0).leaves()) {
                return before;
            }
            if (legs.size() == 1 || time < legs.get(1).leaves()) {
                return legs.get(0);
            }
            if (!round) {
                return Iterables.getLast(legs);
            }
            long again = legs.get(1).leaves();
            long loop = Iterables.getLast(legs).arrives() + PAUSE - again;
            long rounds = (time - again) / loop * loop;
            Leg leg = legs.get(1);
            for (int i = 2; i < legs.size() && legs.get(i).leaves() <= time - rounds; i++) {
                leg = legs.get(i);
            }
            return leg.later(rounds);
        }
    }

    private final Town town;
    private final List<Resident> folk;
    private final List<Job> jobs;
    private final Shift[] shifts;
    private final Map<Long, Stop[]> evenings = new HashMap<>();
    private final LongFunction<Worksite> sites;
    private final Job spare;
    private final int shiftStarts;

    public Rota(Town town, FolkTheme theme, List<Resident> folk) {
        this(town, theme, folk, day -> Worksite.NONE);
    }

    public Rota(Town town, FolkTheme theme, List<Resident> folk, LongFunction<Worksite> sites) {
        this.town = town;
        this.folk = folk;
        this.jobs = folk.stream().map(r -> theme.job(r.job())).toList();
        this.shifts = new Shift[folk.size()];
        this.sites = sites;
        this.spare = Iterables.getLast(theme.jobs());
        this.shiftStarts = theme.shiftStarts();
    }

    public Leg legAt(int who, long dayTime) {
        long time = dayTime - lateness(who);
        long day = Math.floorDiv(time, DAY);
        List<Slot> schedule = jobs.get(who).schedule();
        int slot = schedule.size() - 1;
        while (slot >= 0 && day * DAY + schedule.get(slot).at() > time) {
            slot--;
        }
        if (slot < 0) {
            slot = schedule.size() - 1;
            day--;
        }
        if (shifts[who] == null || shifts[who].starts() != day * DAY + schedule.get(slot).at()) {
            shifts[who] = shift(who, day, slot, true);
        }
        return shifts[who].legAt(time).later(lateness(who));
    }

    public Job job(int who) {
        return jobs.get(who);
    }

    public boolean isCrewless() {
        return !jobs.contains(spare);
    }

    public void forget() {
        IntStream.range(0, shifts.length).filter(who -> jobs.get(who) == spare).forEach(who -> shifts[who] = null);
        evenings.clear();
    }

    private static int lateness(int who) {
        return who * 37 % LATEST_START;
    }

    private Shift shift(int who, long day, int slot, boolean lookBack) {
        List<Slot> schedule = jobs.get(who).schedule();
        long starts = day * DAY + schedule.get(slot).at();
        int slotBefore = slot == 0 ? schedule.size() - 1 : slot - 1;
        long dayBefore = slot == 0 ? day - 1 : day;
        List<Stop> were = stops(who, schedule.get(slotBefore).where(), dayBefore);
        Leg before = new Leg(new Trip(List.of(were.get(0).spot())), were.get(0), starts);
        boolean built = schedule.get(slotBefore).where() == Where.WORK && site(who, dayBefore) != null;
        if ((were.size() > 1 || built) && lookBack) {
            before = shift(who, dayBefore, slotBefore, false).legAt(starts);
        }
        List<Stop> stops = stops(who, schedule.get(slot).where(), day);
        List<Leg> legs = new ArrayList<>();
        legs.add(leg(before.to(), stops.get(0), Math.max(starts, before.arrives())));
        if (stops.size() > 1) {
            for (int i = 1; i <= stops.size(); i++) {
                legs.add(leg(stops.get(i - 1), stops.get(i % stops.size()), Iterables.getLast(legs).arrives() + PAUSE));
            }
        } else if (schedule.get(slot).where() == Where.WORK && site(who, day) != null) {
            knockOff(who, day, slot, legs);
        }
        return new Shift(starts, before, legs, stops.size() > 1);
    }

    private void knockOff(int who, long day, int slot, List<Leg> legs) {
        Worksite works = sites.apply(day);
        int place = place(who);
        if (works.done() == Worksite.NOT_YET || place >= works.hut().size()) {
            return;
        }
        List<Slot> schedule = jobs.get(who).schedule();
        long ends = slot + 1 < schedule.size() ? day * DAY + schedule.get(slot + 1).at() : (day + 1) * DAY + schedule.get(0).at();
        Leg wall = legs.get(0);
        Leg off = leg(wall.to(), works.hut().get(place), Math.max(works.done(), wall.arrives()) + PAUSE);
        if (off.arrives() + WORTH_IT <= ends) {
            legs.add(off);
        }
    }

    private int place(int who) {
        return jobs.get(who) == spare ? (int) IntStream.range(0, who).filter(i -> jobs.get(i) == spare).count() : -1;
    }

    private Leg leg(Stop from, Stop to, long leaves) {
        Trip trip = from.spot().equals(to.spot()) ? null : town.streets().trip(from, to);
        return new Leg(trip == null ? new Trip(List.of(to.spot())) : trip, to, leaves);
    }

    private List<Stop> stops(int who, Where where, long day) {
        return switch (where) {
            case HOME -> List.of(folk.get(who).home());
            case PLAZA -> List.of(evening(day)[who]);
            case WORK -> work(who, day);
        };
    }

    private List<Stop> work(int who, long day) {
        Job job = jobs.get(who);
        if (job.liveIn()) {
            List<Stop> desks = town.desks(folk.get(who).home(), job.id());
            return List.of(desks.isEmpty() ? errand(who, day) : desks.get((int) Math.floorMod(day, desks.size())));
        }
        List<List<Stop>> rounds = job.perQuarter() ? town.rounds(job.id()) : List.of(town.work(job.id()));
        int mine = (int) IntStream.range(0, who).filter(i -> jobs.get(i) == job).count();
        List<Stop> stops = rounds.get(mine % rounds.size());
        if (stops.isEmpty()) {
            return List.of(errand(who, day));
        }
        return job.perQuarter() && day % 2 != 0 ? Lists.reverse(stops) : stops;
    }

    public boolean isBuilding(int who, long day, Stop at) {
        return at.equals(site(who, day));
    }

    public boolean areBuildersOnTheWay(long dayTime) {
        long day = Math.floorDiv(dayTime, DAY);
        List<Integer> builders = IntStream.range(0, jobs.size()).filter(who -> site(who, day) != null && !folk.get(who).isAway()).boxed().toList();
        return !builders.isEmpty() && builders.stream().allMatch(who -> isOnTheWay(who, day, dayTime));
    }

    private boolean isOnTheWay(int who, long day, long dayTime) {
        Leg leg = legAt(who, dayTime);
        return isBuilding(who, day, leg.to()) ? leg.arrives() > dayTime : leg.leaves() < day * DAY + shiftStarts + lateness(who);
    }

    @Nullable
    private Stop site(int who, long day) {
        int mine = place(who);
        List<Stop> wall = mine < 0 ? List.of() : sites.apply(day).wall();
        return mine >= 0 && mine < wall.size() ? wall.get(mine) : null;
    }

    private Stop errand(int who, long day) {
        Stop site = site(who, day);
        if (site != null) {
            return site;
        }
        Worksite works = sites.apply(day);
        if (works.wall().isEmpty() && !works.hut().isEmpty() && place(who) == Math.floorMod(day, works.hut().size())) {
            return works.hut().get(0);
        }
        List<Stop> errands = town.errands();
        int turn = (int) Math.floorMod(who + day, Math.max(errands.size(), folk.size()));
        return turn < errands.size() ? errands.get(turn) : town.plaza().get(turn % town.plaza().size());
    }

    private Stop[] evening(long day) {
        if (evenings.size() > 4) {
            evenings.clear();
        }
        return evenings.computeIfAbsent(day, d -> {
            List<Stop> plaza = town.plaza();
            boolean[] taken = new boolean[plaza.size()];
            Stop[] evening = new Stop[folk.size()];
            for (int who : IntStream.range(0, evening.length).boxed().sorted(Comparator.comparing(i -> jobs.get(i) == spare)).toList()) {
                if (jobs.get(who).schedule().stream().noneMatch(slot -> slot.where() == Where.PLAZA)) {
                    continue;
                }
                Stop from = jobs.get(who).liveIn() ? work(who, d).get(0) : errand(who, d);
                List<Integer> free = IntStream.range(0, taken.length).filter(i -> !taken[i]).boxed()
                        .sorted(Comparator.comparingDouble(i -> plaza.get(i).spot().distSqr(from.spot())))
                        .limit(Math.max(1, taken.length / 4)).toList();
                int spot = who % taken.length;
                if (!free.isEmpty()) {
                    int anywhere = free.get((int) Math.floorMod(who * 7 + d * 3, free.size()));
                    spot = free.stream().filter(i -> taken[i ^ 1]).findFirst().orElse(anywhere);
                }
                taken[spot] = true;
                evening[who] = plaza.get(spot);
            }
            return evening;
        });
    }
}
