package dev.hifiphile.ooshomedelayfix;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Reviewed launcher version policies and named reflection. No APK reading or method search. */
final class FixedTargets {
    private FixedTargets() { }

    static void requireSupported(String packageName, String versionName, long versionCode, int sdk) {
        boolean supported = "com.android.launcher".equals(packageName) && (
                (sdk == 36 && versionName != null && versionName.matches("16\\.6\\.[0-9]+"))
                || (sdk == 37 && (("17.3.12".equals(versionName) && versionCode == 170030012L)
                || ("17.5.4".equals(versionName) && versionCode == 170050004L)
                || ("17.6.3".equals(versionName) && versionCode == 170060003L))));
        if (!supported) throw new IllegalStateException("Unsupported launcher/Android version: "
                + versionName + " (" + versionCode + "), SDK=" + sdk
                + "; requires 16.6.x on SDK 36, or 17.3.12 / 170030012, 17.5.4 / 170050004 or 17.6.3 / 170060003 on SDK 37");
    }

    static Method method(Class<?> owner, String name, Class<?> returns, Class<?>... params)
            throws ReflectiveOperationException {
        Method result = owner.getDeclaredMethod(name, params);
        int forbidden = Modifier.STATIC | Modifier.NATIVE | Modifier.ABSTRACT;
        if (result.getReturnType() != returns || (result.getModifiers() & forbidden) != 0)
            throw new NoSuchMethodException(owner.getName() + "." + name + " signature/modifier mismatch");
        result.setAccessible(true);
        return result;
    }

    static Constructor<?> constructor(Class<?> owner, Class<?>... params)
            throws ReflectiveOperationException {
        Constructor<?> result = owner.getDeclaredConstructor(params);
        result.setAccessible(true);
        return result;
    }
}
