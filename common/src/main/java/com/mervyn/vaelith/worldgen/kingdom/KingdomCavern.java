package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Columns;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Glow;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Stars;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Tiers;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Vault;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

public record KingdomCavern(CavernSet shape, int radiusX, int radiusZ, int rimHeight, long seed, int turns, int lowestCeiling, List<Hollow> hollows) {

    public static final int SHELL = 4;
    public static final int FOUNDATION = 4;
    static final int BIOME_EDGE = 10;
    static final double WOBBLE = 0.06;
    private static final int WALL_CELL = 22;
    private static final double JITTER = 0.8;
    private static final long FACET_SALT = 31;
    private static final long DROP_SALT = 33;
    private static final long SWELL_SALT = 34;
    private static final long COLUMN_SALT = 37;
    private static final long COLUMN_HEIGHT_SALT = 39;
    private static final double COLUMN_CURVE = 1.9;
    private static final int COLUMN_ROUGH = 4;
    private static final int COLUMN_ROUGH_RISE = 5;
    private static final int RIM_ROOM = 8;
    private static final long TIER_SALT = 42;
    private static final int TIER_CELL = 14;
    private static final double TIER_WOBBLE = 0.02;
    private static final long GLOW_SALT = 13;
    private static final int GLOW_CELL = 32;
    private static final int GLOW_OVERLAP = 8;
    private static final long STAR_SALT = 51;
    private static final long STAR_PICK_SALT = 53;
    private static final double STAR_DEPTH = 0.8;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public record Hollow(Rect rect, int ceiling) {
        public static final Codec<Hollow> CODEC = RecordCodecBuilder.create(i -> i.group(
                Rect.CODEC.fieldOf("rect").forGetter(Hollow::rect),
                Codec.INT.fieldOf("ceiling").forGetter(Hollow::ceiling)
        ).apply(i, Hollow::new));
    }

    public record Star(Point at, boolean lit, boolean cross) {
    }

    record Cell(double x, double z, int i, int j) {
    }

    public static final Codec<KingdomCavern> CODEC = RecordCodecBuilder.create(i -> i.group(
            CavernSet.CODEC.fieldOf("shape").forGetter(KingdomCavern::shape),
            Codec.INT.fieldOf("radius_x").forGetter(KingdomCavern::radiusX),
            Codec.INT.fieldOf("radius_z").forGetter(KingdomCavern::radiusZ),
            Codec.INT.fieldOf("rim_height").forGetter(KingdomCavern::rimHeight),
            Codec.LONG.fieldOf("seed").forGetter(KingdomCavern::seed),
            Codec.INT.fieldOf("turns").forGetter(KingdomCavern::turns),
            Codec.INT.fieldOf("lowest_ceiling").forGetter(KingdomCavern::lowestCeiling),
            Hollow.CODEC.listOf().fieldOf("hollows").forGetter(KingdomCavern::hollows)
    ).apply(i, KingdomCavern::new));

    public static KingdomCavern draw(CavernSet shape, int lowestCeiling, RandomSource random) {
        int radius = random.nextIntBetweenInclusive(shape.radius().minInclusive(), shape.radius().maxInclusive());
        double squash = Mth.lerp(random.nextDouble(), shape.squash().minInclusive(), shape.squash().maxInclusive());
        int rim = random.nextIntBetweenInclusive(shape.rimHeight().minInclusive(), shape.rimHeight().maxInclusive());
        return new KingdomCavern(shape, radius, (int) Math.round(radius * squash), rim, random.nextLong(), 0, lowestCeiling, List.of());
    }

    public KingdomCavern turned(int by) {
        return new KingdomCavern(shape, radiusX, radiusZ, rimHeight, seed, turns + by & 3, lowestCeiling, hollows);
    }

    public KingdomCavern hollowed(Rect rect, int ceiling) {
        return new KingdomCavern(shape, radiusX, radiusZ, rimHeight, seed, turns, lowestCeiling,
                Stream.concat(hollows.stream(), Stream.of(new Hollow(rect.turned(-turns), ceiling))).toList());
    }

    public double depth(int dx, int dz) {
        Point at = new Point(dx, dz).turned(-turns);
        return drawnDepth(at.x(), at.z());
    }

    private double drawnDepth(double x, double z) {
        double p = shape.corners();
        double far = Math.pow(Math.pow(Math.abs(x / radiusX), p) + Math.pow(Math.abs(z / radiusZ), p), 1 / p);
        return far / (1.0 + WOBBLE * noise(seed, Mth.floor(x), Mth.floor(z), WALL_CELL));
    }

    public boolean inside(int dx, int dz) {
        if (depth(dx, dz) < 1.0) {
            return true;
        }
        Point at = new Point(dx, dz).turned(-turns);
        return hollows.stream().anyMatch(hollow -> hollow.rect.contains(at.x(), at.z()));
    }

    public int ceiling(int dx, int dz) {
        Point at = new Point(dx, dz).turned(-turns);
        int ceiling = Math.max(lowestCeiling, vault(at));
        for (Hollow hollow : hollows) {
            if (hollow.rect.contains(at.x(), at.z())) {
                ceiling = Math.max(ceiling, hollow.ceiling);
            }
        }
        return ceiling;
    }

    private int vault(Point at) {
        Vault vault = shape.vault();
        Cell facet = vault.facet() == 1 ? new Cell(at.x(), at.z(), at.x(), at.z()) : nearest(at, vault.facet(), FACET_SALT);
        double t = Math.min(1.0, drawnDepth(facet.x, facet.z));
        double dome = rimHeight + (shape.dome() - rimHeight) * Math.sqrt(1.0 - t * t)
                + vault.swell() * noise(seed + SWELL_SALT, Mth.floor(facet.x), Mth.floor(facet.z), vault.swellSize());
        int drop = hash01(seed + DROP_SALT, facet.i, facet.j) < vault.dropChance() ? vault.drop() : 0;
        return Mth.floor(dome / vault.step()) * vault.step() - drop;
    }

    public int rim(int dx, int dz, int base) {
        return Mth.clamp(ceiling(dx, dz) - base - RIM_ROOM, 0, rimHeight(new Point(dx, dz).turned(-turns)));
    }

    private int rimHeight(Point at) {
        return switch (shape.rim()) {
            case Columns columns -> {
                Cell column = column(at, columns.size());
                double q = Mth.clamp((drawnDepth(column.x, column.z) - columns.start()) / (1 - columns.start()), 0, 1);
                double rough = COLUMN_ROUGH * roughness(column) * Math.min(1, COLUMN_ROUGH_RISE * q);
                yield (int) Math.round(columns.height() * Math.pow(q, COLUMN_CURVE) + rough);
            }
            case Tiers tiers -> {
                double t = drawnDepth(at.x(), at.z()) + TIER_WOBBLE * noise(seed + TIER_SALT, at.x(), at.z(), TIER_CELL);
                int steps = tiers.tiers().size();
                yield t < tiers.start() ? 0 : tiers.tiers().get(Math.min(steps - 1, (int) ((t - tiers.start()) / (1 - tiers.start()) * steps)));
            }
        };
    }

    public boolean glows(int dx, int dz, int landmarkBack) {
        Glow glow = shape.glow();
        Point at = new Point(dx, dz).turned(-turns);
        if (hash01(seed + GLOW_SALT, at.x(), at.z()) >= glow.density() || drawnDepth(at.x(), at.z()) <= glow.from()) {
            return false;
        }
        return at.z() < landmarkBack + GLOW_OVERLAP && Math.abs(at.x()) < glow.behindLandmark()
                || noise(seed + GLOW_SALT + 1, at.x(), at.z(), GLOW_CELL) > glow.field();
    }

    public List<Star> stars() {
        return shape.stars().stream().flatMap(this::stars).toList();
    }

    private Stream<Star> stars(Stars stars) {
        int cells = extent() / stars.cell() + 1;
        List<Star> found = new ArrayList<>();
        for (int i = -cells; i <= cells; i++) {
            for (int j = -cells; j <= cells; j++) {
                double pick = hash01(seed + STAR_PICK_SALT, i, j);
                Cell cell = cell(i, j, stars.cell(), STAR_SALT);
                Point at = new Point(Mth.floor(cell.x), Mth.floor(cell.z));
                if (pick < stars.chance() && drawnDepth(at.x(), at.z()) < STAR_DEPTH) {
                    found.add(new Star(at.turned(turns), pick < stars.dead(), pick < stars.cross()));
                }
            }
        }
        return found.stream();
    }

    public int roof(int dx, int dz) {
        int highest = ceiling(dx, dz);
        for (int[] side : SIDES) {
            if (inside(dx + side[0], dz + side[1])) {
                highest = Math.max(highest, ceiling(dx + side[0], dz + side[1]));
            }
        }
        return highest + SHELL;
    }

    public int top() {
        return hollows.stream().mapToInt(Hollow::ceiling).reduce(highestStep(), Math::max) + SHELL;
    }

    private int highestStep() {
        int step = shape.vault().step();
        int belowTheSwell = Mth.ceil((shape.dome() + shape.vault().swell()) / step) - 1;
        return Math.max(shape.dome() / step, belowTheSwell) * step;
    }

    public int extent() {
        int reach = (int) Math.ceil(Math.max(radiusX, radiusZ) * (1.0 + WOBBLE));
        for (Hollow hollow : hollows) {
            Rect rect = hollow.rect;
            reach = Math.max(reach, Math.max(Math.max(-rect.minX(), rect.maxX()), Math.max(-rect.minZ(), rect.maxZ())));
        }
        return reach + SHELL;
    }

    public double outsideDistance(int dx, int dz) {
        double far = (depth(dx, dz) - 1.0) * Math.min(radiusX, radiusZ);
        Point at = new Point(dx, dz).turned(-turns);
        for (Hollow hollow : hollows) {
            Rect rect = hollow.rect;
            far = Math.min(far, Math.max(Math.max(rect.minX() - at.x(), at.x() - rect.maxX()), Math.max(rect.minZ() - at.z(), at.z() - rect.maxZ())));
        }
        return far;
    }

    public boolean hasBiome(int dx, int h, int dz, int lowest) {
        return h >= lowest - BIOME_EDGE && h <= biomeTop(dx, dz);
    }

    public int biomeTop(int dx, int dz) {
        return outsideDistance(dx, dz) <= BIOME_EDGE ? Math.max(ceiling(dx, dz), tallestRim()) + BIOME_EDGE : Integer.MIN_VALUE;
    }

    private int tallestRim() {
        return switch (shape.rim()) {
            case Columns columns -> columns.height() + COLUMN_ROUGH;
            case Tiers tiers -> tiers.tiers().stream().mapToInt(Integer::intValue).max().orElse(0);
        };
    }

    Cell column(Point at, int size) {
        return nearest(at, size, COLUMN_SALT);
    }

    double roughness(Cell column) {
        return hash01(seed + COLUMN_HEIGHT_SALT, column.i, column.j);
    }

    private Cell nearest(Point at, int size, long salt) {
        int ci = Math.floorDiv(at.x(), size);
        int cj = Math.floorDiv(at.z(), size);
        Cell best = null;
        double least = Double.MAX_VALUE;
        for (int i = ci - 1; i <= ci + 1; i++) {
            for (int j = cj - 1; j <= cj + 1; j++) {
                Cell cell = cell(i, j, size, salt);
                double far = Mth.lengthSquared(at.x() - cell.x, at.z() - cell.z);
                if (far < least) {
                    least = far;
                    best = cell;
                }
            }
        }
        return best;
    }

    private Cell cell(int i, int j, int size, long salt) {
        double x = (i + 0.5 + JITTER * (hash01(seed + salt, i, j) - 0.5)) * size;
        double z = (j + 0.5 + JITTER * (hash01(seed + salt + 1, i, j) - 0.5)) * size;
        return new Cell(x, z, i, j);
    }

    static double noise(long seed, int x, int z, int cell) {
        int cx = Math.floorDiv(x, cell);
        int cz = Math.floorDiv(z, cell);
        double fx = smooth((x - cx * (double) cell) / cell);
        double fz = smooth((z - cz * (double) cell) / cell);
        double a = lattice(seed, cx, cz);
        double b = lattice(seed, cx + 1, cz);
        double c = lattice(seed, cx, cz + 1);
        double d = lattice(seed, cx + 1, cz + 1);
        double top = a + (b - a) * fx;
        double bottom = c + (d - c) * fx;
        return top + (bottom - top) * fz;
    }

    static double hash01(long seed, int x, int z) {
        return (mix(seed, x, z) >>> 11) * 0x1.0p-53;
    }

    private static double lattice(long seed, int x, int z) {
        return hash01(seed, x, z) * 2.0 - 1.0;
    }

    private static long mix(long seed, int x, int z) {
        long h = seed + x * 0x9E3779B97F4A7C15L + z * 0xC2B2AE3D27D4EB4FL;
        h = (h ^ (h >>> 30)) * 0xBF58476D1CE4E5B9L;
        h = (h ^ (h >>> 27)) * 0x94D049BB133111EBL;
        return h ^ (h >>> 31);
    }

    private static double smooth(double t) {
        return t * t * (3 - 2 * t);
    }
}
