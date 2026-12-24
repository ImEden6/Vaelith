package com.mervyn.vaelith.client;

import com.mervyn.vaelith.client.Wardrobe.Look;
import com.mervyn.vaelith.entity.Whetting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KingdomFolkModelTest {

    private static final float FLOOR = 24.016f;
    private static final String BLADE = "extra_hammer#2";
    private static final float[] HEIGHTS = {0.95f, 1, 1.04f};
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
