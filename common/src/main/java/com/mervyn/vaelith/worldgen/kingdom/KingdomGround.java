package com.mervyn.vaelith.worldgen.kingdom;

import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Point;
import com.mervyn.vaelith.worldgen.kingdom.KingdomLayout.Rect;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.StringRepresentable;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.IntStream;

public final class KingdomGround {

    public static final int LANDMARK = -1;
    private static final Kind[] KINDS = Kind.values();

    public enum Trait {
        WALKABLE, PAVED, SOLID, WET
    }

    public enum Kind implements StringRepresentable {
        ROCK,
        BARE,
        AVENUE(Trait.WALKABLE, Trait.PAVED),
        STREET(Trait.WALKABLE, Trait.PAVED),
        PLAZA(Trait.WALKABLE),
        PATH(Trait.WALKABLE),
        QUAY(Trait.WALKABLE, Trait.PAVED),
        BRIDGE(Trait.WALKABLE, Trait.PAVED),
        STEPS(Trait.WALKABLE, Trait.PAVED),
        GATE(Trait.WALKABLE, Trait.PAVED),
        PORTAL(Trait.WALKABLE, Trait.PAVED),
        ARCADE(Trait.WALKABLE),
        ALTAR(Trait.WALKABLE),
        PLOT(Trait.WALKABLE),
        COURT(Trait.WALKABLE),
        BUILDING(Trait.SOLID),
        INFILL(Trait.SOLID),
        WALL(Trait.SOLID, Trait.PAVED),
        HIGH_WALL(Trait.SOLID),
        LOW_WALL,
        PARAPET,
        GARDEN,
        GRAVE,
        CHASM,
        WATER(Trait.WET),
        POOL(Trait.WET);

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

        private final Set<Trait> traits;

        Kind(Trait... traits) {
            this.traits = Set.of(traits);
        }

        public boolean is(Trait trait) {
            return traits.contains(trait);
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private final Rect area;
    private final byte[] kinds;
    private final byte[] levels;
    private final byte[] quarters;
    private final byte[] blocked;

    private KingdomGround(Rect area, byte[] kinds, byte[] levels, byte[] quarters, byte[] blocked) {
        this.area = area;
        this.kinds = kinds;
        this.levels = levels;
        this.quarters = quarters;
        this.blocked = blocked;
    }

    private static KingdomGround rock(Rect area) {
        int cells = area.sizeX() * area.sizeZ();
        KingdomGround ground = new KingdomGround(area, new byte[cells], new byte[cells], new byte[cells], new byte[cells]);
        Arrays.fill(ground.quarters, (byte) LANDMARK);
        return ground;
    }

    public Rect area() {
        return area;
    }

    public Kind kind(int x, int z) {
        return area.contains(x, z) ? KINDS[kinds[cell(x, z)]] : Kind.ROCK;
    }

    public int level(int x, int z) {
        return area.contains(x, z) ? levels[cell(x, z)] : 0;
    }

    public int quarter(int x, int z) {
        return area.contains(x, z) ? quarters[cell(x, z)] : LANDMARK;
    }

    public boolean blocked(int x, int z) {
        return area.contains(x, z) && blocked[cell(x, z)] != 0;
    }

    public boolean walkable(int x, int z) {
        return kind(x, z).is(Trait.WALKABLE) && !blocked(x, z);
    }

    public OptionalInt stairFacing(int x, int z) {
        if (kind(x, z) != Kind.STEPS) {
            return OptionalInt.empty();
        }
        Point here = new Point(x, z);
        return IntStream.range(0, 4).filter(side -> {
            Point next = here.step(side, 1);
            return kind(next.x(), next.z()).is(Trait.WALKABLE) && level(next.x(), next.z()) == level(x, z) + 1;
        }).findFirst();
    }

    public Rect bounds(int quarter) {
        int minX = area.maxX();
        int minZ = area.maxZ();
        int maxX = area.minX();
        int maxZ = area.minZ();
        for (int z = area.minZ(); z <= area.maxZ(); z++) {
            for (int x = area.minX(); x <= area.maxX(); x++) {
                if (kind(x, z) != Kind.ROCK && quarter(x, z) == quarter) {
                    minX = Math.min(minX, x);
                    minZ = Math.min(minZ, z);
                    maxX = Math.max(maxX, x);
                    maxZ = Math.max(maxZ, z);
                }
            }
        }
        return new Rect(minX, minZ, maxX, maxZ);
    }

    public int lowest() {
        return standing().min().orElse(0);
    }

    public int highest() {
        return standing().max().orElse(0);
    }

    private IntStream standing() {
        return IntStream.range(0, kinds.length).filter(cell -> kinds[cell] != Kind.ROCK.ordinal()).map(cell -> levels[cell]);
    }

    public KingdomGround crop(Rect to) {
        KingdomGround part = rock(to);
        for (int z = Math.max(to.minZ(), area.minZ()); z <= Math.min(to.maxZ(), area.maxZ()); z++) {
            for (int x = Math.max(to.minX(), area.minX()); x <= Math.min(to.maxX(), area.maxX()); x++) {
                part.copy(part.cell(x, z), this, cell(x, z));
            }
        }
        return part;
    }

    public KingdomGround turned(int turns) {
        KingdomGround turned = rock(area.turned(turns));
        for (int z = area.minZ(); z <= area.maxZ(); z++) {
            for (int x = area.minX(); x <= area.maxX(); x++) {
                Point to = new Point(x, z).turned(turns);
                turned.copy(turned.cell(to.x(), to.z()), this, cell(x, z));
            }
        }
        return turned;
    }

    private void copy(int to, KingdomGround from, int cell) {
        kinds[to] = from.kinds[cell];
        levels[to] = from.levels[cell];
        quarters[to] = from.quarters[cell];
        blocked[to] = from.blocked[cell];
    }

    private int cell(int x, int z) {
        return (z - area.minZ()) * area.sizeX() + x - area.minX();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag names = new ListTag();
        for (Kind kind : KINDS) {
            names.add(StringTag.valueOf(kind.getSerializedName()));
        }
        tag.putIntArray("Area", new int[]{area.minX(), area.minZ(), area.maxX(), area.maxZ()});
        tag.put("Names", names);
        tag.put("Kinds", runs(kinds));
        tag.put("Levels", runs(levels));
        tag.put("Quarters", runs(quarters));
        tag.put("Blocked", runs(blocked));
        return tag;
    }

    public static KingdomGround load(CompoundTag tag) {
        int[] area = tag.getIntArray("Area");
        KingdomGround ground = rock(new Rect(area[0], area[1], area[2], area[3]));
        ListTag names = tag.getList("Names", Tag.TAG_STRING);
        List<Kind> known = Arrays.asList(KINDS);
        byte[] ids = new byte[names.size()];
        for (int i = 0; i < ids.length; i++) {
            String name = names.getString(i);
            ids[i] = (byte) known.stream().filter(kind -> kind.getSerializedName().equals(name)).findFirst().orElseThrow().ordinal();
        }
        fill(ground.kinds, tag.getIntArray("Kinds"));
        for (int cell = 0; cell < ground.kinds.length; cell++) {
            ground.kinds[cell] = ids[ground.kinds[cell]];
        }
        fill(ground.levels, tag.getIntArray("Levels"));
        fill(ground.quarters, tag.getIntArray("Quarters"));
        fill(ground.blocked, tag.getIntArray("Blocked"));
        return ground;
    }

    private static IntArrayTag runs(byte[] cells) {
        IntList runs = new IntArrayList();
        int start = 0;
        for (int cell = 1; cell <= cells.length; cell++) {
            if (cell == cells.length || cells[cell] != cells[start]) {
                runs.add(cell - start);
                runs.add(cells[start]);
                start = cell;
            }
        }
        return new IntArrayTag(runs.toIntArray());
    }

    private static void fill(byte[] cells, int[] runs) {
        int from = 0;
        for (int i = 0; i < runs.length; i += 2) {
            Arrays.fill(cells, from, from + runs[i], (byte) runs[i + 1]);
            from += runs[i];
        }
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof KingdomGround ground && area.equals(ground.area) && Arrays.equals(kinds, ground.kinds)
                && Arrays.equals(levels, ground.levels) && Arrays.equals(quarters, ground.quarters) && Arrays.equals(blocked, ground.blocked);
    }

    @Override
    public int hashCode() {
        return 31 * area.hashCode() + Arrays.hashCode(kinds);
    }

    public static final class Draft {

        private final KingdomGround cells;

        public Draft(Rect area) {
            this.cells = rock(area);
        }

        public KingdomGround look() {
            return cells;
        }

        public Draft paint(Rect rect, Kind kind, int level, int quarter) {
            for (int z = rect.minZ(); z <= rect.maxZ(); z++) {
                for (int x = rect.minX(); x <= rect.maxX(); x++) {
                    set(x, z, kind, level, quarter);
                }
            }
            return this;
        }

        public void set(int x, int z, Kind kind, int level, int quarter) {
            kind(x, z, kind);
            level(x, z, level);
            quarter(x, z, quarter);
        }

        public void kind(int x, int z, Kind kind) {
            cells.kinds[cells.cell(x, z)] = (byte) kind.ordinal();
        }

        public void level(int x, int z, int level) {
            cells.levels[cells.cell(x, z)] = (byte) level;
        }

        public void quarter(int x, int z, int quarter) {
            cells.quarters[cells.cell(x, z)] = (byte) quarter;
        }

        public Draft block(int x, int z) {
            cells.blocked[cells.cell(x, z)] = 1;
            return this;
        }

        public KingdomGround build() {
            return cells.crop(cells.area);
        }
    }
}
