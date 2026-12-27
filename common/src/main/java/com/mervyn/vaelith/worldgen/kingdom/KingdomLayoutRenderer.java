package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.CitySettings.BuildingEntry;
import com.mervyn.vaelith.worldgen.kingdom.CitySettings.DistrictEntry;
import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Kind;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fire;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Fixture;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lamp;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Wall;
import net.minecraft.util.Mth;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.ToIntFunction;
import java.util.stream.Stream;

public final class KingdomLayoutRenderer {

    private static final int SCALE = 4;
    private static final int HALF = KingdomPlanner.MAX_EXTENT;
    private static final int LEGEND = 24;
    private static final float DARKER_EACH_LEVEL = 0.022f;
    private static final float DARKEST = 0.55f;
    private static final Color LANDMARK = new Color(0x967628);
    private static final Color OUTLINE = new Color(0xEBE1D2);
    private static final Color FIXTURE = new Color(0xECECF0);
    private static final Color PROP = new Color(0xFF5AC8);
    private static final Color TREE = new Color(0x1E4A1A);
    private static final Color LIT = new Color(0xFFD65A);
    private static final Color UNLIT = new Color(0x3A3A46);
    private static final List<Color> DISTRICTS = List.of(new Color(0x6C509E), new Color(0x3C7A5C), new Color(0x964A3C), new Color(0xAA6832));

    private KingdomLayoutRenderer() {
    }

    public static void write(KingdomLayout layout, Path file) throws IOException {
        ImageIO.write(render(layout, lot -> along(lot) / 2), "png", file.toFile());
    }

    public static void write(KingdomLayout layout, CitySettings city, Path file) throws IOException {
        ImageIO.write(render(layout, lot -> door(city, lot)), "png", file.toFile());
    }

    private static int along(Lot lot) {
        return (lot.turns() & 1) == 0 ? lot.rect().sizeX() : lot.rect().sizeZ();
    }

    private static int door(CitySettings city, Lot lot) {
        return Stream.of(city.homes().stream(), Stream.of(city.cornerHomes().east(), city.cornerHomes().west()), city.districts().stream().flatMap(DistrictEntry::buildings))
                .flatMap(entries -> entries).filter(entry -> entry.template().equals(lot.template())).findFirst().flatMap(BuildingEntry::door).orElse(along(lot) / 2);
    }

    private static BufferedImage render(KingdomLayout layout, ToIntFunction<Lot> door) {
        int size = (HALF * 2 + 1) * SCALE;
        BufferedImage image = new BufferedImage(size, size + LEGEND, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        KingdomGround ground = layout.ground();
        for (int x = -HALF; x <= HALF; x++) {
            for (int z = -HALF; z <= HALF; z++) {
                float bright = Mth.clamp(1 + ground.level(x, z) * DARKER_EACH_LEVEL, DARKEST, 1);
                float[] rgb = colour(ground.kind(x, z)).getRGBColorComponents(null);
                dot(g, new Point(x, z), new Color(rgb[0] * bright, rgb[1] * bright, rgb[2] * bright));
                if (ground.blocked(x, z)) {
                    dot(g, new Point(x, z), PROP);
                }
            }
        }
        layout.trees().forEach(tree -> dot(g, tree, TREE));
        for (Lot lot : Stream.concat(Stream.of(layout.landmark()), layout.lots().stream()).toList()) {
            Color colour = lot.district() == KingdomGround.LANDMARK ? LANDMARK : DISTRICTS.get(lot.district() % DISTRICTS.size());
            box(g, lot.rect(), ground.kind(lot.inWorld(1, 1).x(), lot.inWorld(1, 1).z()) == Kind.ALTAR ? colour.brighter() : colour);
            String name = lot.template().getPath();
            g.drawString(name.substring(name.lastIndexOf('/') + 1).replaceFirst("^(home|tier1)_", ""), px(lot.rect().minX()) + 3, px(lot.rect().minZ()) + 13);
            int depth = (lot.turns() & 1) == 0 ? lot.rect().sizeZ() : lot.rect().sizeX();
            dot(g, lot.inWorld(door.applyAsInt(lot), depth - 1), Color.WHITE);
            dot(g, lot.inWorld(door.applyAsInt(lot), depth), Color.WHITE);
        }
        for (Fixture fixture : layout.fixtures()) {
            g.setColor(fixture.lit() ? LIT : FIXTURE);
            outline(g, fixture.rect());
        }
        for (Wall wall : layout.walls()) {
            wall.fires().forEach(fire -> flame(g, fire));
            wall.buttresses().forEach(post -> dot(g, post.at(), FIXTURE));
        }
        layout.brackets().forEach(fire -> flame(g, fire));
        for (Lamp lamp : layout.lamps()) {
            dot(g, lamp.at(), lamp.lit() ? LIT : UNLIT);
        }
        g.setColor(LIT);
        for (Point crown : layout.crowns()) {
            g.drawOval(px(crown.x() - 3), px(crown.z() - 3), 7 * SCALE, 7 * SCALE);
        }
        g.setColor(OUTLINE);
        g.drawString("hut", px(layout.hutPlot().rect().minX()) + 3, px(layout.hutPlot().rect().minZ()) + 13);
        int x = 6;
        for (KingdomLayout.District district : layout.districts()) {
            g.setColor(DISTRICTS.get(district.index() % DISTRICTS.size()));
            g.fillRect(x, size + 6, 12, 12);
            g.setColor(OUTLINE);
            g.drawString(district.label(), x + 16, size + 16);
            x += 140;
        }
        g.dispose();
        return image;
    }

    private static Color colour(Kind kind) {
        return new Color(switch (kind) {
            case ROCK -> 0x0C0C0E;
            case BARE -> 0x464240;
            case AVENUE -> 0xCEB074;
            case STREET -> 0xA09176;
            case PLAZA -> 0xBEAA82;
            case PATH -> 0xB4A078;
            case QUAY -> 0xB0ACA0;
            case BRIDGE -> 0xF0D28C;
            case STEPS -> 0xFAEBBE;
            case GATE -> 0xFFC85A;
            case PORTAL -> 0xFFFFFF;
            case ARCADE -> 0xE2D6BE;
            case ALTAR -> 0xE63C3C;
            case PLOT -> 0xE6A03C;
            case COURT -> 0x706A5C;
            case BUILDING -> 0x5C4E80;
            case INFILL -> 0xC83CC8;
            case WALL -> 0xDCDCE2;
            case HIGH_WALL -> 0xFA7878;
            case LOW_WALL -> 0x96BE8C;
            case PARAPET -> 0xE8E2D2;
            case GARDEN -> 0x4E8042;
            case GRAVE -> 0x606446;
            case CHASM -> 0x78220E;
            case WATER -> 0x1E3C5A;
            case POOL -> 0x3C78BE;
        });
    }

    private static int px(int at) {
        return (at + HALF) * SCALE;
    }

    private static void dot(Graphics2D g, Point at, Color colour) {
        g.setColor(colour);
        g.fillRect(px(at.x()), px(at.z()), SCALE, SCALE);
    }

    private static void flame(Graphics2D g, Fire fire) {
        g.setColor(fire.lit() ? LIT : UNLIT);
        g.fillOval(px(fire.at().x()), px(fire.at().z()), SCALE, SCALE);
    }

    private static void box(Graphics2D g, Rect rect, Color colour) {
        g.setColor(colour);
        g.fillRect(px(rect.minX()), px(rect.minZ()), rect.sizeX() * SCALE, rect.sizeZ() * SCALE);
        g.setColor(OUTLINE);
        outline(g, rect);
    }

    private static void outline(Graphics2D g, Rect rect) {
        g.drawRect(px(rect.minX()), px(rect.minZ()), rect.sizeX() * SCALE - 1, rect.sizeZ() * SCALE - 1);
    }
}
