package com.mervyn.vaelith.client;

import com.mervyn.vaelith.client.Wardrobe.Look;
import com.mervyn.vaelith.entity.HammerSwing;
import com.mervyn.vaelith.entity.Whetting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomFolkModelTest {

    private static final float FLOOR = 24.016f;
    private static final String BLADE = "extra_hammer#2";
    private static final float[] HEIGHTS = {0.95f, 1, 1.04f};
    private static final int LONGEST_SWING = 200;
    private static final int LONGEST_WHETTING = 310;
    private static final List<String> WATCHED = List.of("/body/head#0", "/body/right_arm#2", "/body/left_arm#2", "/right_leg#2", "/left_leg#2", "/body/right_arm/extra_hammer#1",
            "/body/body_coat#0", "/body/body_coat_2#0", "/body/body_coat_3#0", "/body/body_jacket#0", "/body/extra_pouch#0", "/body/head/beard_long#1", "/body/head/hair_tied_2#1");
    private static final String BEFORE_THE_MANTLE = """
            sitting 0: -0.11 2.47 7.44, -3.83 13.29 1.09, 3.77 13.20 1.09, -3.59 19.86 -2.79, 3.54 19.99 -2.60, -2.98 11.18 -5.70, 0.01 16.89 3.53, 0.00 15.58 16.00, 0.00 15.59 9.46, -0.02 14.38 9.27, -0.03 13.61 2.84, -0.55 10.17 4.08, 0.34 6.70 12.82
            sitting 1 mirrored: 0.19 2.77 5.57, -3.32 13.81 0.08, 3.36 13.88 0.08, -3.83 19.95 -2.62, 3.85 19.90 -2.69, -2.49 12.19 -6.84, -0.01 16.80 3.53, 0.00 15.38 16.00, 0.00 15.40 9.42, 0.02 14.25 8.99, 0.02 13.54 2.77, -0.41 10.40 2.17, 0.67 6.50 11.94
            sitting 2: -0.15 2.21 10.52, -5.65 13.88 17.11, 4.10 12.09 2.42, -2.96 19.76 -3.00, 2.92 19.95 -2.75, -6.13 21.02 17.40, 0.02 17.12 3.55, 0.00 15.43 16.00, 0.00 15.43 9.52, -0.02 14.21 9.65, -0.02 13.81 3.02, -0.45 9.51 6.78, 0.35 7.18 15.04
            sitting 2 mirrored: 0.08 2.21 10.52, -4.10 12.09 2.42, 5.65 13.88 17.11, -2.92 19.95 -2.75, 2.96 19.76 -3.00, -3.56 9.21 -4.11, -0.02 17.12 3.55, 0.00 15.43 16.00, 0.00 15.43 9.52, 0.02 14.21 9.65, 0.02 13.81 3.02, -0.21 9.51 6.78, 0.57 7.18 15.04
            halfway down: 0.00 1.16 5.42, -5.86 15.21 9.00, 5.04 14.77 0.55, -2.34 21.08 -3.48, 2.32 21.20 -3.26, -6.40 21.76 6.14, 0.00 16.95 2.10, 0.00 14.73 11.25, 0.00 14.42 4.76, 0.00 14.67 4.75, 1.25 14.72 -0.39, 0.00 8.38 1.63, 0.00 6.26 9.76
            swing up: -0.31 0.20 -0.92, -9.23 -0.68 -2.19, 5.03 7.45 -9.66, -2.00 23.27 -0.87, 2.00 22.30 -4.44, -10.90 -6.00 2.30, -0.53 17.20 -2.35, 0.49 17.30 2.21, -0.01 16.00 -0.05, -0.01 15.00 -0.03, 1.36 15.12 -5.39, -1.13 8.36 -3.61, 1.35 3.57 4.41
            swing down: -0.13 0.28 -2.43, -7.39 12.24 -7.21, 5.12 7.60 -9.33, -2.00 23.27 -0.87, 2.00 22.30 -4.44, -7.61 5.30 -8.96, 0.09 17.52 -1.83, -0.14 16.92 2.80, -0.02 15.98 0.32, -0.01 14.99 0.19, 2.73 15.84 -4.53, -1.24 8.45 -4.82, 1.54 3.38 3.50
            into the rest: -0.03 0.11 -1.69, -6.11 14.76 -2.60, 5.11 8.02 -9.35, -2.00 23.27 -0.87, 2.00 22.30 -4.44, -6.42 7.99 -4.93, 0.00 17.48 -1.92, 0.00 16.98 2.72, 0.00 15.99 0.27, 0.00 14.99 0.16, 2.50 15.74 -4.72, -0.42 7.94 -4.44, 0.52 4.21 3.69
            stroke: -0.73 0.41 -2.56, -2.73 9.53 -6.22, -2.34 7.47 -8.64, -2.00 23.27 -0.87, 2.00 22.30 -4.44, -1.80 4.49 -11.21, -0.83 17.50 -1.68, 1.22 16.94 2.48, 0.13 15.98 0.27, 0.08 14.99 0.16, 0.17 15.80 -5.31, -0.59 7.00 -8.07, -0.40 2.85 3.87
            look: 0.12 0.07 -0.93, -6.28 7.08 -8.23, 3.04 5.33 -9.28, -2.00 23.27 -0.87, 2.00 22.30 -4.44, -5.76 2.02 -13.26, -0.27 17.32 -2.21, 0.29 17.18 2.43, 0.01 16.00 0.07, 0.01 15.00 0.04, 1.90 15.37 -5.14, -1.84 7.73 -3.97, 1.55 4.22 4.30
            head turned: -0.58 0.16 -0.85, -5.95 14.92 0.00, 5.95 14.92 0.00, -2.00 23.00 -2.50, 2.00 23.00 -2.50, -6.32 19.58 -5.42, 0.00 17.00 -1.50, 0.00 17.00 1.50, 0.00 16.00 0.00, 0.00 15.00 0.00, 2.50 15.50 -4.50, -2.68 8.05 -3.92, 2.99 3.28 4.37
            """;
    private final ModelPart root = KingdomFolkModel.createLayer().bakeRoot();
    private final KingdomFolkModel model = new KingdomFolkModel(root);

    @Test
    void feetRestOnTheFloorAndNothingSinksIntoTheBench() {
        for (float height : HEIGHTS) {
            float seat = FLOOR - 8 / height;
            float edge = 8 / height;
            for (int posture = 0; posture < KingdomFolkModel.SEATS.length; posture++) {
                for (int time = 0; time < 1200; time += 25) {
                    for (boolean mirrored : new boolean[]{false, true}) {
                        reset(height);
                        model.sit(KingdomFolkModel.SEATS[posture], 1, time, (float) Math.sin(time * 0.07), mirrored);
                        for (String leg : new String[]{"right_leg", "left_leg"}) {
                            float heel = lowest(path -> path.startsWith("/" + leg + "#"));
                            assertEquals(FLOOR, heel, 0.05f, leg + " in posture " + posture + " at " + time);
                        }
                        for (Vector3f point : points(path -> !path.contains("mantle") && !path.contains("lantern") && !path.contains("hammer") && !path.contains("glass") && !path.contains("chart"))) {
                            assertTrue(point.y < FLOOR + 0.01f, "below the floor in posture " + posture + " at " + time);
                            assertTrue(Math.min(point.y - seat, point.z - edge) < 0.35f, "in the bench by " + Math.min(point.y - seat, point.z - edge) + " in posture " + posture + " at " + time);
                        }
                    }
                }
            }
        }
    }

    @Test
    void theBladeStaysOnTheWheelUntilTheyLook() {
        for (float height : HEIGHTS) {
            float top = FLOOR - 16 / height;
            for (int time = 0; time < 4 * 48; time++) {
                reset(height);
                model.sharpen(Whetting.at(time, 4), 1);
                List<Vector3f> blades = points(path -> path.endsWith(BLADE));
                float blade = lowest(path -> path.endsWith(BLADE));
                assertEquals(top, blade, 0.3f, "blade at " + time);
                assertTrue(blades.stream().allMatch(point -> Math.abs(point.x) < 4 / height && point.z < -10 / height && point.z > -22 / height), "off the wheel at " + time);
            }
            reset(height);
            model.sharpen(Whetting.at(4 * 48 + 35, 4), 1);
            assertTrue(lowest(path -> path.endsWith(BLADE)) < top - 4, "still on the wheel while they look");
        }
    }

    @Test
    void theTalkingArmNeverJumps() {
        for (float height : HEIGHTS) {
            for (int posture = -1; posture < KingdomFolkModel.SEATS.length; posture++) {
                for (boolean mirrored : new boolean[]{false, true}) {
                    for (boolean starts : new boolean[]{true, false}) {
                        for (int from = 0; from < 1200; from += 100) {
                            List<Vector3f> before = arms(height, posture, mirrored, from, starts ? 0 : 1);
                            for (int tick = 1; tick <= 8; tick++) {
                                List<Vector3f> now = arms(height, posture, mirrored, from + tick, starts ? tick / 8f : 1 - tick / 8f);
                                for (int i = 0; i < now.size(); i++) {
                                    float moved = now.get(i).distance(before.get(i));
                                    assertTrue(moved < 3, "an arm moves " + moved + " in one tick, posture " + posture + ", mirrored " + mirrored);
                                }
                                before = now;
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void aMantleLiesOnTheLapAndTheBench() {
        for (float height : HEIGHTS) {
            for (int posture = 0; posture < KingdomFolkModel.SEATS.length; posture++) {
                for (boolean mirrored : new boolean[]{false, true}) {
                    for (int time = 0; time < 1200; time += 50) {
                        for (int talk = 0; talk < 2; talk++) {
                            String when = "in posture " + posture + ", mirrored " + mirrored + ", talking " + talk + " at " + time;
                            sitInAMantle(height, posture, 1, time, mirrored);
                            model.talk(talk, 0, 1, time, mirrored);
                            assertBelow(0.3, inTheBench(height), "mantle in the bench " + when);
                            assertBelow(0.2, legsOutOfTheFront(), "leg out through the front " + when);
                            assertBelow(0.1, legsPastTheSides(), "leg out past the front " + when);
                            assertBelow(1, armsInTheLap(), "arm in the lap " + when);
                            assertBelow(3 * 8 / height, worst(path -> path.contains("body_mantle_8"), point -> point.z), "cape past the bench " + when);
                            assertStaysOutside(when);
                        }
                    }
                }
            }
        }
    }

    @Test
    void aMantleGetsOntoTheBenchAndOffAgain() {
        for (float height : HEIGHTS) {
            for (int posture = 0; posture < KingdomFolkModel.SEATS.length; posture++) {
                for (boolean mirrored : new boolean[]{false, true}) {
                    for (int time = 0; time < 600; time += 150) {
                        for (int half = 1; half <= 16; half++) {
                            String when = half / 2f + " ticks into posture " + posture + ", mirrored " + mirrored + " at " + time;
                            sitInAMantle(height, posture, smooth(half / 16f), time, mirrored);
                            assertBelow(0.9, inTheBench(height), "mantle in the bench " + when);
                            assertBelow(0.6, legsOutOfTheFront(), "leg out through the front " + when);
                            assertBelow(2.1, armsInTheLap(), "arm in the lap " + when);
                            assertStaysOutside(when);
                        }
                    }
                }
            }
        }
    }

    @Test
    void aMantleNeverJumpsOnTheWayDownOrUp() {
        for (float height : HEIGHTS) {
            for (int posture = 0; posture < KingdomFolkModel.SEATS.length; posture++) {
                for (boolean mirrored : new boolean[]{false, true}) {
                    for (boolean down : new boolean[]{true, false}) {
                        for (float partial = 0; partial < 1; partial += 0.25f) {
                            List<Vector3f> before = List.of();
                            List<Vector3f> beforeOnBody = List.of();
                            for (int tick = 0; tick <= 9; tick++) {
                                float seat = smooth((tick - partial) / 8);
                                sitInAMantle(height, posture, down ? seat : 1 - seat, tick, mirrored);
                                Box body = boxes(path -> path.equals("/body#0")).getFirst();
                                List<Vector3f> now = boxes(path -> path.contains("mantle")).stream().flatMap(box -> box.points(2).stream()).toList();
                                List<Vector3f> onBody = now.stream().map(body::local).toList();
                                for (int i = 0; i < before.size(); i++) {
                                    String when = "corner " + i + " in tick " + tick + ", posture " + posture + ", down " + down;
                                    assertBelow(4, now.get(i).distance(before.get(i)), when);
                                    assertBelow(3.2, onBody.get(i).distance(beforeOnBody.get(i)), when + ", on the body");
                                }
                                before = now;
                                beforeOnBody = onBody;
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    void aMantleStaysClearOfTheSwing() {
        for (int strokes = 3; strokes <= 5; strokes++) {
            for (int beat = 0; beat < LONGEST_SWING; beat++) {
                for (int work = beat % 5 == 0 ? 1 : 8; work <= 8; work++) {
                    String when = "at beat " + beat + " of " + strokes + " strokes, work " + work / 8f;
                    stand(1, "mantle");
                    model.swing(HammerSwing.at(beat, strokes), KingdomFolkModel.eased(work / 8f));
                    assertBelow(0.15, legsOutOfTheFront(), "leg out through the front " + when);
                    assertBelow(work == 8 ? 0.7 : 0.25, inTheMantle("extra_hammer"), "hammer in the mantle " + when);
                    assertStaysOutside(when, work == 8 ? 0.35 : 0.5);
                }
            }
        }
    }

    @Test
    void theHammerStaysOutOfTheSleeveWhenASwingStartsOrStops() {
        for (String clothes : List.of("coat", "shawl")) {
            for (int strokes = 3; strokes <= 5; strokes++) {
                for (int beat = 0; beat < LONGEST_SWING; beat++) {
                    for (int work = 1; work < 8; work++) {
                        stand(1, clothes);
                        model.swing(HammerSwing.at(beat, strokes), KingdomFolkModel.eased(work / 8f));
                        assertBelow(0.75, hammerInTheSleeve(clothes), "hammer in the sleeve of a " + clothes + " at beat " + beat + " of " + strokes + " strokes, work " + work / 8f);
                    }
                }
            }
        }
    }

    @Test
    void theHammerStaysOffTheHeadwearWhenASwingStartsOrStops() {
        List<String> headwear = List.of("head_cap", "head_scarf", "head_circlet", "hair_curly");
        for (int strokes = 3; strokes <= 5; strokes++) {
            for (int beat = 0; beat < LONGEST_SWING; beat++) {
                for (int work = 1; work < 8; work++) {
                    for (float yaw : new float[]{-0.87f, 0, 0.87f}) {
                        stand(1, "coat");
                        root.getChild("body").getChild("head").yRot = yaw;
                        model.swing(HammerSwing.at(beat, strokes), KingdomFolkModel.eased(work / 8f));
                        List<Box> worn = boxes(path -> headwear.stream().anyMatch(path::contains));
                        assertBelow(0, deepest("extra_hammer", worn), "hammer in the headwear at beat " + beat + " of " + strokes + " strokes, work " + work / 8f + ", head at " + yaw);
                    }
                }
            }
        }
    }

    @Test
    void theHammerNeverJumpsWhenASwingStartsOrStops() {
        for (String clothes : List.of("coat", "mantle")) {
            for (int strokes = 3; strokes <= 5; strokes++) {
                for (int beat = 0; beat < LONGEST_SWING; beat++) {
                    for (int work = 0; work < 8; work++) {
                        String when = " in a " + clothes + " after beat " + beat + " of " + strokes + " strokes, work " + work / 8f;
                        assertStep(clothes, strokes, beat, work, work + 1, "starting" + when);
                        assertStep(clothes, strokes, beat, work + 1, work, "stopping" + when);
                    }
                }
            }
        }
    }

    @Test
    void aMantleStaysClearOfTheWheel() {
        for (float height : HEIGHTS) {
            for (int time = 0; time < LONGEST_WHETTING; time += 2) {
                for (int grind = time % 10 == 0 ? 1 : 8; grind <= 8; grind++) {
                    String when = "at " + time + ", grind " + grind / 8f;
                    stand(height, "mantle");
                    model.sharpen(Whetting.at(time, 5), grind / 8f);
                    assertBelow(0.15, legsOutOfTheFront(), "leg out through the front " + when);
                    assertBelow(10 / height, worst(path -> path.equals("/body/body_mantle#0"), point -> -point.z), "front in the wheel " + when);
                    assertStaysOutside(when);
                }
            }
        }
    }

    @Test
    void theVeilGoesRoundTheShoulder() {
        for (float height : HEIGHTS) {
            for (int posture = -1; posture < KingdomFolkModel.SEATS.length; posture++) {
                for (float yaw = -0.87f; yaw < 0.9f; yaw += 0.174f) {
                    for (float pitch = -0.3f; pitch < 0.4f; pitch += 0.3f) {
                        stand(height, "mantle");
                        ModelPart head = root.getChild("body").getChild("head");
                        head.yRot = yaw;
                        head.xRot = pitch;
                        if (posture >= 0) {
                            model.sit(KingdomFolkModel.SEATS[posture], 1, 40, 0, false);
                        }
                        model.dangle(0, posture < 0 ? 0 : 1, 0);
                        String when = ", posture " + posture + ", head at " + yaw + " and " + pitch;
                        assertBelow(0.5, inTheMantle("head_veil_2"), "veil in the mantle" + when);
                        assertBelow(0, veilPastTheSleeves(), "veil past the sleeve" + when);
                    }
                }
            }
        }
    }

    @Test
    void theLowerCapeHangsWhereItDidBeforeTheSplit() {
        stand(1, "mantle");
        Box upper = boxes(path -> path.equals("/body/body_mantle_4#0")).getFirst();
        List<Vector3f> lower = boxes(path -> path.contains("body_mantle_8")).getFirst().points(2).stream().map(upper::local).toList();
        assertEquals(0, lower.getFirst().distance(-8, 8, 0), 0.001f);
        assertEquals(0, lower.getLast().distance(8, 17, 2), 0.001f);
    }

    @Test
    void peopleWithoutAMantleMoveAsBefore() {
        for (String line : BEFORE_THE_MANTLE.lines().toList()) {
            String pose = line.substring(0, line.indexOf(':'));
            String[] places = line.substring(line.indexOf(':') + 2).split(", ");
            stand(1, "coat");
            strike(pose);
            for (int i = 0; i < places.length; i++) {
                String part = WATCHED.get(i);
                List<Vector3f> corners = points(part::equals);
                Vector3f middle = corners.stream().reduce(new Vector3f(), (sum, corner) -> sum.add(corner)).div(corners.size());
                String[] at = places[i].split(" ");
                Vector3f before = new Vector3f(Float.parseFloat(at[0]), Float.parseFloat(at[1]), Float.parseFloat(at[2]));
                assertBelow(0.03, middle.distance(before), pose + ", " + part + " at " + middle + " instead of " + before);
            }
        }
    }

    private void strike(String pose) {
        switch (pose) {
            case "sitting 0" -> sit(0, 1, 40, false);
            case "sitting 1 mirrored" -> sit(1, 1, 40, true);
            case "sitting 2" -> sit(2, 1, 40, false);
            case "sitting 2 mirrored" -> sit(2, 1, 40, true);
            case "halfway down" -> sit(2, 0.5f, 0, false);
            case "swing up" -> swing(12);
            case "swing down" -> swing(16);
            case "into the rest" -> swing(76);
            case "stroke" -> sharpen(6);
            case "look" -> sharpen(179);
            case "head turned" -> {
                ModelPart head = root.getChild("body").getChild("head");
                head.yRot = 0.6f;
                head.xRot = 0.3f;
                model.dangle(0, 0, 0);
            }
            default -> throw new IllegalArgumentException(pose);
        }
    }

    private void sit(int posture, float seat, int time, boolean mirrored) {
        model.sit(KingdomFolkModel.SEATS[posture], seat, time, (float) Math.sin(time * 0.07), mirrored);
        model.dangle(0, seat, 0);
    }

    private void swing(int beat) {
        model.swing(HammerSwing.at(beat, 3), 1);
        model.dangle(0, 0, 0);
    }

    private void sharpen(int time) {
        Whetting whetting = Whetting.at(time, 3);
        model.sharpen(whetting, 1);
        model.dangle(0, 0, 1 - whetting.look());
    }

    private void sitInAMantle(float height, int posture, float seat, int time, boolean mirrored) {
        stand(height, "mantle");
        sit(posture, seat, time, mirrored);
    }

    private void stand(float height, String clothes) {
        reset(height);
        model.look = new Look("", "", "", "", Map.of("body", clothes), List.of(), height);
        ModelPart body = root.getChild("body");
        body.getChild("right_arm").zRot = 0.08f;
        body.getChild("left_arm").zRot = -0.08f;
        body.getChild("right_arm").getChild("extra_hammer").xRot = 0.5f;
        body.getChild("body_mantle_4").xRot = 0.05f;
    }

    private void assertStaysOutside(String when) {
        assertStaysOutside(when, 0.35);
    }

    private void assertStaysOutside(String when, double arm) {
        assertBelow(FLOOR + 0.01, worst(path -> path.contains("mantle"), point -> point.y), "mantle under the floor " + when);
        Box cape = boxes(path -> path.equals("/body/body_mantle_4#0")).getFirst();
        assertBelow(arm, worst(KingdomFolkModelTest::isArm, point -> {
            Vector3f at = cape.local(point);
            return Math.abs(at.x) < 6 && at.y > 0 && at.y < 8 ? at.z - 1 : 0;
        }), "arm out through the cape " + when);
    }

    private void assertStep(String clothes, int strokes, int beat, int from, int to, String when) {
        stand(1, clothes);
        model.swing(HammerSwing.at(beat, strokes), KingdomFolkModel.eased(from / 8f));
        List<Vector3f> hammer = points(path -> path.contains("extra_hammer"));
        List<Vector3f> arm = points(path -> path.startsWith("/body/right_arm#"));
        stand(1, clothes);
        model.swing(HammerSwing.at(beat + 1, strokes), KingdomFolkModel.eased(to / 8f));
        assertBelow(Math.min(from, to) == 0 ? 4 : 11.5, furthest(hammer, points(path -> path.contains("extra_hammer"))), "hammer jumps " + when);
        assertBelow(10.3, furthest(arm, points(path -> path.startsWith("/body/right_arm#"))), "arm jumps " + when);
    }

    private static double furthest(List<Vector3f> from, List<Vector3f> to) {
        double furthest = 0;
        for (int i = 0; i < from.size(); i++) {
            furthest = Math.max(furthest, from.get(i).distance(to.get(i)));
        }
        return furthest;
    }

    private static void assertBelow(double limit, double actual, String message) {
        assertTrue(actual < limit, () -> message + ": " + actual);
    }

    private static boolean isArm(String path) {
        return path.contains("_arm#") || path.contains("sleeves_full") || path.contains("_arm/body_mantle");
    }

    private double inTheBench(float height) {
        float edge = 8 / height;
        return worst(path -> path.contains("mantle"), point -> Math.min(Math.min(point.y - FLOOR + edge, point.z - edge), 3 * edge - point.z));
    }

    private double legsOutOfTheFront() {
        Box front = boxes(path -> path.equals("/body/body_mantle#0")).getFirst();
        return worst(path -> path.contains("leg"), point -> {
            Vector3f at = front.local(point);
            return Math.abs(at.x) < 5 && at.y > 0 && at.y < 9 ? -0.5f - at.z : 0;
        });
    }

    private double legsPastTheSides() {
        Box front = boxes(path -> path.equals("/body/body_mantle#0")).getFirst();
        return worst(path -> path.contains("leg"), point -> {
            Vector3f at = front.local(point);
            return at.y > 0 && at.y < 9 ? Math.abs(at.x) - 5 : -5;
        });
    }

    private double armsInTheLap() {
        Box front = boxes(path -> path.equals("/body/body_mantle#0")).getFirst();
        return worst(path -> isArm(path) && !path.contains("mantle"), front::depth);
    }

    private double inTheMantle(String part) {
        return deepest(part, boxes(path -> path.contains("mantle")));
    }

    private double deepest(String part, List<Box> in) {
        return worst(path -> path.contains(part), point -> in.stream().mapToDouble(box -> box.depth(point)).max().orElseThrow());
    }

    private double hammerInTheSleeve(String clothes) {
        List<String> sleeve = List.of("/body/right_arm#0", "/body/right_arm#1", "/body/right_arm/sleeves_full#0", "/body/right_arm/sleeves_rolled#0", "/body/right_arm/body_" + clothes + "_4#0");
        List<Box> sleeves = boxes(sleeve::contains);
        return worst(path -> path.endsWith("extra_hammer#1") || path.endsWith(BLADE), point -> sleeves.stream().mapToDouble(box -> box.depth(point)).max().orElseThrow());
    }

    private double veilPastTheSleeves() {
        Box body = boxes(path -> path.equals("/body#0")).getFirst();
        double right = worst(path -> path.contains("right_arm/body_mantle"), point -> -body.local(point).x);
        double left = worst(path -> path.contains("left_arm/body_mantle"), point -> body.local(point).x);
        return worst(path -> path.contains("head_veil_2"), point -> Math.max(-body.local(point).x - right, body.local(point).x - left));
    }

    private double worst(Predicate<String> wanted, ToDoubleFunction<Vector3f> by) {
        return boxes(wanted).stream().flatMap(box -> box.points(7).stream()).mapToDouble(by).max().orElseThrow();
    }

    private static float smooth(float x) {
        float t = Mth.clamp(x, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private List<Box> boxes(Predicate<String> wanted) {
        List<Box> boxes = new ArrayList<>();
        root.visit(new PoseStack(), (pose, path, index, cube) -> {
            if (wanted.test(path + "#" + index)) {
                Matrix4f out = new Matrix4f(pose.pose());
                boxes.add(new Box(cube, out, out.invert(new Matrix4f()), out.getScale(new Vector3f())));
            }
        });
        return boxes;
    }

    private record Box(ModelPart.Cube cube, Matrix4f out, Matrix4f in, Vector3f scale) {

        private List<Vector3f> points(int along) {
            List<Vector3f> points = new ArrayList<>();
            for (int i = 0; i < along * along * along; i++) {
                float x = Mth.lerp(i % along / (along - 1f), cube.minX, cube.maxX);
                float y = Mth.lerp(i / along % along / (along - 1f), cube.minY, cube.maxY);
                float z = Mth.lerp(i / along / along / (along - 1f), cube.minZ, cube.maxZ);
                points.add(out.transformPosition(new Vector3f(x, y, z).div(16)).mul(16));
            }
            return points;
        }

        private Vector3f local(Vector3f point) {
            return in.transformPosition(new Vector3f(point).div(16)).mul(16);
        }

        private float depth(Vector3f point) {
            Vector3f at = local(point);
            float x = Math.min(at.x - cube.minX, cube.maxX - at.x) * scale.x;
            float y = Math.min(at.y - cube.minY, cube.maxY - at.y) * scale.y;
            float z = Math.min(at.z - cube.minZ, cube.maxZ - at.z) * scale.z;
            return Math.min(x, Math.min(y, z));
        }
    }

    private List<Vector3f> arms(float height, int posture, boolean mirrored, int time, float talk) {
        reset(height);
        if (posture >= 0) {
            model.sit(KingdomFolkModel.SEATS[posture], 1, time, (float) Math.sin(time * 0.07), mirrored);
        }
        model.talk(talk * talk * (3 - 2 * talk), 0, posture < 0 ? 0 : 1, time, mirrored);
        List<Vector3f> arms = points(path -> path.contains("_arm") && !path.contains("hammer") && !path.contains("lantern"));
        for (Vector3f point : posture < 0 ? List.<Vector3f>of() : arms) {
            assertTrue(Math.min(point.y - FLOOR + 8 / height, point.z - 8 / height) < 0.8f, "an arm in the bench by " + Math.min(point.y - FLOOR + 8 / height, point.z - 8 / height) + ", posture " + posture + ", mirrored " + mirrored);
        }
        return arms;
    }

    private void reset(float height) {
        root.getAllParts().forEach(ModelPart::resetPose);
        model.look = new Look("", "", "", "", Map.of(), List.of(), height);
    }

    private float lowest(Predicate<String> wanted) {
        return points(wanted).stream().map(point -> point.y).max(Float::compare).orElseThrow();
    }

    private List<Vector3f> points(Predicate<String> wanted) {
        List<Vector3f> points = new ArrayList<>();
        root.visit(new PoseStack(), (pose, path, index, cube) -> {
            if (wanted.test(path + "#" + index)) {
                for (int i = 0; i < 8; i++) {
                    points.add(pose.pose().transformPosition(new Vector3f((i & 1) == 0 ? cube.minX : cube.maxX, (i & 2) == 0 ? cube.minY : cube.maxY, (i & 4) == 0 ? cube.minZ : cube.maxZ).div(16)).mul(16));
                }
            }
        });
        return points;
    }
}
