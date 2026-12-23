package com.mervyn.vaelith.worldgen.kingdom;

public record KingdomCavern(int radiusX, int radiusZ, int domeHeight, int rimHeight, long seed) {

    public static final int SHELL = 4;
    public static final int FOUNDATION = 4;
    static final int BIOME_EDGE = 10;
    static final double WOBBLE = 0.06;
    static final double TALUS_START = 0.93;
    static final int WALL_CELL = 22;
    static final long TALUS_SALT = 3;
    static final int TALUS_CELL = 4;
    static final long DOME_SALT = 0x5DEECE66DL;
    static final int DOME_CELL = 11;
    static final long DRIP_SALT = 7;
    static final int DRIP_CELL = 3;
    static final long MOSS_SALT = 11;
    static final int MOSS_CELL = 6;
    static final long CARPET_SALT = 12;
    static final long CEILING_ROLL_SALT = 13;
    static final long CEILING_PATCH_SALT = 14;
    static final int CEILING_PATCH_CELL = 9;
    static final int PILLAR_WOBBLE_CELL = 3;
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public double depth(int dx, int dz) {
        double nx = dx / (double) radiusX;
        double nz = dz / (double) radiusZ;
        return Math.sqrt(nx * nx + nz * nz) / (1.0 + WOBBLE * noise(seed, dx, dz, WALL_CELL));
    }

    public boolean inside(int dx, int dz) {
        return depth(dx, dz) < 1.0;
    }

    public int floor(int dx, int dz) {
        double t = depth(dx, dz);
        if (t <= TALUS_START) {
            return 0;
        }
        double s = Math.min(1.0, (t - TALUS_START) / (1.0 - TALUS_START));
        double rough = 0.5 + 0.5 * noise(seed + TALUS_SALT, dx, dz, TALUS_CELL);
        return (int) Math.round(s * s * (3 - 2 * s) * (3 + 2 * rough));
    }

    public int ceiling(int dx, int dz) {
        double t = Math.min(1.0, depth(dx, dz));
        double dome = rimHeight + (domeHeight - rimHeight) * Math.sqrt(1.0 - t * t);
        dome += 2.5 * noise(seed ^ DOME_SALT, dx, dz, DOME_CELL);
        double drip = noise(seed + DRIP_SALT, dx, dz, DRIP_CELL);
        if (drip > 0.62) {
            double room = Math.min(1.0, Math.max(0.0, (dome - rimHeight - 6) / 14.0));
            dome -= (drip - 0.62) / 0.38 * 6.0 * room;
        }
        return (int) Math.floor(dome);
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

    public int extent() {
        return (int) Math.ceil(Math.max(radiusX, radiusZ) * (1.0 + WOBBLE)) + SHELL;
    }

    public double outsideDistance(int dx, int dz) {
        return (depth(dx, dz) - 1.0) * Math.min(radiusX, radiusZ);
    }

    public boolean hasBiome(int dx, int h, int dz) {
        return outsideDistance(dx, dz) <= BIOME_EDGE && h >= -FOUNDATION && h <= ceiling(dx, dz) + SHELL;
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
