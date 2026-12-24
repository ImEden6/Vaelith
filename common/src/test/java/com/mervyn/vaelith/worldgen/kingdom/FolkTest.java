package com.mervyn.vaelith.worldgen.kingdom;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mervyn.vaelith.folk.FolkLife;
import com.mervyn.vaelith.folk.FolkTheme;
import com.mervyn.vaelith.folk.FolkTheme.Lodge;
import com.mervyn.vaelith.folk.FolkTheme.Slot;
import com.mervyn.vaelith.folk.FolkTheme.Spot;
import com.mervyn.vaelith.folk.FolkTheme.Where;
import com.mervyn.vaelith.folk.Hut;
import com.mervyn.vaelith.folk.Resident;
import com.mervyn.vaelith.folk.Rota;
import com.mervyn.vaelith.folk.Rota.Leg;
import com.mervyn.vaelith.folk.Rota.Worksite;
import com.mervyn.vaelith.folk.Streets;
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Town;
import com.mervyn.vaelith.folk.Town.Place;
import com.mervyn.vaelith.folk.Town.Stall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.DistrictSpec;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongFunction;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FolkTest {

    private static final FolkTheme THEME = theme("dominion");
    private static final List<City> CITIES = List.of(new City("dominion", THEME, KingdomPlannerTest::plan), new City("celestial", theme("celestial"), FolkTest::planCelestial));
    private static final int DAY = Rota.DAY;
    private static final int CITADEL = 11;
    private static final String TRADES = "/data/vaelith/vaelith/folk_trades/";

    private record City(String name, FolkTheme theme, LongFunction<KingdomLayout> plan) {

        Town town(long seed) {
            return FolkTest.town(plan.apply(seed), theme);
        }

        List<Resident> settle(long seed, Town town) {
            return FolkTest.settle(name + ":" + seed + ":0", town, theme);
        }
    }

    @Test
    void theSameKingdomGetsTheSamePeople() {
        Town town = town(3);
        List<Resident> folk = settle("dominion:4:-9", town);
        assertEquals(describe(folk), describe(settle("dominion:4:-9", town)));
        assertNotEquals(describe(folk), describe(settle("dominion:4:-8", town)));
        for (int dwellings = 0; dwellings <= 14; dwellings++) {
            List<Resident> some = settle("dominion:4:-9", fewer(town, dwellings));
            int homes = Math.min(dwellings, (int) town.places().stream().filter(p -> p.homes().size() == 2).count());
            List<Resident> housed = some.stream().filter(r -> !r.house().isEmpty()).toList();
            assertEquals(Math.min(11, homes) * 2, housed.size());
            assertEquals(housed.size() / 2, housed.stream().map(Resident::house).distinct().count(), "a house name came twice");
            assertEquals(some.size(), some.stream().map(Resident::name).distinct().count(), "two people share a name");
            assertEquals(some.size(), some.stream().map(Resident::home).distinct().count(), "two people share a bed");
        }
    }

    @Test
    void somebodyTakesTheLoads() {
        for (City city : CITIES) {
            List<List<String>> groups = city.theme().works().orElseThrow().postedBy();
            LongStream.range(0, 400).parallel().forEach(seed -> {
                Town town = city.town(seed);
                List<Resident> folk = city.settle(seed, town);
                List<String> posters = city.theme().works().orElseThrow().posters(folk);
                assertTrue(!posters.isEmpty() && folk.stream().map(Resident::job).toList().containsAll(posters), city.name() + " " + seed + " is missing one of " + posters);
            });
            assertEquals(groups.getLast(), city.theme().works().orElseThrow().posters(city.settle(3, fewer(city.town(3), 0))), city.name() + " without homes");
        }
    }

    @Test
    void jobsFillInOrder() {
        Town town = town(3);
        List<Resident> pair = settle("dominion:1:1", fewer(town, 1));
        assertEquals(List.of("provisioner", "lampkeeper", "archivist"), pair.stream().map(Resident::job).limit(3).toList());
        int rounds = town.rounds("lampkeeper").size();
        List<Resident> folk = settle("dominion:1:1", town);
        assertEquals(rounds, folk.stream().filter(r -> r.job().equals("lampkeeper")).count());
        List<String> before = folk.stream().map(Resident::job).toList();
        FolkLife.staff(folk, THEME, rounds);
        assertEquals(before, folk.stream().map(Resident::job).toList(), "staffing twice moved people about");
    }

    @Test
    void aTownFromBeforeTheMarketGetsItsTraders() {
        List<Resident> folk = settle("dominion:1:1", fewer(town(3), 2));
        List<String> before = List.of("lampkeeper", "lampkeeper", "householder", "householder");
        for (int i = 0; i < before.size(); i++) {
            folk.get(i).takeJob(before.get(i));
        }
        FolkLife.staff(folk, THEME, 3);
        folk = folk.subList(0, 4);
        assertEquals(Set.of("provisioner", "lampkeeper", "chandler", "stonecutter"), new HashSet<>(folk.stream().map(Resident::job).toList()));
    }

    @Test
    void scholarsLiveWhereTheyWork() {
        LongStream.range(0, 400).parallel().forEach(seed -> {
            Town town = town(seed);
            List<Resident> before = FolkLife.settle("dominion:" + seed + ":0", town, THEME);
            FolkLife.staff(before, THEME, town.rounds("lampkeeper").size());
            List<String> were = describe(before);
            List<Resident> folk = settle("dominion:" + seed + ":0", town);
            assertEquals(were, describe(folk.subList(0, before.size())), "seed " + seed + " moved somebody who already lived there");
            List<Resident> scholars = folk.subList(before.size(), folk.size());
            long scriptoria = town.places().stream().filter(p -> p.work().containsKey("copyist")).count();
            assertEquals(1, scholars.stream().filter(r -> r.job().equals("archivist")).count(), "seed " + seed);
            assertEquals(Math.min(2, scriptoria), scholars.stream().filter(r -> r.job().equals("copyist")).count(), "seed " + seed);
            assertEquals(folk.size(), folk.stream().map(Resident::name).distinct().count(), "seed " + seed + " two people share a name");
            assertEquals(folk.size(), folk.stream().map(Resident::home).distinct().count(), "seed " + seed + " two people share a bed");
            Rota rota = new Rota(town, THEME, folk);
            for (Resident scholar : scholars) {
                assertEquals(scholar.name(), scholar.fullName());
                Place own = town.places().stream().filter(p -> p.homes().contains(scholar.home())).findFirst().orElseThrow();
                Set<Stop> desks = new HashSet<>();
                for (long day = 3; day < 5; day++) {
                    desks.add(rota.legAt(folk.indexOf(scholar), day * DAY + 9000).to());
                }
                assertEquals(new HashSet<>(own.work().get(scholar.job())), desks, "seed " + seed + " " + scholar.job());
            }
            FolkLife.fillDesks(folk, "dominion:" + seed + ":0", town, THEME);
            assertEquals(before.size() + scholars.size(), folk.size(), "seed " + seed + " somebody moved in twice");
        });
    }

    @Test
    void thePaleCityAlwaysHasSomebodyInIt() {
        City city = CITIES.getLast();
        LongStream.range(0, 400).parallel().forEach(seed -> {
            Town town = city.town(seed);
            List<Resident> folk = city.settle(seed, town);
            String ctx = "seed " + seed;
            int homes = (int) town.places().stream().filter(p -> p.homes().size() == 2).count();
            assertTrue(homes > 0, ctx + " has no homes");
            assertEquals(Math.min(8, homes) * 2 + 1 + (homes > 8 ? 2 : 0), folk.size(), ctx);
            assertEquals(homes > 8 ? List.of("Joss Brask", "Merrit Brask") : List.of(), folk.stream().filter(r -> r.job().equals("debtor")).map(Resident::fullName).toList(), ctx);
            for (String job : homes > 1 ? List.of("astronomer", "glassblower", "mason", "gardener") : List.of("astronomer", "glassblower", "mason")) {
                assertEquals(1, folk.stream().filter(r -> r.job().equals(job)).count(), ctx + " " + job);
            }
            Rota rota = new Rota(town, city.theme(), folk);
            for (long time = 5 * DAY; time < 6 * DAY; time += 100) {
                long now = time;
                assertTrue(IntStream.range(0, folk.size()).filter(who -> !Set.of("watcher", "debtor").contains(folk.get(who).job())).anyMatch(who -> {
                    Leg leg = rota.legAt(who, now);
                    return !leg.to().equals(folk.get(who).home()) || now < leg.arrives();
                }), ctx + " every trader is in bed at " + now % DAY);
            }
            assertEquals(folk.size(), folk.stream().map(Resident::name).distinct().count(), ctx + " two people share a name");
            assertEquals(folk.size(), folk.stream().map(Resident::home).distinct().count(), ctx + " two people share a bed");
        });
    }

    @Test
    void everythingSaidAndWrittenHasText() {
        JsonObject lang = json("/assets/vaelith/lang/en_us.json");
        List<String> jobs = CITIES.stream().flatMap(city -> city.theme().jobs().stream()).map(FolkTheme.Job::id).toList();
        assertEquals(jobs.size(), new HashSet<>(jobs).size(), "two cities use the same job name");
        for (String job : jobs) {
            for (int line = 0; line < 4; line++) {
                assertTrue(lang.has("folk.vaelith." + job + "." + line), job + " has no line " + line);
            }
        }
        for (City city : CITIES) {
            for (int line = 0; line < 4; line++) {
                assertTrue(lang.has("folk.vaelith.hut." + city.theme().jobs().getLast().id() + "." + line), "the hut in " + city.name() + " has no line " + line);
            }
        }
        for (String seller : List.of("dominion/archivist", "celestial/astronomer")) {
            String chart = json(TRADES + seller + ".json").getAsJsonObject("chart").get("name").getAsString();
            assertTrue(lang.has(chart) && lang.has(chart + ".depth"), "the chart has no name");
        }
        Map<String, List<String>> onSale = new LinkedHashMap<>();
        for (String seller : List.of("dominion/copyist", "celestial/astronomer")) {
            for (JsonElement offer : json(TRADES + seller + ".json").getAsJsonArray("offers")) {
                JsonObject sell = offer.getAsJsonObject().getAsJsonObject("sell");
                if (sell.has("components")) {
                    JsonObject book = sell.getAsJsonObject("components").getAsJsonObject("minecraft:written_book_content");
                    List<String> pages = book.getAsJsonArray("pages").asList().stream()
                            .map(page -> JsonParser.parseString(page.getAsString()).getAsJsonObject().get("translate").getAsString()).toList();
                    pages.forEach(page -> assertTrue(lang.has(page) && lang.get(page).getAsString().length() < 256, page));
                    onSale.put(book.getAsJsonObject("title").get("raw").getAsString() + " by " + book.get("author").getAsString(), pages);
                }
            }
        }
        assertEquals(9, onSale.size());
        for (String name : List.of("lamp_oath", "ledger", "last_entry")) {
            JsonArray functions = json("/data/vaelith/loot_table/books/" + name + ".json").getAsJsonArray("pools").get(0).getAsJsonObject()
                    .getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions");
            JsonObject cover = functions.get(0).getAsJsonObject();
            assertEquals(functions.get(1).getAsJsonObject().getAsJsonArray("pages").asList().stream().map(page -> page.getAsJsonObject().get("translate").getAsString()).toList(),
                    onSale.get(cover.get("title").getAsString() + " by " + cover.get("author").getAsString()), name + " differs from the one in the chests");
        }
    }

    @Test
    void threeStallsFitBesideThePalace() {
        LongStream.range(0, 400).parallel().forEach(seed -> {
            Town town = town(seed);
            BoundingBox hall = StreetsTest.box(KingdomPlannerTest.plan(seed).landmark().rect());
            BoundingBox square = town.square();
            assertEquals(3, town.stalls().size(), "seed " + seed);
            for (Stall stall : town.stalls()) {
                String ctx = "seed " + seed + " " + stall;
                BoundingBox room = stall.box().inflatedBy(3);
                assertTrue(room.minX() > hall.maxX() || room.maxX() < hall.minX() || room.minZ() > hall.maxZ() || room.maxZ() < hall.minZ(), ctx + " too close to the palace");
                assertTrue(room.minX() >= square.minX() && room.maxX() <= square.maxX() && room.minZ() >= square.minZ() && room.maxZ() <= square.maxZ(), ctx + " too close to the edge");
                assertTrue(stall.box().isInside(stall.stand().spot()) && stall.box().isInside(stall.stand().door()), ctx);
                BlockPos ahead = stall.stand().spot().relative(stall.stand().facing(), 5);
                assertTrue(ahead.distSqr(hall.getCenter()) > stall.stand().spot().distSqr(hall.getCenter()), ctx + " faces the palace");
                assertTrue(town.streets().isOpen(ahead.getX(), ahead.getZ()), ctx + " no room for customers");
                assertTrue(town.plaza().stream().noneMatch(stop -> stall.box().isInside(stop.spot())), ctx + " somebody spends the evening in it");
                assertEquals(List.of(stall.stand()), town.work(stall.job()), ctx);
            }
        });
    }

    @Test
    void lampkeepersMissNothingForTwoNights() {
        LongStream.range(0, 400).parallel().forEach(seed -> {
            Town town = town(seed);
            List<Resident> folk = settle("dominion:" + seed + ":0", town);
            Rota rota = new Rota(town, THEME, folk);
            List<List<Stop>> rounds = town.rounds("lampkeeper");
            assertEquals(18, rounds.getFirst().size(), "seed " + seed);
            assertTrue(rounds.getFirst().stream().filter(stop -> stop.door() == null).allMatch(stop -> town.streets().isOpen(stop.spot().getX(), stop.spot().getZ())), "seed " + seed + " a stop is off the plaza");
            List<Integer> keepers = IntStream.range(0, folk.size()).filter(who -> folk.get(who).job().equals("lampkeeper")).boxed().toList();
            for (int i = 0; i < keepers.size(); i++) {
                Set<Stop> reached = new HashSet<>();
                for (long day = 5; day < 7; day++) {
                    for (long time = day * DAY + 13000; time < day * DAY + 23000; time += 20) {
                        Leg leg = rota.legAt(keepers.get(i), time);
                        if (time >= leg.arrives()) {
                            reached.add(leg.to());
                        }
                    }
                    assertTrue(i > 0 || reached.containsAll(rounds.getFirst()), "seed " + seed + " didn't finish the palace");
                }
                assertTrue(reached.containsAll(rounds.get(i)), "seed " + seed + " round " + i + " missed " + rounds.get(i).stream().filter(stop -> !reached.contains(stop)).count());
            }
        });
    }

    @Test
    void nobodyWalksLongerThanHalfTheirSlot() {
        CITIES.forEach(city -> LongStream.range(0, 400).parallel().forEach(seed -> {
            Town town = city.town(seed);
            List<Resident> folk = city.settle(seed, town);
            Rota rota = new Rota(town, city.theme(), folk);
            Set<Stop> beds = new HashSet<>();
            for (int who = 0; who < folk.size(); who++) {
                List<Slot> slots = rota.job(who).schedule();
                for (int i = 0; i < slots.size(); i++) {
                    int lasts = Math.floorMod(slots.get((i + 1) % slots.size()).at() - slots.get(i).at(), DAY);
                    Leg before = rota.legAt(who, 5L * DAY + slots.get(i).at() - 1);
                    Leg leg = rota.legAt(who, 5L * DAY + slots.get(i).at() + Rota.LATEST_START);
                    String ctx = city.name() + " seed " + seed + " " + folk.get(who).job() + " " + slots.get(i).where() + " " + leg.trip().ticks() + " ticks";
                    assertTrue(leg.trip().points().size() > 1 || before.to().spot().equals(leg.to().spot()), ctx + " cut off");
                    assertTrue(leg.trip().ticks() + Rota.LATEST_START < lasts / 2, ctx);
                    if (slots.get(i).where() == Where.PLAZA) {
                        assertTrue(beds.add(leg.to()), ctx + " shares a spot");
                    }
                }
            }
        }));
    }

    @Test
    void everyLegStartsWhereTheLastOneEnded() {
        CITIES.forEach(city -> LongStream.range(0, 6).forEach(seed -> {
            Town town = city.town(seed);
            List<Resident> folk = city.settle(seed, town);
            Rota rota = new Rota(town, city.theme(), folk);
            for (int who = 0; who < folk.size(); who++) {
                Leg last = null;
                int legs = 0;
                for (long time = 3L * DAY; time < 5L * DAY; time += 20) {
                    Leg leg = rota.legAt(who, time);
                    if (last != null && leg.leaves() != last.leaves()) {
                        String ctx = city.name() + " seed " + seed + " person " + who + " at " + time;
                        legs++;
                        assertEquals(last.to().spot(), leg.trip().points().getFirst(), ctx);
                        assertTrue(leg.leaves() >= last.arrives(), ctx + " left before they got there");
                        assertTrue(leg.leaves() <= time, ctx);
                    }
                    last = leg;
                }
                assertTrue(legs >= rota.job(who).schedule().size() * 2 - 1, "person " + who + " only made " + legs + " trips");
            }
        }));
    }

    @Test
    void theClockAloneSaysWhereTheyAre() {
        Town town = town(5);
        List<Resident> folk = settle("dominion:5:0", town);
        Rota steady = new Rota(town, THEME, folk);
        Rota jumpy = new Rota(town, THEME, folk);
        long[] times = {0, 900, 1500, 11000, 13999, 14500, 23500, 9L * DAY + 18000, 10L * DAY, 2L * DAY + 1200, 20, 15000};
        for (int who = 0; who < folk.size(); who++) {
            for (long time : times) {
                steady.legAt(who, time - 3L * DAY);
                Leg leg = jumpy.legAt(who, time);
                assertEquals(new Rota(town, THEME, folk).legAt(who, time).to(), leg.to(), "person " + who + " at " + time);
                assertEquals(steady.legAt(who, time).leaves(), leg.leaves(), "person " + who + " at " + time);
            }
            Leg morning = jumpy.legAt(who, 10L * DAY + 500);
            if (folk.get(who).job().equals("householder")) {
                assertEquals(folk.get(who).home(), morning.to());
                assertEquals(morning.trip().points().size() - 1, morning.reached(10L * DAY + 500), "not home after a night");
                Leg out = jumpy.legAt(who, 10L * DAY + 1000 + Rota.LATEST_START);
                assertEquals(0, out.reached(out.leaves()));
                int half = out.reached(out.leaves() + out.trip().ticks() / 2);
                assertTrue(half > 0 && half < out.trip().points().size() - 1, "halfway is " + half);
            }
        }
    }

    @Test
    void errandsChangeEveryDay() {
        Town town = town(5);
        List<Resident> folk = settle("dominion:5:0", town);
        Rota rota = new Rota(town, THEME, folk);
        int who = IntStream.range(0, folk.size()).filter(i -> folk.get(i).job().equals("householder")).max().orElseThrow();
        for (long day = 0; day < 12; day++) {
            assertNotEquals(rota.legAt(who, day * DAY + 5000).to(), rota.legAt(who, (day + 1) * DAY + 5000).to(), "day " + day);
        }
    }

    @Test
    void buildersGetToTheWallOfEveryBuilding() {
        CITIES.forEach(city -> LongStream.range(0, 400).parallel().forEach(seed -> {
            KingdomLayout layout = city.plan().apply(seed);
            Town town = town(layout, city.theme());
            List<Resident> folk = city.settle(seed, town);
            List<List<Stop>> fronts = fronts(layout, city.theme());
            Rota rota = new Rota(town, city.theme(), folk, day -> new Worksite(fronts.get((int) (day % fronts.size())), Worksite.NOT_YET, List.of()));
            List<Integer> builders = builders(folk, city.theme());
            for (long day = 5; day < 5 + fronts.size(); day++) {
                for (int i = 0; i < Math.min(builders.size(), fronts.get((int) (day % fronts.size())).size()); i++) {
                    Leg leg = rota.legAt(builders.get(i), day * DAY + city.theme().shiftStarts() + Rota.LATEST_START);
                    String ctx = city.name() + " seed " + seed + " day " + day + " builder " + i;
                    assertEquals(fronts.get((int) (day % fronts.size())).get(i), leg.to(), ctx);
                    assertTrue(rota.isBuilding(builders.get(i), day, leg.to()), ctx);
                    assertTrue(leg.trip().points().size() > 1 && leg.trip().ticks() + Rota.LATEST_START < 4750, ctx + " walks " + leg.trip().ticks() + " ticks");
                }
            }
        }));
    }

    @Test
    void theBuildingWaitsForTheFirstBuilder() {
        CITIES.forEach(city -> LongStream.range(0, 100).parallel().forEach(seed -> {
            KingdomLayout layout = city.plan().apply(seed);
            Town town = town(layout, city.theme());
            List<Resident> folk = city.settle(seed, town);
            List<List<Stop>> fronts = fronts(layout, city.theme());
            Worksite site = new Worksite(fronts.get((int) (seed % fronts.size())), Worksite.NOT_YET, List.of());
            Rota rota = new Rota(town, city.theme(), folk, day -> day == 5 ? site : Worksite.NONE);
            List<Integer> builders = builders(folk, city.theme());
            long shift = 5L * DAY + city.theme().shiftStarts();
            long[] arrivals = builders.stream().mapToLong(who -> rota.legAt(who, shift + Rota.LATEST_START).arrives()).sorted().toArray();
            for (long time = shift; time < 6L * DAY + city.theme().shiftStarts() + 1000; time += 10) {
                String ctx = city.name() + " seed " + seed + " at " + time + ", they arrive at " + Arrays.toString(arrivals);
                assertEquals(arrivals.length > 0 && time < arrivals[0], rota.areBuildersOnTheWay(time), ctx);
            }
            if (arrivals.length == 0) {
                return;
            }
            String ctx = city.name() + " seed " + seed;
            assertTrue(rota.areBuildersOnTheWay(shift), ctx + " doesn't wait after the time is set back");
            assertTrue(!new Rota(town, city.theme(), folk).areBuildersOnTheWay(shift), ctx + " waits without a spot at the wall");
            builders.forEach(who -> folk.get(who).leaveUntil(9));
            assertTrue(!rota.areBuildersOnTheWay(shift), ctx + " waits for people who are gone");
        }));
    }

    @Test
    void pickingTheBuildingOnlyMovesTheBuilders() {
        CITIES.forEach(city -> LongStream.range(0, 60).parallel().forEach(seed -> {
            KingdomLayout layout = city.plan().apply(seed);
            Town town = town(layout, city.theme());
            List<Resident> folk = city.settle(seed, town);
            List<List<Stop>> fronts = fronts(layout, city.theme());
            List<Stop> seats = seats(layout, town, city.theme());
            Worksite site = new Worksite(fronts.get((int) (seed % fronts.size())), Worksite.NOT_YET, seats);
            boolean[] picked = new boolean[1];
            Rota running = new Rota(town, city.theme(), folk, day -> day == 5 && !picked[0] ? new Worksite(List.of(), Worksite.NOT_YET, seats) : site);
            Rota opened = new Rota(town, city.theme(), folk, day -> site);
            Leg[] last = new Leg[folk.size()];
            for (long time = 5L * DAY; time < 6L * DAY; time += 20) {
                if (!picked[0] && time >= 5L * DAY + city.theme().shiftStarts()) {
                    picked[0] = true;
                    running.forget();
                }
                for (int who = 0; who < last.length; who++) {
                    String ctx = city.name() + " seed " + seed + " " + folk.get(who).job() + " " + who + " at " + time;
                    Leg leg = running.legAt(who, time);
                    assertTrue(same(leg, opened.legAt(who, time)), ctx + " a kingdom that was just opened says something else");
                    assertTrue(last[who] == null || leg.leaves() == last[who].leaves() || last[who].to().spot().equals(leg.trip().points().getFirst()), ctx + " sets off from somewhere else");
                    last[who] = leg;
                }
            }
        }));
    }

    @Test
    void buildersSpendTheRestOfTheDayInTheHut() {
        CITIES.forEach(city -> LongStream.range(0, 150).parallel().forEach(seed -> {
            KingdomLayout layout = city.plan().apply(seed);
            Town town = town(layout, city.theme());
            List<Resident> folk = city.settle(seed, town);
            List<List<Stop>> fronts = fronts(layout, city.theme());
            List<Stop> wall = fronts.get((int) (seed % fronts.size()));
            List<Stop> seats = seats(layout, town, city.theme());
            long shift = 5L * DAY + city.theme().shiftStarts();
            Rota plain = new Rota(town, city.theme(), folk, day -> new Worksite(wall, Worksite.NOT_YET, seats));
            for (int after : new int[]{-800, 2000, 5000, 8000, 11000}) {
                long done = shift + after;
                long[] known = {Worksite.NOT_YET};
                Rota running = new Rota(town, city.theme(), folk, day -> new Worksite(wall, day == 5 ? known[0] : Worksite.NOT_YET, seats));
                Rota opened = new Rota(town, city.theme(), folk, day -> new Worksite(wall, day == 5 ? done : Worksite.NOT_YET, seats));
                List<Integer> builders = builders(folk, city.theme());
                for (int i = 0; i < builders.size(); i++) {
                    int who = builders.get(i);
                    known[0] = Worksite.NOT_YET;
                    running.forget();
                    Leg last = null;
                    Leg rest = null;
                    for (long time = 5L * DAY; time < 6L * DAY + 2000; time += 20) {
                        String ctx = city.name() + " seed " + seed + " builder " + i + " done " + after + " into the shift, at " + time;
                        if (time >= done && known[0] != done) {
                            known[0] = done;
                            running.forget();
                        }
                        Leg leg = running.legAt(who, time);
                        assertTrue(same(leg, opened.legAt(who, time)), ctx + " a kingdom that was just opened says something else");
                        assertTrue(time >= done || same(leg, plain.legAt(who, time)), ctx + " the plan changed before the wall was done");
                        if (last != null && leg.leaves() != last.leaves()) {
                            assertEquals(last.to().spot(), leg.trip().points().getFirst(), ctx);
                            assertTrue(leg.leaves() >= last.arrives(), ctx + " left before they got there");
                        }
                        if (rest != null && last.to().equals(seats.get(i)) && !leg.to().equals(seats.get(i))) {
                            assertTrue(leg.leaves() - rest.arrives() >= 1000, ctx + " only had " + (leg.leaves() - rest.arrives()) + " ticks");
                        }
                        if (leg.to().equals(seats.get(i))) {
                            rest = leg;
                            assertTrue(leg.leaves() >= done + 100, ctx + " didn't look at the wall");
                        }
                        assertTrue(time != shift + 12500 || leg.to().equals(plain.legAt(who, time).to()), ctx + " has another evening spot");
                        last = leg;
                    }
                    assertTrue(after > 5000 || rest != null, city.name() + " seed " + seed + " builder " + i + " done " + after + " into the shift never went");
                    assertTrue(after < 11000 || rest == null, city.name() + " seed " + seed + " builder " + i + " went in the evening");
                }
            }
        }));
    }

    @Test
    void theHutIsMindedByTurnsWhenTheCityIsDone() {
        CITIES.forEach(city -> LongStream.range(0, 100).parallel().forEach(seed -> {
            KingdomLayout layout = city.plan().apply(seed);
            Town town = town(layout, city.theme());
            List<Resident> folk = city.settle(seed, town);
            List<Stop> seats = seats(layout, town, city.theme());
            Rota rota = new Rota(town, city.theme(), folk, day -> new Worksite(List.of(), Worksite.NOT_YET, seats));
            List<Integer> builders = builders(folk, city.theme());
            for (long day = 6; day < 9; day++) {
                String ctx = city.name() + " seed " + seed + " day " + day;
                long halfway = day * DAY + city.theme().shiftStarts() + 5000;
                List<Integer> inside = IntStream.range(0, folk.size()).filter(who -> seats.contains(rota.legAt(who, halfway).to())).boxed().toList();
                assertEquals(builders.stream().skip(day - 6).limit(1).toList(), inside, ctx);
                assertTrue(inside.isEmpty() || rota.legAt(inside.getFirst(), halfway).to().equals(seats.getFirst()), ctx);
            }
        }));
    }

    private static boolean same(Leg a, Leg b) {
        return a.to().equals(b.to()) && a.leaves() == b.leaves();
    }

    private static List<Integer> builders(List<Resident> folk, FolkTheme theme) {
        return IntStream.range(0, folk.size()).filter(who -> folk.get(who).job().equals(theme.jobs().getLast().id())).limit(3).boxed().toList();
    }

    private static List<List<Stop>> fronts(KingdomLayout layout, FolkTheme theme) {
        List<Lot> lots = new ArrayList<>(layout.lots());
        lots.add(layout.landmark());
        List<List<Stop>> fronts = new ArrayList<>();
        for (Lot lot : lots) {
            String name = name(lot.template());
            theme.works().orElseThrow().builders().entrySet().stream().filter(e -> e.getKey().getPath().endsWith("/" + name) || e.getKey().getPath().endsWith("_" + name)).findFirst()
                    .ifPresent(e -> fronts.add(e.getValue().stream().map(spot -> new Stop(turn(lot, spot.pos()), null, Rotation.values()[lot.turns() & 3].rotate(spot.facing()))).toList()));
        }
        return fronts;
    }

    private static List<Stop> seats(KingdomLayout layout, Town town, FolkTheme theme) {
        Lodge lodge = theme.works().orElseThrow().hut().orElseThrow();
        Hut hut = lots(layout, town, theme).getFirst();
        return lodge.spots().stream().map(spot -> new Stop(hut.toWorld(spot.pos()), hut.toWorld(lodge.door()), hut.rotation().rotate(spot.facing()))).toList();
    }

    @Test
    void everyCityHasRoomForTheHut() {
        CITIES.forEach(city -> LongStream.range(0, 400).parallel().forEach(seed -> {
            KingdomLayout layout = city.plan().apply(seed);
            Town town = town(layout, city.theme());
            List<Hut> lots = lots(layout, town, city.theme());
            assertEquals(lots, lots(layout, town, city.theme()), city.name() + " seed " + seed);
            assertTrue(lots.size() >= 3, city.name() + " seed " + seed + " only has " + lots.size());
            List<Lot> buildings = new ArrayList<>(layout.lots());
            buildings.add(layout.landmark());
            for (Hut hut : lots) {
                String ctx = city.name() + " seed " + seed + " " + hut;
                BoundingBox room = hut.box().inflatedBy(1);
                assertTrue(layout.roads().stream().map(road -> StreetsTest.box(road.rect())).noneMatch(road -> room.intersects(road.minX(), road.minZ(), road.maxX(), road.maxZ())), ctx + " is on a street");
                assertTrue(buildings.stream().map(lot -> StreetsTest.box(lot.rect()).inflatedBy(1)).noneMatch(lot -> room.intersects(lot.minX(), lot.minZ(), lot.maxX(), lot.maxZ())), ctx + " leans on a building");
                assertTrue(lots.stream().noneMatch(other -> other != hut && other.box().intersects(room)), ctx + " overlaps another");
                assertTrue(layout.pillars().stream().allMatch(pillar -> Math.hypot(Math.max(0, Math.max(room.minX() - pillar.x(), pillar.x() - room.maxX())),
                        Math.max(0, Math.max(room.minZ() - pillar.z(), pillar.z() - room.maxZ()))) > pillar.radius() + 3.6), ctx + " is on a pillar");
                assertTrue(BlockPos.betweenClosedStream(room).allMatch(pos -> layout.cavern().floor(pos.getX(), pos.getZ()) == 0 && layout.cavern().depth(pos.getX(), pos.getZ()) < 0.8), ctx + " is on a slope or moss");
                BlockPos door = hut.toWorld(city.theme().works().orElseThrow().hut().orElseThrow().door());
                Direction out = hut.rotation().rotate(Direction.SOUTH);
                assertTrue(hut.box().isInside(door) && !hut.box().isInside(door.relative(out)), ctx + " has its way in at " + door);
                assertTrue(town.streets().isOpen(door.relative(out, 2).getX(), door.relative(out, 2).getZ()), ctx + " faces something");
            }
        }));
    }

    private static List<Hut> lots(KingdomLayout layout, Town town, FolkTheme theme) {
        Lodge lodge = theme.works().orElseThrow().hut().orElseThrow();
        List<Lot> buildings = new ArrayList<>(layout.lots());
        buildings.add(layout.landmark());
        return Hut.plan(town.square(), layout.roads().stream().map(road -> StreetsTest.box(road.rect())).toList(), buildings.stream().map(lot -> StreetsTest.box(lot.rect())).toList(), town.streets(),
                pos -> layout.cavern().depth(pos.getX(), pos.getZ()) < 0.78 && layout.pillars().stream().noneMatch(p -> Math.abs(p.x() - pos.getX()) <= p.radius() + 4 && Math.abs(p.z() - pos.getZ()) <= p.radius() + 4),
                town.work(theme.works().orElseThrow().postedBy().getFirst().getFirst()).getFirst().spot(), lodge.size(), lodge.door());
    }

    private static List<Resident> settle(String id, Town town) {
        return settle(id, town, THEME);
    }

    private static List<Resident> settle(String id, Town town, FolkTheme theme) {
        List<Resident> folk = FolkLife.settle(id, town, theme);
        FolkLife.staff(folk, theme, town.rounds("lampkeeper").size());
        FolkLife.fillDesks(folk, id, town, theme);
        FolkLife.seatGuests(folk, id, town, theme);
        return folk;
    }

    private static List<String> describe(List<Resident> folk) {
        return folk.stream().map(r -> r.fullName() + r.job() + r.look() + r.home()).toList();
    }

    private static Town fewer(Town town, int dwellings) {
        List<Place> places = new ArrayList<>(town.places().stream().filter(p -> p.homes().size() < 2).toList());
        town.places().stream().filter(p -> p.homes().size() == 2).limit(dwellings).forEach(places::add);
        return new Town(town.streets(), town.square(), places, town.stalls(), Map.of());
    }

    static KingdomLayout planCelestial(long seed) {
        JsonObject city = json("/data/vaelith/worldgen/structure/celestial_kingdom.json");
        List<DistrictSpec> districts = city.getAsJsonArray("districts").asList().stream().map(JsonElement::getAsJsonObject).map(d -> new DistrictSpec(
                d.get("name").getAsString(), d.get("weight").getAsInt(), d.getAsJsonArray("buildings").asList().stream().map(FolkTest::template).toList(),
                null, d.has("required") && d.get("required").getAsBoolean())).toList();
        RandomSource random = RandomSource.create(seed * 31 + 7);
        return KingdomPlanner.plan(RandomSource.create(seed), new KingdomPlanner.Input(roll(random, city, "radius"), roll(random, city, "building_budget"),
                roll(random, city, "district_count"), new Template(CITADEL, 1, 35, 44, 35), districts, RoadSet.DEFAULT));
    }

    private static int roll(RandomSource random, JsonObject city, String range) {
        JsonObject limits = city.getAsJsonObject(range);
        return random.nextIntBetweenInclusive(limits.get("min_inclusive").getAsInt(), limits.get("max_inclusive").getAsInt());
    }

    private static Template template(JsonElement building) {
        String path = building.getAsJsonObject().get("template").getAsString();
        Template size = Stream.of(KingdomPlannerTest.BURIAL, KingdomPlannerTest.SHRINE, KingdomPlannerTest.OUTPOST, KingdomPlannerTest.VAULT, KingdomPlannerTest.ROW,
                KingdomPlannerTest.TOWER).filter(t -> path.endsWith("_" + name(t.id())) || path.endsWith("/" + name(t.id()))).findFirst().orElseThrow();
        return new Template(size.id(), building.getAsJsonObject().get("weight").getAsInt(), size.sizeX(), size.sizeY(), size.sizeZ());
    }

    static String name(int template) {
        return template == CITADEL ? "citadel" : KingdomPlannerTest.NAMES.get(template);
    }

    private static Town town(long seed) {
        return town(KingdomPlannerTest.plan(seed), THEME);
    }

    private static Town town(KingdomLayout layout, FolkTheme theme) {
        List<Place> places = new ArrayList<>();
        Set<Integer> quarters = new HashSet<>();
        List<Lot> lots = new ArrayList<>(layout.lots());
        lots.add(layout.landmark());
        List<Stall> stalls = new ArrayList<>();
        for (Lot lot : lots) {
            String name = name(lot.template());
            theme.sites().forEach((id, site) -> {
                if (!id.getPath().endsWith("/" + name) && !id.getPath().endsWith("_" + name)) {
                    return;
                }
                BlockPos door = turn(lot, site.door());
                site.benches().forEach((job, bench) -> stalls.add(new Stall(job, bench.template(), BoundingBox.fromCorners(turn(lot, bench.from()), turn(lot, bench.to())),
                        Rotation.values()[lot.turns() & 3], stops(lot, door, List.of(bench.stand())).getFirst(), true)));
                Map<String, List<Stop>> work = new LinkedHashMap<>();
                site.work().forEach((job, spots) -> work.put(job, stops(lot, door, spots)));
                places.add(new Place(lot == layout.landmark() ? "landmark" : "quarter#" + lot.district(), door, stops(lot, door, site.homes()), work,
                        stops(lot, door, site.visit()), quarters.add(lot.district()) && lot != layout.landmark() && !name.equals("archive") && !name.equals("sanctuary") ? new Stop(door, null) : null));
            });
        }
        Streets streets = StreetsTest.streets(layout);
        theme.market().ifPresent(market -> stalls.addAll(Town.planStalls(streets, StreetsTest.box(layout.landmark().rect()), 1,
                lots.stream().filter(lot -> name(lot.template()).equals("archive")).map(lot -> StreetsTest.box(lot.rect()).getCenter()).findFirst().orElseThrow(),
                market, theme.jobs())));
        return new Town(streets, StreetsTest.box(layout.plaza()), places, stalls, Map.of());
    }

    private static List<Stop> stops(Lot lot, BlockPos door, List<Spot> spots) {
        return spots.stream().map(s -> new Stop(turn(lot, s.pos()), s.outside() ? null : door, Rotation.values()[lot.turns() & 3].rotate(s.facing()))).toList();
    }

    private static BlockPos turn(Lot lot, BlockPos pos) {
        int width = lot.rect().maxX() - lot.rect().minX();
        int depth = lot.rect().maxZ() - lot.rect().minZ();
        int x = pos.getX();
        int z = pos.getZ();
        return switch (lot.turns() & 3) {
            case 1 -> new BlockPos(lot.rect().minX() + width - z, 1, lot.rect().minZ() + x);
            case 2 -> new BlockPos(lot.rect().minX() + width - x, 1, lot.rect().minZ() + depth - z);
            case 3 -> new BlockPos(lot.rect().minX() + z, 1, lot.rect().minZ() + depth - x);
            default -> new BlockPos(lot.rect().minX() + x, 1, lot.rect().minZ() + z);
        };
    }

    private static FolkTheme theme(String name) {
        return FolkTheme.CODEC.parse(JsonOps.INSTANCE, json("/data/vaelith/vaelith/kingdom_folk/" + name + ".json")).getOrThrow();
    }

    private static JsonObject json(String path) {
        return JsonParser.parseReader(new InputStreamReader(FolkTest.class.getResourceAsStream(path), StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
