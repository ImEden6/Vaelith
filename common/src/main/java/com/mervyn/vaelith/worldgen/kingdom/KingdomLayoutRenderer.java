package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Lot;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Pillar;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Road;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class KingdomLayoutRenderer {

    private static final int SCALE = 3;
    private static final int HALF = 128;
    private static final Color[] DISTRICT_COLORS = {
            new Color(0x7A5C9E), new Color(0x4F8A6B), new Color(0xA0623A), new Color(0x4A72A8)
    };

    private KingdomLayoutRenderer() {
    }

    public static BufferedImage render(KingdomLayout layout, List<String> templateNames, int chunkOffsetX, int chunkOffsetZ) {
        int size = (HALF * 2) * SCALE;
        BufferedImage img = new BufferedImage(size, size + 18 * SCALE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(12, 12, 14));
        g.fillRect(0, 0, img.getWidth(), img.getHeight());

        KingdomCavern cavern = layout.cavern();
        for (int z = -HALF; z < HALF; z++) {
            for (int x = -HALF; x < HALF; x++) {
                int rgb;
                double t = cavern.depth(x, z);
                if (t < 1.0) {
                    int ceil = cavern.ceiling(x, z) - cavern.floor(x, z);
                    int v = 30 + Math.min(70, ceil);
                    rgb = cavern.floor(x, z) > 0 ? rgb(v + 25, v + 20, v + 10) : rgb(v, v, v + 6);
                } else if (cavern.outsideDistance(x, z) <= KingdomCavern.SHELL) {
                    rgb = rgb(52, 30, 30);
                } else {
                    continue;
                }
                fill(img, x, z, rgb);
            }
        }

        g.setColor(new Color(255, 255, 255, 22));
        for (int c = -HALF; c <= HALF; c++) {
            if (Math.floorMod(c + chunkOffsetX, 16) == 0) {
                g.drawLine(px(c), 0, px(c), size);
            }
            if (Math.floorMod(c + chunkOffsetZ, 16) == 0) {
                g.drawLine(0, px(c), size, px(c));
            }
        }

        for (Road r : layout.roads()) {
            Color c = switch (r.kind()) {
                case PLAZA -> new Color(150, 138, 110);
                case AVENUE -> new Color(190, 170, 120);
                case STREET -> new Color(140, 130, 112);
            };
            fillRect(g, r.rect(), c);
        }
        for (Road r : layout.roads()) {
            for (Point p : r.lamps()) {
                fillRect(g, new Rect(p.x(), p.z(), p.x(), p.z()), new Color(255, 214, 90));
            }
        }

        drawLot(g, layout.landmark(), new Color(214, 170, 60));
        for (Lot l : layout.lots()) {
            drawLot(g, l, DISTRICT_COLORS[Math.floorMod(l.district(), DISTRICT_COLORS.length)]);
        }

        g.setColor(new Color(110, 84, 60));
        for (Pillar p : layout.pillars()) {
            int d = (p.radius() * 2 + 1) * SCALE;
            g.fillOval(px(p.x() - p.radius()), px(p.z() - p.radius()), d, d);
        }
        g.setColor(new Color(255, 240, 160));
        for (Point p : layout.ceilingLamps()) {
            g.drawOval(px(p.x()) - 4, px(p.z()) - 4, 8 + SCALE, 8 + SCALE);
        }

        g.setColor(new Color(220, 60, 60, 140));
        g.setStroke(new BasicStroke(1));
        int lim = KingdomPlanner.MAX_EXTENT;
        g.drawRect(px(-lim), px(-lim), lim * 2 * SCALE, lim * 2 * SCALE);

        int y = size + 14;
        g.setColor(Color.WHITE);
        g.drawString("rx " + cavern.radiusX() + " rz " + cavern.radiusZ() + " dome " + cavern.domeHeight()
                + "  buildings " + layout.buildingCount() + "  roads " + layout.roads().size(), 6, y);
        int lx = 6;
        y += 18;
        for (KingdomLayout.District d : layout.districts()) {
            g.setColor(DISTRICT_COLORS[d.index() % DISTRICT_COLORS.length]);
            g.fillRect(lx, y - 10, 10, 10);
            g.setColor(Color.WHITE);
            g.drawString(d.label(), lx + 14, y);
            lx += 150;
        }
        g.dispose();
        return img;
    }

    public static void write(KingdomLayout layout, List<String> templateNames, int chunkOffsetX, int chunkOffsetZ, Path out) throws IOException {
        Files.createDirectories(out.toAbsolutePath().getParent());
        ImageIO.write(render(layout, templateNames, chunkOffsetX, chunkOffsetZ), "png", out.toFile());
    }

    private static void drawLot(Graphics2D g, Lot lot, Color color) {
        Rect r = lot.rect();
        fillRect(g, r, color.darker());
        g.setColor(color);
        g.drawRect(px(r.minX()), px(r.minZ()), r.sizeX() * SCALE - 1, r.sizeZ() * SCALE - 1);
        g.setColor(Color.WHITE);
        int cx = (r.minX() + r.maxX()) / 2;
        int cz = (r.minZ() + r.maxZ()) / 2;
        switch (lot.doorFacing()) {
            case 'S' -> g.fillRect(px(cx - 1), px(r.maxZ()), 3 * SCALE, SCALE);
            case 'N' -> g.fillRect(px(cx - 1), px(r.minZ()), 3 * SCALE, SCALE);
            case 'W' -> g.fillRect(px(r.minX()), px(cz - 1), SCALE, 3 * SCALE);
            default -> g.fillRect(px(r.maxX()), px(cz - 1), SCALE, 3 * SCALE);
        }
    }

    private static void fillRect(Graphics2D g, Rect r, Color c) {
        g.setColor(c);
        g.fillRect(px(r.minX()), px(r.minZ()), r.sizeX() * SCALE, r.sizeZ() * SCALE);
    }

    private static void fill(BufferedImage img, int x, int z, int rgb) {
        int bx = px(x);
        int bz = px(z);
        for (int i = 0; i < SCALE; i++) {
            for (int j = 0; j < SCALE; j++) {
                img.setRGB(bx + i, bz + j, rgb);
            }
        }
    }

    private static int px(int c) {
        return (c + HALF) * SCALE;
    }

    private static int rgb(int r, int g, int b) {
        return (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b);
    }
}
