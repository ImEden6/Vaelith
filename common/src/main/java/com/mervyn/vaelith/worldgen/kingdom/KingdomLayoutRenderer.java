package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomGround.Trait;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

public final class KingdomLayoutRenderer {

    private static final int SCALE = 3;
    private static final int HALF = KingdomPlanner.MAX_EXTENT;
    private static final float SATURATION = 0.35f;

    private KingdomLayoutRenderer() {
    }

    public static BufferedImage render(KingdomGround ground) {
        int size = (HALF * 2 + 1) * SCALE;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        int kinds = KingdomGround.Kind.values().length;
        for (int x = 0; x < size; x++) {
            for (int z = 0; z < size; z++) {
                KingdomGround.Kind kind = ground.kind(x / SCALE - HALF, z / SCALE - HALF);
                if (kind != KingdomGround.Kind.ROCK) {
                    float bright = kind.is(Trait.SOLID) ? 0.4f : kind.is(Trait.WALKABLE) ? 0.9f : 0.6f;
                    img.setRGB(x, z, Color.HSBtoRGB(kind.ordinal() / (float) kinds, SATURATION, bright));
                }
            }
        }
        return img;
    }

    public static void write(KingdomLayout layout, Path file) throws IOException {
        ImageIO.write(render(layout.ground()), "png", file.toFile());
    }
}
