package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Buttress;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Columns;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Glow;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Relief;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Stars;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Tiers;
import com.mervyn.vaelith.worldgen.kingdom.CavernSet.Vault;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.InclusiveRange;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.IntStream;
import java.util.stream.Stream;

public record KingdomCavern(CavernSet shape, int radiusX, int radiusZ, int rimHeight, long seed, int turns, int lowestCeiling, List<Hollow> hollows) {

    public static final int SHELL = 4;
    public static final int FOUNDATION = 4;
    public static final int BIOME_EDGE = 10;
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
    private static final long STAR_FIELD_SALT = 55;
    private static final int STAR_FIELD_CELL = 30;
    private static final double STAR_DEPTH = 0.8;
    private static final long LIP_SALT = 61;
    private static final int LIP_CELL = 19;
    private static final long VEIN_SALT = 71;
    private static final long BUTTRESS_SALT = 81;
    private static final double SPREAD = 0.5;
    private static final double CRAG_SHOULDER = 0.45;
    private static final double CRAG_FOOT = 0.7;
    private static final int CRAG_ROUGH = 4;
    private static final double VEIN_LEAN = 0.5;
    private static final int KINK = 3;
    private static final double KINK_FAR = 1.5;
    private static final int VEIN_REACH = 20;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public record Hollow(Rect rect, int ceiling) {
        public static final Codec<Hollow> CODEC = RecordCodecBuilder.create(i -> i.group(
                Rect.CODEC.fieldOf("rect").forGetter(Hollow::rect),
                Codec.INT.fieldOf("ceiling").forGetter(Hollow::ceiling)
        ).apply(i, Hollow::new));
    }

    public enum StarShape {
        LONE(0),
        PAIR(1),
        CROSS(4);

        private final int rays;

        StarShape(int rays) {
            this.rays = rays;
        }

        IntStream rays() {
            return IntStream.range(0, rays);
        }
    }

    public record Star(Point at, boolean lit, StarShape shape) {
    }

    record Vein(Relief relief, double x, double z, double alongX, double alongZ, int middle, int tall, int cores, int wide, double lean, long seed) {

        boolean reaches(Rect area) {
            return area.inflate(VEIN_REACH).contains(Mth.floor(x), Mth.floor(z));
        }

        boolean isNear(Point at) {
            return Mth.lengthSquared(at.x() - x, at.z() - z) < VEIN_REACH * VEIN_REACH && Math.abs(along(at)) <= (Math.abs(lean) * tall + wide + 1) / 2 + KINK_FAR;
        }

        private double along(Point at) {
            return (at.x() - x) * alongX + (at.z() - z) * alongZ;
        }

        @Nullable
        ResourceLocation block(Point at, int y) {
            int up = y - middle;
            if (2 * Math.abs(up) > tall) {
                return null;
            }
            double end = 2.0 * Math.abs(up) / tall;
            double kink = KINK_FAR * lattice(seed, Math.floorDiv(up, KINK), 0);
            double off = Math.abs(along(at) - lean * up - kink);
            if (off > Math.max(1, wide * (1 - end * end) + 1) / 2) {
                return null;
            }
            if (off <= 0.5 && 2 * Math.abs(up) < cores) {
                return relief.core();
            }
            int cluster = (int) (hash01(seed + Math.floorDiv(y, 2), Math.floorDiv(at.x(), 2), Math.floorDiv(at.z(), 2)) * relief.rim().size());
            return relief.rim().get(cluster);
        }
    }

    private record Crag(int height, boolean bright) {
        private static final Crag NONE = new Crag(0, false);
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
        int base = baseRim(at);
        return base == 0 ? 0 : Math.max(base, crag(at).height);
    }

    private int baseRim(Point at) {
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

    public boolean hasLip(int dx, int dz, double share) {
        Point at = new Point(dx, dz).turned(-turns);
        return noise(seed + LIP_SALT, at.x(), at.z(), LIP_CELL) >= 1 - 2 * share;
    }

    private Optional<Buttress> buttresses() {
        return shape.relief().flatMap(Relief::buttress);
    }

    public Optional<ResourceLocation> buttressTop(int dx, int dz) {
        Point at = new Point(dx, dz).turned(-turns);
        Crag crag = crag(at);
        int base = crag.height > 0 ? baseRim(at) : 0;
        return base > 0 && crag.height > base ? buttresses().map(rock -> crag.bright ? rock.top() : rock.body()) : Optional.empty();
    }

    private Crag crag(Point at) {
        return buttresses().map(rock -> crag(at, rock)).orElse(Crag.NONE);
    }

    private Crag crag(Point at, Buttress rock) {
        int x = Math.floorDiv(at.x(), 2) * 2 + 1;
        int z = Math.floorDiv(at.z(), 2) * 2 + 1;
        int count = around(rock.apart());
        double where = Mth.positiveModulo(Math.atan2(z, x) / Mth.TWO_PI, 1.0) * count;
        double in = Mth.clamp((drawnDepth(x, z) - shape.rim().start()) / (1 - shape.rim().start()), 0, 1);
        Crag best = Crag.NONE;
        for (int i = Mth.floor(where) - 1; i <= Mth.floor(where) + 1; i++) {
            int slot = Math.floorMod(i, count);
            double off = Math.abs(where - i - shifted(BUTTRESS_SALT, slot)) * rock.apart() / (between(rock.wide(), BUTTRESS_SALT, slot, 1) / 2.0);
            if (off < 1) {
                double rough = CRAG_ROUGH * hash01(seed + BUTTRESS_SALT, x, z);
                int height = (int) (between(rock.height(), BUTTRESS_SALT, slot, 2) * (1 - CRAG_SHOULDER * off * off) * (CRAG_FOOT + (1 - CRAG_FOOT) * in) - rough);
                if (height > best.height) {
                    best = new Crag(height, hash01(seed + BUTTRESS_SALT, slot, 3) < 0.5);
                }
            }
        }
        return best;
    }

    private int around(int apart) {
        return (int) Math.round(Mth.TWO_PI * Math.min(radiusX, radiusZ) / apart);
    }

    private double shifted(long salt, int slot) {
        return 0.5 + SPREAD * (hash01(seed + salt, slot, 0) - 0.5);
    }

    private int between(InclusiveRange<Integer> range, long salt, int slot, int pick) {
        return range.minInclusive() + (int) (hash01(seed + salt, slot, pick) * (range.maxInclusive() - range.minInclusive() + 1));
    }

    List<Vein> veins() {
        return shape.relief().stream().flatMap(relief -> IntStream.range(0, around(relief.apart())).mapToObj(slot -> vein(relief, slot))).toList();
    }

    private Vein vein(Relief relief, int slot) {
        double angle = (slot + shifted(VEIN_SALT, slot)) / around(relief.apart()) * Mth.TWO_PI;
        double p = shape.corners();
        double across = Math.cos(angle) / radiusX;
        double down = Math.sin(angle) / radiusZ;
        double far = Math.pow(Math.pow(Math.abs(across), p) + Math.pow(Math.abs(down), p), -1 / p);
        double outX = Math.signum(across) * Math.pow(Math.abs(across), p - 1) / radiusX;
        double outZ = Math.signum(down) * Math.pow(Math.abs(down), p - 1) / radiusZ;
        double out = Mth.length(outX, outZ);
        int tall = between(relief.tall(), VEIN_SALT, slot, 1);
        int cores = Math.max(1, Math.round((float) relief.cores() * tall / relief.tall().maxInclusive()));
        int middle = Math.min(between(new InclusiveRange<>(relief.from(), relief.to()), VEIN_SALT, slot, 2), relief.to() - cores / 2);
        return new Vein(relief, far * Math.cos(angle), far * Math.sin(angle), -outZ / out, outX / out, middle, tall, cores, between(relief.wide(), VEIN_SALT, slot, 3),
                hash01(seed + VEIN_SALT, slot, 4) < 0.5 ? VEIN_LEAN : -VEIN_LEAN, seed + VEIN_SALT + slot * 97L);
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
        TreeMap<Double, Point> found = new TreeMap<>();
        int sky = 0;
        for (int i = -cells; i <= cells; i++) {
            for (int j = -cells; j <= cells; j++) {
                double pick = hash01(seed + STAR_PICK_SALT, i, j);
                Cell cell = cell(i, j, stars.cell(), STAR_SALT);
                Point at = new Point(Mth.floor(cell.x), Mth.floor(cell.z));
                if (drawnDepth(at.x(), at.z()) >= STAR_DEPTH) {
                    continue;
                }
                sky++;
                if (pick < stars.chance() && (Math.abs(at.x()) < stars.band() || noise(seed + STAR_FIELD_SALT, at.x(), at.z(), STAR_FIELD_CELL) >= stars.field())) {
                    found.put(pick / stars.chance(), at.turned(turns));
                }
            }
        }
        long lit = Math.round(sky * stars.dead());
        List<Star> drawn = new ArrayList<>();
        found.forEach((pick, at) -> drawn.add(new Star(at, drawn.size() < lit, shape(stars, pick))));
        return drawn.stream();
    }

    private static StarShape shape(Stars stars, double pick) {
        return pick > 1 - stars.cross() ? StarShape.CROSS : pick > 1 - stars.cross() - stars.pair() ? StarShape.PAIR : StarShape.LONE;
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
        int base = switch (shape.rim()) {
            case Columns columns -> columns.height() + COLUMN_ROUGH;
            case Tiers tiers -> tiers.tiers().stream().mapToInt(Integer::intValue).max().orElse(0);
        };
        return Math.max(base, buttresses().map(rock -> rock.height().maxInclusive()).orElse(0));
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
