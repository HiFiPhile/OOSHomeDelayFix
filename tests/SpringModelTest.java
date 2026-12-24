package dev.hifiphile.ooshomedelayfix;

import com.android.quickstep.util.animation.SpringForce;
import java.lang.reflect.Field;
import java.util.Arrays;

/** Runs against the supplied launcher's decompiled SpringForce, not a mock solver. */
public final class SpringModelTest {
    public static void main(String[] args) throws Exception {
        int samples = 0;
        for (float damping : new float[]{0.5f, 1.0f, 1.5f}) {
            for (float stiffness : new float[]{50f, 200f, 1500f}) {
                for (float velocity : new float[]{-1800f, 0f, 1600f}) {
                    float[] original = pairs(stiffness, velocity);
                    float[] copy = original.clone();
                    float[] tuned = SpringParameters.accelerated(original);
                    check(Arrays.equals(original, copy), "Input must remain unchanged");
                    SpringForce normal = force(stiffness, damping);
                    SpringForce fast = force(tuned[0], damping);
                    for (int t = 8; t <= 352; t += 8) {
                        float[] expected = state(normal.updateValues(100, velocity, t * SpringParameters.SPEED));
                        float[] actual = state(fast.updateValues(100, tuned[1], t));
                        near(actual[0], expected[0]);
                        near(actual[1], expected[1] * SpringParameters.SPEED);
                        samples++;
                    }
                }
            }
        }
        for (float damping : new float[]{0.5f, 1.0f, 1.5f}) {
            long normal = settle(200, 0, damping);
            long previous = settle(1800, 0, damping);
            long fast = settle(200 * SpringParameters.SPEED * SpringParameters.SPEED, 0, damping);
            check(fast < previous * 0.75, "New spring must naturally settle sooner than v0.5");
            check(fast < normal * 0.65, "Accelerated spring must naturally settle sooner");
            System.out.println("Natural equilibrium damping=" + damping + " originalMs=" + normal + " v05Ms=" + previous + " tunedMs=" + fast);
        }
        for (float invalid : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1f, 0f, Float.MAX_VALUE}) {
            float[] values = pairs(invalid, 0);
            try { SpringParameters.accelerated(values); throw new AssertionError("Accepted invalid stiffness"); }
            catch (IllegalArgumentException expected) { }
        }
        for (float invalid : new float[]{Float.NaN, Float.NEGATIVE_INFINITY, Float.MAX_VALUE}) {
            try { SpringParameters.accelerated(pairs(200, invalid)); throw new AssertionError("Accepted invalid velocity"); }
            catch (IllegalArgumentException expected) { }
        }
        System.out.println("PASS: " + samples + " trajectory samples across under/critical/over damping; natural convergence; invalid-input rejection; no input mutation");
        System.out.println("NOT TESTED: Android surfaces, LSPosed lifecycle, physical gesture behavior");
    }
    private static float[] pairs(float k, float v) {
        float[] result = new float[12];
        for (int i = 0; i < 12; i += 2) { result[i] = k; result[i + 1] = v; }
        return result;
    }
    private static SpringForce force(float k, float damping) {
        SpringForce result = new SpringForce(12).setStiffness(k).setDampingRatio(damping);
        result.setValueThreshold(0.01);
        return result;
    }
    private static long settle(float k, float velocity, float damping) throws Exception {
        SpringForce force = force(k, damping);
        float position = 100;
        for (long t = 8; t <= 10000; t += 8) {
            float[] s = state(force.updateValues(position, velocity, 8));
            position = s[0]; velocity = s[1];
            if (force.isAtEquilibrium(position, velocity)) return t;
        }
        throw new AssertionError("Failed natural equilibrium");
    }
    private static float[] state(Object mass) throws Exception {
        Field position = mass.getClass().getDeclaredField("mValue");
        Field velocity = mass.getClass().getDeclaredField("mVelocity");
        position.setAccessible(true); velocity.setAccessible(true);
        return new float[]{position.getFloat(mass), velocity.getFloat(mass)};
    }
    private static void near(float actual, float expected) {
        check(Float.isFinite(actual) && Math.abs(actual - expected) <= 0.002f + Math.abs(expected) * 0.00001f,
                "Trajectory mismatch: " + actual + " vs " + expected);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
