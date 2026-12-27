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
import com.mervyn.vaelith.folk.Streets.Stop;
import com.mervyn.vaelith.folk.Town;
import com.mervyn.vaelith.folk.Town.Place;
import com.mervyn.vaelith.folk.Town.Stall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FolkTest {

    private static final FolkTheme THEME = FolkCity.theme("dominion");
    private static final List<FolkTheme> THEMES = List.of(THEME, FolkCity.theme("celestial"));
    private static final int DAY = Rota.DAY;
    private static final String TRADES = "/data/vaelith/vaelith/folk_trades/";

    static List<Resident> settle(FolkCity city, Town town) {
        return settle(city.name() + ":" + city.seed() + ":0", town, city.theme());
    }

    private static Town town(int seed) {
        return FolkCity.dominion().get(seed).town();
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
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            FolkTheme.Upkeep works = city.theme().works().orElseThrow();
            List<String> posters = works.posters(folk);
            assertTrue(!posters.isEmpty() && folk.stream().map(Resident::job).toList().containsAll(posters), city + " is missing one of " + posters);
            assertEquals(works.postedBy().get(works.postedBy().size() - 1), works.posters(settle(city, fewer(town, 0))), city + " without homes");
        });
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
        FolkCity.dominion().parallelStream().forEach(city -> {
            long seed = city.seed();
            Town town = city.town();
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
        FolkCity.celestial().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            String ctx = city.toString();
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
    void everythingSaidAndWrittenHasText() throws CommandSyntaxException {
        JsonObject lang = FolkCity.json("/assets/vaelith/lang/en_us.json");
        List<String> jobs = THEMES.stream().flatMap(theme -> theme.jobs().stream()).map(FolkTheme.Job::id).toList();
        assertEquals(jobs.size(), new HashSet<>(jobs).size(), "two cities use the same job name");
        for (String job : jobs) {
            for (int line = 0; line < 4; line++) {
                assertTrue(lang.has("folk.vaelith." + job + "." + line), job + " has no line " + line);
            }
        }
        for (FolkTheme theme : THEMES) {
            for (int line = 0; line < 4; line++) {
                assertTrue(lang.has("folk.vaelith.hut." + theme.jobs().get(theme.jobs().size() - 1).id() + "." + line), "the hut of " + theme.jobs().get(theme.jobs().size() - 1).id() + " has no line " + line);
            }
        }
        for (String seller : List.of("dominion/archivist", "celestial/astronomer")) {
            String chart = FolkCity.json(TRADES + seller + ".json").getAsJsonObject("chart").get("name").getAsString();
            assertTrue(lang.has(chart) && lang.has(chart + ".depth"), "the chart has no name");
        }
        Map<String, List<String>> onSale = new LinkedHashMap<>();
        for (String seller : List.of("dominion/copyist", "celestial/astronomer")) {
            for (JsonElement offer : FolkCity.json(TRADES + seller + ".json").getAsJsonArray("offers")) {
                JsonObject sell = offer.getAsJsonObject().getAsJsonObject("sell");
                if (sell.has("tag")) {
                    JsonObject book = sell.getAsJsonObject("tag");
                    List<String> pages = book.getAsJsonArray("pages").asList().stream()
                            .map(page -> JsonParser.parseString(page.getAsString()).getAsJsonObject().get("translate").getAsString()).toList();
                    pages.forEach(page -> assertTrue(lang.has(page) && lang.get(page).getAsString().length() < 256, page));
                    onSale.put(book.get("title").getAsString() + " by " + book.get("author").getAsString(), pages);
                }
            }
        }
        assertEquals(9, onSale.size());
        for (String name : List.of("lamp_oath", "ledger", "last_entry")) {
            CompoundTag book = TagParser.parseTag(FolkCity.json("/data/vaelith/loot_tables/books/" + name + ".json").getAsJsonArray("pools").get(0).getAsJsonObject()
                    .getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("functions").get(0).getAsJsonObject().get("tag").getAsString());
            assertEquals(book.getList("pages", Tag.TAG_STRING).stream().map(page -> JsonParser.parseString(page.getAsString()).getAsJsonObject().get("translate").getAsString()).toList(),
                    onSale.get(book.getString("title") + " by " + book.getString("author")), name + " differs from the one in the chests");
        }
    }

    @Test
    void threeStallsFitOnTheMarket() {
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            BoundingBox square = town.square();
            assertEquals(3, town.stalls().size(), city.toString());
            for (Stall stall : town.stalls()) {
                String ctx = city + " " + stall;
                BoundingBox box = stall.box();
                assertTrue(box.minX() >= square.minX() && box.maxX() <= square.maxX() && box.minZ() >= square.minZ() && box.maxZ() <= square.maxZ(), ctx + " is off the square");
                assertEquals(square.minY(), box.minY(), ctx);
                ListTag size = FolkCity.template(stall.template()).getList("size", Tag.TAG_INT);
                assertEquals(new Vec3i(size.getInt(0), size.getInt(1), size.getInt(2)), new Vec3i(box.getXSpan(), box.getYSpan(), box.getZSpan()), ctx + " isn't as big as its template");
                assertTrue(box.isInside(stall.stand().spot()) && box.isInside(stall.stand().door()), ctx);
                BlockPos ahead = stall.stand().spot().relative(stall.stand().facing(), 5);
                assertTrue(town.streets().isOpen(ahead), ctx + " no room for customers");
                assertTrue(town.plaza().stream().noneMatch(stop -> box.isInside(stop.spot())), ctx + " somebody spends the evening in it");
                assertTrue(town.stalls().stream().noneMatch(other -> other != stall && other.box().inflatedBy(1).intersects(box)), ctx + " leans on another");
                assertEquals(List.of(stall.stand()), town.work(stall.job()), ctx);
                assertTrue(folk.stream().filter(who -> who.job().equals(stall.job())).allMatch(who -> town.streets().trip(who.home(), stall.stand()) != null), ctx + " can't be walked to");
            }
        });
    }

    @Test
    void lampkeepersMissNothingForTwoNights() {
        FolkCity.dominion().parallelStream().forEach(city -> {
            long seed = city.seed();
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            Rota rota = new Rota(town, THEME, folk);
            List<List<Stop>> rounds = town.rounds("lampkeeper");
            assertEquals(18, rounds.get(0).size(), "seed " + seed);
            assertTrue(rounds.get(0).stream().filter(stop -> stop.door() == null).allMatch(stop -> town.streets().isOpen(stop.spot())), "seed " + seed + " a stop is off the plaza");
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
                    assertTrue(i > 0 || reached.containsAll(rounds.get(0)), "seed " + seed + " didn't finish the palace");
                }
                assertTrue(reached.containsAll(rounds.get(i)), "seed " + seed + " round " + i + " missed " + rounds.get(i).stream().filter(stop -> !reached.contains(stop)).count());
            }
        });
    }

    @Test
    void nobodyWalksLongerThanHalfTheirSlot() {
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            Rota rota = new Rota(town, city.theme(), folk);
            Set<Stop> beds = new HashSet<>();
            for (int who = 0; who < folk.size(); who++) {
                List<Slot> slots = rota.job(who).schedule();
                for (int i = 0; i < slots.size(); i++) {
                    int lasts = Math.floorMod(slots.get((i + 1) % slots.size()).at() - slots.get(i).at(), DAY);
                    Leg before = rota.legAt(who, 5L * DAY + slots.get(i).at() - 1);
                    Leg leg = rota.legAt(who, 5L * DAY + slots.get(i).at() + Rota.LATEST_START);
                    String ctx = city + " " + folk.get(who).job() + " " + slots.get(i).where() + " " + leg.trip().ticks() + " ticks";
                    assertTrue(leg.trip().points().size() > 1 || before.to().spot().equals(leg.to().spot()), ctx + " cut off");
                    assertTrue(leg.trip().ticks() + Rota.LATEST_START < lasts / 2, ctx);
                    if (slots.get(i).where() == Where.PLAZA) {
                        assertTrue(beds.add(leg.to()), ctx + " shares a spot");
                    }
                }
            }
        });
    }

    @Test
    void everyLegStartsWhereTheLastOneEnded() {
        FolkCity.planned().stream().filter(city -> city.seed() < 6).forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            Rota rota = new Rota(town, city.theme(), folk);
            for (int who = 0; who < folk.size(); who++) {
                Leg last = null;
                int legs = 0;
                for (long time = 3L * DAY; time < 5L * DAY; time += 5) {
                    Leg leg = rota.legAt(who, time);
                    if (last != null && leg.leaves() != last.leaves()) {
                        String ctx = city + " person " + who + " at " + time;
                        legs++;
                        assertEquals(last.to().spot(), leg.trip().points().get(0), ctx);
                        assertTrue(leg.leaves() >= last.arrives(), ctx + " left before they got there");
                        assertTrue(leg.leaves() <= time, ctx);
                    }
                    last = leg;
                }
                assertTrue(legs >= rota.job(who).schedule().size() * 2 - 1, "person " + who + " only made " + legs + " trips");
            }
        });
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
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            List<List<Stop>> fronts = fronts(city);
            Rota rota = new Rota(town, city.theme(), folk, day -> new Worksite(fronts.get((int) (day % fronts.size())), Worksite.NOT_YET, List.of()));
            List<Integer> builders = builders(folk, city.theme());
            for (long day = 5; day < 5 + fronts.size(); day++) {
                for (int i = 0; i < Math.min(builders.size(), fronts.get((int) (day % fronts.size())).size()); i++) {
                    Leg leg = rota.legAt(builders.get(i), day * DAY + city.theme().shiftStarts() + Rota.LATEST_START);
                    String ctx = city + " day " + day + " builder " + i;
                    assertEquals(fronts.get((int) (day % fronts.size())).get(i), leg.to(), ctx);
                    assertTrue(rota.isBuilding(builders.get(i), day, leg.to()), ctx);
                    assertTrue(leg.trip().points().size() > 1 && leg.trip().ticks() + Rota.LATEST_START < 4750, ctx + " walks " + leg.trip().ticks() + " ticks");
                }
            }
        });
    }

    @Test
    void theBuildingWaitsForTheFirstBuilder() {
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            List<List<Stop>> fronts = fronts(city);
            Worksite site = new Worksite(fronts.get((int) (city.seed() % fronts.size())), Worksite.NOT_YET, List.of());
            Rota rota = new Rota(town, city.theme(), folk, day -> day == 5 ? site : Worksite.NONE);
            List<Integer> builders = builders(folk, city.theme());
            long shift = 5L * DAY + city.theme().shiftStarts();
            long[] arrivals = builders.stream().mapToLong(who -> rota.legAt(who, shift + Rota.LATEST_START).arrives()).sorted().toArray();
            for (long time = shift; time < 6L * DAY + city.theme().shiftStarts() + 1000; time += 10) {
                String ctx = city + " at " + time + ", they arrive at " + Arrays.toString(arrivals);
                assertEquals(arrivals.length > 0 && time < arrivals[0], rota.areBuildersOnTheWay(time), ctx);
            }
            if (arrivals.length == 0) {
                return;
            }
            String ctx = city.toString();
            assertTrue(rota.areBuildersOnTheWay(shift), ctx + " doesn't wait after the time is set back");
            assertTrue(!new Rota(town, city.theme(), folk).areBuildersOnTheWay(shift), ctx + " waits without a spot at the wall");
            builders.forEach(who -> folk.get(who).leaveUntil(9));
            assertTrue(!rota.areBuildersOnTheWay(shift), ctx + " waits for people who are gone");
        });
    }

    @Test
    void pickingTheBuildingOnlyMovesTheBuilders() {
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            List<List<Stop>> fronts = fronts(city);
            List<Stop> seats = seats(city);
            Worksite site = new Worksite(fronts.get((int) (city.seed() % fronts.size())), Worksite.NOT_YET, seats);
            boolean[] picked = new boolean[1];
            Rota running = new Rota(town, city.theme(), folk, day -> day == 5 && !picked[0] ? new Worksite(List.of(), Worksite.NOT_YET, seats) : site);
            Rota opened = new Rota(town, city.theme(), folk, day -> site);
            Leg[] last = new Leg[folk.size()];
            for (long time = 5L * DAY; time < 6L * DAY; time += 5) {
                if (!picked[0] && time >= 5L * DAY + city.theme().shiftStarts()) {
                    picked[0] = true;
                    running.forget();
                }
                for (int who = 0; who < last.length; who++) {
                    String ctx = city + " " + folk.get(who).job() + " " + who + " at " + time;
                    Leg leg = running.legAt(who, time);
                    assertTrue(same(leg, opened.legAt(who, time)), ctx + " a kingdom that was just opened says something else");
                    assertTrue(last[who] == null || leg.leaves() == last[who].leaves() || last[who].to().spot().equals(leg.trip().points().get(0)), ctx + " sets off from somewhere else");
                    last[who] = leg;
                }
            }
        });
    }

    @Test
    void buildersSpendTheRestOfTheDayInTheHut() {
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            List<List<Stop>> fronts = fronts(city);
            List<Stop> wall = fronts.get((int) (city.seed() % fronts.size()));
            List<Stop> seats = seats(city);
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
                        String ctx = city + " builder " + i + " done " + after + " into the shift, at " + time;
                        if (time >= done && known[0] != done) {
                            known[0] = done;
                            running.forget();
                        }
                        Leg leg = running.legAt(who, time);
                        assertTrue(same(leg, opened.legAt(who, time)), ctx + " a kingdom that was just opened says something else");
                        assertTrue(time >= done || same(leg, plain.legAt(who, time)), ctx + " the plan changed before the wall was done");
                        if (last != null && leg.leaves() != last.leaves()) {
                            assertEquals(last.to().spot(), leg.trip().points().get(0), ctx);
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
                    assertTrue(after > 5000 || rest != null, city + " builder " + i + " done " + after + " into the shift never went");
                    assertTrue(after < 11000 || rest == null, city + " builder " + i + " went in the evening");
                }
            }
        });
    }

    @Test
    void theHutIsMindedByTurnsWhenTheCityIsDone() {
        FolkCity.planned().parallelStream().forEach(city -> {
            Town town = city.town();
            List<Resident> folk = settle(city, town);
            List<Stop> seats = seats(city);
            Rota rota = new Rota(town, city.theme(), folk, day -> new Worksite(List.of(), Worksite.NOT_YET, seats));
            List<Integer> builders = builders(folk, city.theme());
            for (long day = 6; day < 9; day++) {
                String ctx = city + " day " + day;
                long halfway = day * DAY + city.theme().shiftStarts() + 5000;
                List<Integer> inside = IntStream.range(0, folk.size()).filter(who -> seats.contains(rota.legAt(who, halfway).to())).boxed().toList();
                assertEquals(builders.stream().skip(day - 6).limit(1).toList(), inside, ctx);
                assertTrue(inside.isEmpty() || rota.legAt(inside.get(0), halfway).to().equals(seats.get(0)), ctx);
            }
        });
    }

    private static boolean same(Leg a, Leg b) {
        return a.to().equals(b.to()) && a.leaves() == b.leaves();
    }

    private static List<Integer> builders(List<Resident> folk, FolkTheme theme) {
        return IntStream.range(0, folk.size()).filter(who -> folk.get(who).job().equals(theme.jobs().get(theme.jobs().size() - 1).id())).limit(3).boxed().toList();
    }

    private static List<List<Stop>> fronts(FolkCity city) {
        Map<ResourceLocation, List<Spot>> builders = city.theme().works().orElseThrow().builders();
        return city.buildings().stream().filter(lot -> builders.containsKey(lot.template())).map(lot -> FolkCity.stops(lot, null, builders.get(lot.template()).stream()
                .map(spot -> new Spot(spot.pos(), spot.facing(), true)).toList())).toList();
    }

    private static List<Stop> seats(FolkCity city) {
        Lodge lodge = city.theme().works().orElseThrow().hut().orElseThrow();
        Hut hut = city.hut();
        return lodge.spots().stream().map(spot -> new Stop(hut.toWorld(spot.pos()), hut.toWorld(lodge.door()), hut.rotation().rotate(spot.facing()))).toList();
    }

    @Test
    void everyCityHasRoomForTheHut() {
        FolkCity.planned().parallelStream().forEach(city -> {
            Hut hut = city.hut();
            Rect plot = city.layout().hutPlot().rect();
            KingdomGround ground = city.layout().ground();
            String ctx = city + " " + hut;
            assertTrue(BlockPos.betweenClosedStream(hut.box()).allMatch(pos -> plot.contains(pos.getX(), pos.getZ()) && ground.kind(pos.getX(), pos.getZ()) == Kind.PLOT
                    && ground.walkable(pos.getX(), pos.getZ()) && ground.level(pos.getX(), pos.getZ()) == hut.box().minY()), ctx + " doesn't fit on its plot");
            BlockPos door = hut.toWorld(city.theme().works().orElseThrow().hut().orElseThrow().door());
            Direction out = hut.rotation().rotate(Direction.SOUTH);
            assertTrue(hut.box().isInside(door) && !hut.box().isInside(door.relative(out)), ctx + " has its way in at " + door);
            assertTrue(plot.contains(door.relative(out).getX(), door.relative(out).getZ()), ctx + " has no step in front of its way in");
            assertTrue(city.town().streets().isOpen(door.relative(out, 2)), ctx + " faces something");
        });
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
}
