package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Junction;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.JunctionType;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Road;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.RoadKind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.DistrictSpec;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Input;
import com.mervyn.vaelith.worldgen.kingdom.KingdomPlanner.Template;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomPlannerTest {

    static final List<String> NAMES = List.of(
            "palace", "burial_chamber", "shrine", "outpost", "sealed_vault", "dwelling_row", "dwelling_tower",
            "sanctuary", "mausoleum", "archive", "scriptorium"
    );
    static final Template LANDMARK = new Template(0, 1, 35, 48, 45);
    static final Template BURIAL = new Template(1, 3, 19, 13, 23);
    static final Template SHRINE = new Template(2, 2, 21, 23, 21);
    static final Template OUTPOST = new Template(3, 3, 21, 19, 19);
    static final Template VAULT = new Template(4, 2, 19, 17, 21);
    static final Template ROW = new Template(5, 4, 13, 15, 15);
    static final Template TOWER = new Template(6, 3, 11, 24, 14);
    static final Template SANCTUARY = new Template(7, 1, 27, 36, 34);
    static final Template MAUSOLEUM = new Template(8, 3, 13, 14, 16);
    static final Template ARCHIVE = new Template(9, 1, 25, 35, 33);
    static final Template SCRIPTORIUM = new Template(10, 3, 15, 20, 19);
    static final List<DistrictSpec> DISTRICTS = List.of(
            new DistrictSpec("necropolis", 2, List.of(MAUSOLEUM, BURIAL, new Template(2, 1, 21, 23, 21)), SANCTUARY, true),
            new DistrictSpec("scholars", 2, List.of(SCRIPTORIUM, ROW, TOWER), ARCHIVE, true),
            new DistrictSpec("garrison", 2, List.of(OUTPOST, VAULT)),
            new DistrictSpec("residential", 3, List.of(ROW, TOWER, new Template(2, 1, 21, 23, 21)))
    );

    static Input input(long seed) {
        RandomSource r = RandomSource.create(seed * 31 + 7);
        return new Input(96 + r.nextInt(17), 28 + r.nextInt(13), 2 + r.nextInt(3), LANDMARK, DISTRICTS, RoadSet.DEFAULT);
    }

    static KingdomLayout plan(long seed) {
        return KingdomPlanner.plan(RandomSource.create(seed), input(seed));
    }

    @Test
    void samePlanForSameSeed() {
        for (long seed = 0; seed < 20; seed++) {
            assertEquals(plan(seed), plan(seed), "seed " + seed);
        }
    }

    @Test
    void differentSeedsGiveDifferentLayouts() {
        Set<List<Lot>> seen = new HashSet<>();
        for (long seed = 0; seed < 40; seed++) {
            seen.add(plan(seed).lots());
        }
        assertEquals(40, seen.size());
        assertNotEquals(plan(1).cavern(), plan(2).cavern());
    }

    @Test
    void layoutInvariantsHoldAcrossSeeds() {
        for (long seed = 0; seed < 300; seed++) {
            Input in = input(seed);
            KingdomLayout layout = KingdomPlanner.plan(RandomSource.create(seed), in);
            String ctx = "seed " + seed;
            KingdomCavern cavern = layout.cavern();

            assertTrue(cavern.extent() <= KingdomPlanner.MAX_EXTENT, ctx + " extent " + cavern.extent());
            assertTrue(cavern.extent() * 2 >= 180, ctx + " too small " + cavern.extent());
            assertEquals(Math.max(2, Math.min(4, in.districtCount())), layout.districts().size(), ctx);
            int mask = 0;
            for (KingdomLayout.District d : layout.districts()) {
                assertEquals(0, mask & d.quadrants(), ctx + " quadrant owned twice");
                mask |= d.quadrants();
            }
            assertEquals(0b1111, mask, ctx + " quadrant left unowned");

            assertTrue(layout.lots().size() <= in.budget(), ctx);
            assertTrue(layout.lots().size() >= Math.min(in.budget(), 12), ctx + " only " + layout.lots().size() + " lots");
            assertEquals(4, layout.roads().stream().filter(r -> r.kind() == RoadKind.AVENUE).count(), ctx);

            for (KingdomLayout.District d : layout.districts()) {
                assertTrue(layout.lots().stream().anyMatch(l -> l.district() == d.index()), ctx + " empty district " + d.label());
            }

            List<Lot> all = new ArrayList<>(layout.lots());
            all.add(layout.landmark());
            for (int i = 0; i < all.size(); i++) {
                Lot a = all.get(i);
                checkInsideAndClear(cavern, a, ctx);
                for (int j = i + 1; j < all.size(); j++) {
                    assertFalse(a.rect().inflate(1).intersects(all.get(j).rect()), ctx + " lots touch " + i + " " + j);
                }
                if (a.district() >= 0) {
                    for (Road r : layout.roads()) {
                        assertFalse(a.rect().intersects(r.rect()), ctx + " lot on road " + r.label());
                    }
                    assertDoorFacesRoad(layout, a, ctx);
                }
            }
            for (Road r : layout.roads()) {
                for (KingdomLayout.Point p : r.lamps()) {
                    assertTrue(r.rect().contains(p.x(), p.z()), ctx + " lamp off road");
                }
                assertTrue(cavern.depth(r.rect().minX(), r.rect().minZ()) < 1.0, ctx + " road outside cavern");
                assertTrue(cavern.depth(r.rect().maxX(), r.rect().maxZ()) < 1.0, ctx + " road outside cavern");
            }
            assertTrue(layout.landmark().sizeY() + KingdomPlanner.CLEARANCE <= cavern.ceiling(0, 0), ctx + " landmark hits ceiling");
        }
    }

    private static RoadSet widths(int avenue, int street) {
        return new RoadSet(RoadSet.Plaza.DEFAULT, strip(avenue, 10), strip(street, 14), 2, Map.of());
    }

    private static RoadSet.Strip strip(int width, int lampSpacing) {
        List<ResourceLocation> profile = new ArrayList<>(Collections.nCopies(width, ResourceLocation.withDefaultNamespace("stone")));
        profile.set(0, ResourceLocation.withDefaultNamespace("dirt"));
        profile.set(width - 1, ResourceLocation.withDefaultNamespace("dirt"));
        return new RoadSet.Strip(profile, lampSpacing);
    }

    private static KingdomLayout plan(long seed, RoadSet roads) {
        Input in = input(seed);
        return KingdomPlanner.plan(RandomSource.create(seed),
                new Input(in.radius(), in.budget(), in.districtCount(), in.landmark(), in.districts(), roads));
    }

    @Test
    void plazaLampsStayClearOfStatues() {
        for (long seed = 0; seed < 100; seed++) {
            KingdomLayout layout = plan(seed);
            Rect plaza = layout.plaza();
            int border = RoadSet.Plaza.DEFAULT.borderWidth();
            int minX = plaza.minX() + border;
            int maxX = plaza.maxX() - border;
            int minZ = plaza.minZ() + border;
            int maxZ = plaza.maxZ() - border;
            int mouth = RoadSet.DEFAULT.avenue().half() + 2;
            int[][] statues = {
                    {minX, minZ}, {maxX, minZ}, {minX, maxZ}, {maxX, maxZ},
                    {-mouth, minZ}, {mouth, minZ}, {-mouth, maxZ}, {mouth, maxZ},
                    {minX, -mouth}, {minX, mouth}, {maxX, -mouth}, {maxX, mouth}
            };
            for (Road r : layout.roads()) {
                if (r.kind() != RoadKind.PLAZA) {
                    continue;
                }
                for (KingdomLayout.Point lamp : r.lamps()) {
                    for (int[] s : statues) {
                        assertFalse(Math.abs(lamp.x() - s[0]) <= 1 && Math.abs(lamp.z() - s[1]) <= 1,
                                "seed " + seed + " plaza lamp " + lamp + " too close to statue " + s[0] + "," + s[1]);
                    }
                }
            }
        }
    }

    @Test
    void innerLampsKeepClear() {
        for (long seed = 0; seed < 100; seed++) {
            KingdomLayout layout = plan(seed);
            Rect plaza = layout.plaza();
            Rect hall = layout.landmark().rect();
            List<Point> lamps = StreetsTest.LIT.innerLamps(plaza, hall);
            Set<Point> all = new HashSet<>(lamps);
            assertEquals(12, lamps.size(), "seed " + seed);
            assertEquals(12, all.size(), "seed " + seed + " two lamps on one spot in " + lamps);
            int avenue = StreetsTest.LIT.avenue().half();
            Set<BlockPos> statues = StreetsTest.LIT.statueSpots(StreetsTest.box(plaza), 0).keySet();
            for (Point lamp : lamps) {
                String ctx = "seed " + seed + " plaza " + plaza + " hall " + hall + " " + lamp;
                assertTrue(plaza.inflate(-4).contains(lamp.x(), lamp.z()), ctx + " too close to the edge");
                assertFalse(hall.inflate(4).contains(lamp.x(), lamp.z()), ctx + " too close to the hall");
                assertTrue(Math.abs(lamp.x()) > avenue && Math.abs(lamp.z()) > avenue, ctx + " in an avenue");
                assertTrue(statues.stream().allMatch(statue -> statue.distSqr(new BlockPos(lamp.x(), 0, lamp.z())) >= 9), ctx + " too close to a statue");
                assertTrue(all.contains(new Point(-lamp.x(), lamp.z())) && all.contains(new Point(lamp.x(), -lamp.z())), ctx + " has no twin");
            }
            assertTrue(RoadSet.DEFAULT.innerLamps(plaza, hall).isEmpty(), "seed " + seed);
        }
    }

    @Test
    void roadWidthsFollowTheProfiles() {
        for (long seed = 0; seed < 40; seed++) {
            for (Road r : plan(seed, widths(7, 5)).roads()) {
                if (r.kind() != RoadKind.PLAZA) {
                    int across = r.alongX() ? r.rect().sizeZ() : r.rect().sizeX();
                    assertEquals(r.kind() == RoadKind.AVENUE ? 7 : 5, across, "seed " + seed + " " + r.label());
                }
            }
        }
    }

    @Test
    void grandAvenuesStillPlan() {
        int placed = 0;
        int wanted = 0;
        for (long seed = 0; seed < 100; seed++) {
            KingdomLayout layout = plan(seed, widths(RoadSet.WIDEST_AVENUE, RoadSet.WIDEST_STREET));
            String ctx = "seed " + seed;
            assertTrue(layout.plaza().sizeX() >= RoadSet.WIDEST_AVENUE + 2 * RoadSet.Plaza.DEFAULT.borderWidth() + 4, ctx + " plaza " + layout.plaza());
            List<Lot> all = new ArrayList<>(layout.lots());
            all.add(layout.landmark());
            for (int i = 0; i < all.size(); i++) {
                Lot a = all.get(i);
                for (int j = i + 1; j < all.size(); j++) {
                    assertFalse(a.rect().inflate(1).intersects(all.get(j).rect()), ctx + " lots touch " + i + " " + j);
                }
                if (a.district() >= 0) {
                    for (Road r : layout.roads()) {
                        assertFalse(a.rect().intersects(r.rect()), ctx + " lot on road " + r.label());
                    }
                    assertDoorFacesRoad(layout, a, ctx);
                }
            }
            for (KingdomLayout.District d : layout.districts()) {
                Template hero = DISTRICTS.get(d.spec()).hero();
                if (hero != null) {
                    wanted++;
                    if (layout.lots().stream().anyMatch(l -> l.template() == hero.id())) {
                        placed++;
                    }
                }
            }
        }
        assertTrue(placed * 100 >= wanted * 95, "heroes placed " + placed + "/" + wanted);
    }

    @Test
    void everyMeetingGetsOneJunction() {
        Set<JunctionType> seen = new HashSet<>();
        for (long seed = 0; seed < 100; seed++) {
            seen.addAll(checkJunctions(plan(seed), "seed " + seed));
            checkJunctions(plan(seed, widths(RoadSet.WIDEST_AVENUE, RoadSet.WIDEST_STREET)), "wide seed " + seed);
        }
        assertEquals(Set.of(JunctionType.values()), seen);
    }

    private static Set<JunctionType> checkJunctions(KingdomLayout layout, String ctx) {
        Set<JunctionType> seen = new HashSet<>();
        int meetings = 0;
        for (Road a : layout.roads()) {
            for (Road b : layout.roads()) {
                if (a.id() >= b.id() || !meet(a, b)) {
                    continue;
                }
                meetings++;
                List<Junction> at = layout.junctions().stream()
                        .filter(j -> j.through() == a.id() && j.branch() == b.id() || j.through() == b.id() && j.branch() == a.id())
                        .toList();
                assertEquals(1, at.size(), ctx + " " + a.label() + " meets " + b.label());
                Junction j = at.getFirst();
                Road through = j.through() == a.id() ? a : b;
                Road branch = through == a ? b : a;
                assertTrue(through.kind().ordinal() <= branch.kind().ordinal(), ctx + " " + j);
                JunctionType expected = switch (through.kind()) {
                    case PLAZA -> JunctionType.PLAZA_MOUTH;
                    case AVENUE -> JunctionType.AVENUE_TEE;
                    case STREET -> j.type() == JunctionType.STREET_CROSS ? JunctionType.STREET_CROSS : JunctionType.STREET_TEE;
                };
                assertEquals(expected, j.type(), ctx + " " + j);
                assertTrue(through.rect().contains(j.rect().minX(), j.rect().minZ())
                        && through.rect().contains(j.rect().maxX(), j.rect().maxZ()), ctx + " " + j + " leaves " + through.label());
                seen.add(j.type());
            }
        }
        assertEquals(meetings, layout.junctions().size(), ctx);
        for (Road r : layout.roads()) {
            for (KingdomLayout.Point p : r.lamps()) {
                for (Junction j : layout.junctions()) {
                    assertFalse(j.rect().inflate(1).contains(p.x(), p.z()), ctx + " " + r.label() + " lamp at " + p + " stands in " + j);
                }
            }
        }
        return seen;
    }

    private static boolean meet(Road a, Road b) {
        return a.rect().intersects(b.rect()) || runsInto(a, b) || runsInto(b, a);
    }

    private static boolean runsInto(Road road, Road side) {
        if (road.kind() == RoadKind.PLAZA) {
            return false;
        }
        Rect r = road.rect();
        Rect longer = road.alongX()
                ? new Rect(r.minX() - 1, r.minZ(), r.maxX() + 1, r.maxZ())
                : new Rect(r.minX(), r.minZ() - 1, r.maxX(), r.maxZ() + 1);
        return longer.intersects(side.rect());
    }

    @Test
    void requiredDistrictsGetTheirHero() {
        int placed = 0;
        int wanted = 0;
        for (long seed = 0; seed < 300; seed++) {
            KingdomLayout layout = plan(seed);
            String ctx = "seed " + seed;
            for (int spec = 0; spec < 2; spec++) {
                int s = spec;
                KingdomLayout.District d = layout.districts().stream().filter(x -> x.spec() == s).findFirst().orElse(null);
                assertTrue(d != null, ctx + " required district " + DISTRICTS.get(spec).name() + " missing");
                Template hero = DISTRICTS.get(spec).hero();
                List<Lot> heroes = layout.lots().stream().filter(l -> l.template() == hero.id()).toList();
                assertTrue(heroes.size() <= 1, ctx + " two heroes");
                wanted++;
                if (!heroes.isEmpty()) {
                    placed++;
                    Lot h = heroes.getFirst();
                    assertEquals(d.index(), h.district(), ctx + " hero in wrong district");
                    Road road = layout.roads().stream().filter(r -> r.id() == h.road()).findFirst().orElseThrow();
                    assertNotEquals(RoadKind.STREET, road.kind(), ctx + " hero on a side street");
                }
            }
        }
        assertTrue(placed * 100 >= wanted * 95, "heroes placed " + placed + "/" + wanted);
    }

    private static void checkInsideAndClear(KingdomCavern cavern, Lot lot, String ctx) {
        Rect r = lot.rect();
        for (int x = r.minX(); x <= r.maxX(); x++) {
            for (int z = r.minZ(); z <= r.maxZ(); z++) {
                assertTrue(cavern.depth(x, z) < 1.0, ctx + " lot outside cavern");
                assertEquals(0, cavern.floor(x, z), ctx + " lot on talus");
                if (lot.district() >= 0) {
                    assertTrue(cavern.ceiling(x, z) >= lot.sizeY() + 2, ctx + " lot hits ceiling at " + x + "," + z);
                }
            }
        }
    }

    private static void assertDoorFacesRoad(KingdomLayout layout, Lot lot, String ctx) {
        Road road = layout.roads().stream().filter(r -> r.id() == lot.road()).findFirst().orElseThrow();
        Rect a = lot.rect();
        Rect b = road.rect();
        int gap = switch (lot.doorFacing()) {
            case 'N' -> a.minZ() - b.maxZ();
            case 'S' -> b.minZ() - a.maxZ();
            case 'W' -> a.minX() - b.maxX();
            default -> b.minX() - a.maxX();
        };
        assertTrue(gap >= 2 && gap <= 3, ctx + " door " + lot.doorFacing() + " gap " + gap + " to " + road.label());
    }

    @Test
    void writePreviewPlans() throws IOException {
        Path dir = Path.of("build", "kingdom-plans");
        Files.createDirectories(dir);
        for (long seed = 1; seed <= 8; seed++) {
            KingdomLayout layout = plan(seed);
            KingdomLayoutRenderer.write(layout, 8, 8, dir.resolve("seed_" + seed + ".png"));
            Files.writeString(dir.resolve("seed_" + seed + ".txt"), layout.describe(NAMES));
        }
    }
}
