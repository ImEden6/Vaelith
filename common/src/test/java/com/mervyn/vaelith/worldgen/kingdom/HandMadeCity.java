package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Buttress;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.District;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.HutPlot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Market;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Portal;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Side;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Stall;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Statue;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public final class HandMadeCity {

    public static final int TOWN = -3;
    public static final int RESIDENTIAL = 0;
    public static final int GARRISON = 1;

    public static final Lot PALACE = lot(KingdomGround.LANDMARK, "kingdom/palace", new Rect(-17, -60, 17, -16), 0, 0);
    public static final Lot GABLED = lot(RESIDENTIAL, "kingdom/home_gabled", new Rect(-20, 16, -12, 28), 2, TOWN);
    public static final Lot EAVES = lot(RESIDENTIAL, "kingdom/home_eaves", new Rect(-26, -3, -14, 9), 3, TOWN, Side.LEFT, Side.RIGHT);
    public static final Lot RESIDENTIAL_COURT = lot(RESIDENTIAL, "kingdom/altar_court_dominion", new Rect(-11, 16, -1, 28), 2, TOWN);
    public static final Lot TALL = lot(GARRISON, "kingdom/home_tall", new Rect(2, 16, 10, 28), 2, TOWN, Side.RIGHT);
    public static final Lot GARRISON_COURT = lot(GARRISON, "kingdom/altar_court_dominion", new Rect(12, 16, 22, 28), 2, TOWN);

    public static final KingdomLayout LAYOUT = build();

    private HandMadeCity() {
    }

    private static Lot lot(int district, String template, Rect rect, int turns, int level, Side... flanks) {
        return new Lot(district, id(template), Optional.empty(), rect, turns, level, Set.of(flanks));
    }

    private static Point frontDoor(Lot lot) {
        Rect rect = lot.rect();
        boolean alongX = (lot.turns() & 1) == 0;
        return lot.inWorld((alongX ? rect.sizeX() : rect.sizeZ()) / 2, alongX ? rect.sizeZ() : rect.sizeX());
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("vaelith", path);
    }

    private static KingdomLayout build() {
        Rect area = new Rect(-40, -64, 40, 32);
        Rect square = new Rect(-13, -4, 13, 10);
        List<Stall> stalls = List.of(new Stall(new Rect(-11, 0, -7, 4), 3), new Stall(new Rect(7, 0, 11, 4), 1), new Stall(new Rect(-2, 5, 2, 9), 2));
        HutPlot hut = new HutPlot(GARRISON, new Rect(14, -4, 21, 6), 1, TOWN);
        List<Lamp> lamps = List.of(new Lamp(new Point(-20, 11), 0, true), new Lamp(new Point(0, 15), 2, false));
        Fixture arch = new Fixture(GARRISON, id("kingdom/street_arch"), new Rect(11, 11, 11, 15), 1, TOWN, false);
        Statue statue = new Statue(new Point(-12, -3), 0);
        Point tree = new Point(26, 22);
        Portal portal = new Portal(new Point(29, 13), TOWN, 3, 6);

        KingdomGround.Draft ground = new KingdomGround.Draft(area)
                .paint(area, Kind.BARE, TOWN, KingdomGround.LANDMARK)
                .paint(new Rect(-40, -64, -24, -30), Kind.WATER, TOWN - 4, KingdomGround.LANDMARK)
                .paint(new Rect(-20, -62, 20, -8), Kind.PLAZA, 0, KingdomGround.LANDMARK)
                .paint(PALACE.rect(), Kind.BUILDING, 0, KingdomGround.LANDMARK)
                .paint(square, Kind.PLAZA, TOWN, KingdomGround.LANDMARK)
                .paint(new Rect(-28, 11, -1, 15), Kind.STREET, TOWN, RESIDENTIAL)
                .paint(new Rect(0, 11, 28, 15), Kind.STREET, TOWN, GARRISON)
                .paint(new Rect(29, 11, 35, 15), Kind.PORTAL, TOWN, KingdomGround.LANDMARK)
                .paint(hut.rect(), Kind.PLOT, TOWN, GARRISON)
                .paint(new Rect(24, 20, 28, 24), Kind.GARDEN, TOWN, GARRISON)
                .paint(new Rect(-40, 29, 40, 32), Kind.WALL, TOWN, KingdomGround.LANDMARK);
        for (int down = 1; down <= -TOWN; down++) {
            ground.paint(new Rect(-2, -8 + down, 2, -8 + down), Kind.STEPS, -down, KingdomGround.LANDMARK);
        }
        List<Lot> lots = List.of(GABLED, EAVES, RESIDENTIAL_COURT, TALL, GARRISON_COURT);
        List.of(GABLED, EAVES, TALL).forEach(home -> ground.paint(home.rect(), Kind.BUILDING, home.level(), home.district()));
        for (Lot court : List.of(RESIDENTIAL_COURT, GARRISON_COURT)) {
            ground.paint(court.rect(), Kind.ALTAR, court.level(), court.district());
            Point altar = court.inWorld(5, 5);
            ground.block(altar.x(), altar.z());
        }
        stalls.forEach(stall -> {
            for (int x = stall.rect().minX(); x <= stall.rect().maxX(); x++) {
                for (int z = stall.rect().minZ(); z <= stall.rect().maxZ(); z++) {
                    ground.block(x, z);
                }
            }
        });
        lamps.forEach(lamp -> ground.block(lamp.at().x(), lamp.at().z()));
        ground.block(statue.at().x(), statue.at().z()).block(tree.x(), tree.z()).block(11, 11).block(11, 15);

        CavernSet shape = CityCodecTest.city("dominion").cavern();
        return new KingdomLayout(
                new KingdomCavern(shape, 90, 90, 10, 1, 0, 6, List.of()).hollowed(PALACE.rect(), 51), ground.build(), Optional.of(TOWN - 1), PALACE,
                List.of(new District(RESIDENTIAL, "residential"), new District(GARRISON, "garrison")), lots, List.of(arch),
                List.of(new Wall(new Rect(-40, 29, 40, 32), TOWN, 10, 0, List.of(new Buttress(new Point(-24, 28), 2)), List.of(new Fire(new Point(-28, 28), 2, 2, true)))),
                List.of(), lamps, List.of(tree), List.of(statue), List.of(new Point(0, 2)), new Market(square, TOWN, stalls), hut, portal,
                Stream.concat(Stream.of(PALACE), lots.stream()).map(lot -> frontDoor(lot)).toList()
        );
    }
}
