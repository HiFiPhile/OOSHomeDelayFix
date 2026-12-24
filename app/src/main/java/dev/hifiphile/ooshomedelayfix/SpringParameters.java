package dev.hifiphile.ooshomedelayfix;

/** Time compression of spring dynamics: k *= speed^2, initial velocity *= speed. */
final class SpringParameters {
    static final int SPEED = 6;
    static final long FADE_MS = 120L;

    static float[] accelerated(float[] original) {
        if (original.length != 12) throw new IllegalArgumentException("Expected six spring pairs");
        float[] result = original.clone();
        for (int i = 0; i < original.length; i++) {
            float value = original[i];
            if (!Float.isFinite(value) || (i % 2 == 0 && value <= 0)) {
                throw new IllegalArgumentException("Invalid spring input");
            }
            result[i] = value * (i % 2 == 0 ? SPEED * SPEED : SPEED);
            if (!Float.isFinite(result[i])) throw new IllegalArgumentException("Spring overflow");
        }
        return result;
    }
}
