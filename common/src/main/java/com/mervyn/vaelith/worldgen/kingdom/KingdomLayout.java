package com.mervyn.vaelith.worldgen.kingdom;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public record KingdomLayout(
        KingdomCavern cavern,
        Rect plaza,
        Lot landmark,
        List<Road> roads,
        List<Junction> junctions,
        List<District> districts,
        List<Lot> lots,
        List<Pillar> pillars,
        List<Point> ceilingLamps
) {

    public enum RoadKind { PLAZA, AVENUE, STREET }

    public enum JunctionType implements StringRepresentable {
        PLAZA_MOUTH, AVENUE_TEE, STREET_TEE, STREET_CROSS;

        static final Codec<JunctionType> CODEC = StringRepresentable.fromEnum(JunctionType::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public record Point(int x, int z) {
    }

    public record Rect(int minX, int minZ, int maxX, int maxZ) {

        public static Rect centered(int cx, int cz, int sizeX, int sizeZ) {
            int x0 = cx - sizeX / 2;
            int z0 = cz - sizeZ / 2;
            return new Rect(x0, z0, x0 + sizeX - 1, z0 + sizeZ - 1);
        }

        public int sizeX() {
            return maxX - minX + 1;
        }

        public int sizeZ() {
            return maxZ - minZ + 1;
        }

        public boolean intersects(Rect o) {
            return minX <= o.maxX && maxX >= o.minX && minZ <= o.maxZ && maxZ >= o.minZ;
        }

        public boolean contains(int x, int z) {
            return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
        }

        public Rect inflate(int by) {
            return new Rect(minX - by, minZ - by, maxX + by, maxZ + by);
        }

        @Override
        public String toString() {
            return "[" + minX + "," + minZ + " .. " + maxX + "," + maxZ + "]";
        }
    }

    public record Road(int id, RoadKind kind, Rect rect, boolean alongX, int district, List<Point> lamps) {

        public String label() {
            return switch (kind) {
                case PLAZA -> "plaza";
                case AVENUE -> "avenue#" + id;
                case STREET -> "street#" + id;
            };
        }
    }

    public record Junction(Rect rect, JunctionType type, int turns, int through, int branch) {
    }

    public record District(int index, String name, int spec, int quadrants) {

        public String label() {
            return name + "#" + index;
        }
    }

    public record Lot(int district, int template, Rect rect, int turns, int sizeY, int road) {

        public char doorFacing() {
            return "SWNE".charAt(turns & 3);
        }
    }

    public record Pillar(int x, int z, int radius) {
    }

    public static int quadrant(int x, int z) {
        if (x >= 0) {
            return z >= 0 ? 0 : 3;
        }
        return z >= 0 ? 1 : 2;
    }

    public static String quadrantName(int q) {
        return switch (q) {
            case 0 -> "SE";
            case 1 -> "SW";
            case 2 -> "NW";
            default -> "NE";
        };
    }

    public int buildingCount() {
        return lots.size() + 1;
    }

    public String describe(List<String> templateNames) {
        StringBuilder sb = new StringBuilder();
        sb.append("kingdom cavern rx=").append(cavern.radiusX())
                .append(" rz=").append(cavern.radiusZ())
                .append(" dome=").append(cavern.domeHeight())
                .append(" rim=").append(cavern.rimHeight())
                .append(" extent=").append(cavern.extent())
                .append(" seed=").append(cavern.seed()).append('\n');
        sb.append("plaza ").append(plaza).append(" landmark ").append(name(templateNames, landmark.template()))
                .append(' ').append(landmark.rect()).append(" door=").append(landmark.doorFacing()).append('\n');
        sb.append("districts ").append(districts.size()).append(" roads ").append(roads.size())
                .append(" junctions ").append(junctions.size())
                .append(" lots ").append(lots.size()).append(" pillars ").append(pillars.size())
                .append(" ceiling_lamps ").append(ceilingLamps.size()).append('\n');
        for (District d : districts) {
            List<String> quads = new ArrayList<>();
            for (int q = 0; q < 4; q++) {
                if ((d.quadrants() & (1 << q)) != 0) {
                    quads.add(quadrantName(q));
                }
            }
            long count = lots.stream().filter(l -> l.district() == d.index()).count();
            sb.append("  district ").append(d.label()).append(" quadrants=").append(quads)
                    .append(" buildings=").append(count).append('\n');
        }
        sb.append("graph\n");
        for (Road r : roads) {
            if (r.kind() == RoadKind.PLAZA) {
                continue;
            }
            sb.append("  ").append(r.kind() == RoadKind.AVENUE ? "plaza" : districtLabel(r.district()))
                    .append(" -> ").append(r.label()).append(' ').append(r.rect())
                    .append(" lamps=").append(r.lamps().size()).append('\n');
        }
        for (int i = 0; i < lots.size(); i++) {
            Lot l = lots.get(i);
            sb.append("  ").append(roadLabel(l.road())).append(" -> lot#").append(i).append(' ')
                    .append(districtLabel(l.district())).append(' ')
                    .append(name(templateNames, l.template())).append(' ').append(l.rect())
                    .append(" door=").append(l.doorFacing()).append('\n');
        }
        for (Junction j : junctions) {
            sb.append("  ").append(roadLabel(j.branch())).append(" -> ").append(roadLabel(j.through())).append(' ')
                    .append(j.type()).append(' ').append(j.rect()).append(" turns=").append(j.turns()).append('\n');
        }
        for (Pillar p : pillars) {
            sb.append("  pillar ").append(p.x()).append(',').append(p.z()).append(" r=").append(p.radius()).append('\n');
        }
        return sb.toString();
    }

    private String districtLabel(int index) {
        return index >= 0 && index < districts.size() ? "district " + districts.get(index).label() : "none";
    }

    private String roadLabel(int id) {
        for (Road r : roads) {
            if (r.id() == id) {
                return r.label();
            }
        }
        return "road?" + id;
    }

    private static String name(List<String> names, int index) {
        return names != null && index >= 0 && index < names.size() ? names.get(index) : "template#" + index;
    }
}
