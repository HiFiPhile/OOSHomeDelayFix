package dev.hifiphile.ooshomedelayfix;

public final class FixedTargetsTest {
    private static int checks;
    interface Action { void run() throws Exception; }
    private static void pass(Action action) throws Exception { action.run(); checks++; }
    private static void reject(Action action, Class<? extends Exception> expected) throws Exception {
        try { action.run(); }
        catch (Exception error) {
            if (!expected.isInstance(error)) throw error;
            checks++; return;
        }
        throw new AssertionError("Unexpected acceptance");
    }
    static class Host {
        private Host(long duration) { }
        private boolean named(int value) { return true; }
        private void overload() { }
        private void overload(long value) { }
        static void staticMethod() { }
        native void nativeMethod();
    }
    static class Child extends Host { Child() { super(0); } }
    abstract static class AbstractHost { abstract void abstractMethod(); }

    public static void main(String[] args) throws Exception {
        String pkg = "com.android.launcher";
        for (int patch : new int[]{0,5,11,17,20,21,999}) {
            String name = "16.6." + patch;
            long code = 160060000L + patch;
            pass(() -> FixedTargets.requireSupported(pkg, name, code, 36));
            // versionCode is diagnostic only; no exact-code allowlist remains.
            pass(() -> FixedTargets.requireSupported(pkg, name, code+1000, 36));
            reject(() -> FixedTargets.requireSupported(pkg, name, code, 35), IllegalStateException.class);
            reject(() -> FixedTargets.requireSupported(pkg, name, code, 37), IllegalStateException.class);
            reject(() -> FixedTargets.requireSupported("other.launcher", name, code, 36), IllegalStateException.class);
        }
        for (String name : new String[]{null,"","16.6","16.6.","16.6.x","16.6.-1",
                "16.6.20-beta","16.6.20.1","16.6.20\n"," 16.6.20","16.6.20 ",
                "16.60.20","16.7.20","15.6.20","17.6.20","116.6.20","16a6b20"})
            reject(() -> FixedTargets.requireSupported(pkg,name,160060020L,36), IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(null,"16.6.20",160060020L,36), IllegalStateException.class);
        pass(() -> FixedTargets.requireSupported(pkg,"17.3.12",170030012L,37));
        for (String name : new String[]{"17.3.11","17.3.13","17.3.12-beta","17.3.12.1","17.4.12",null})
            reject(() -> FixedTargets.requireSupported(pkg,name,170030012L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.3.12",170030013L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.3.12",170030012L,36),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported("other.launcher","17.3.12",170030012L,37),IllegalStateException.class);
        pass(() -> FixedTargets.requireSupported(pkg,"17.5.4",170050004L,37));
        for (String name : new String[]{"17.5.3","17.5.5","17.5.4-beta","17.5.4.1"})
            reject(() -> FixedTargets.requireSupported(pkg,name,170050004L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.5.4",170050005L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.5.4",170030012L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.3.12",170050004L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.5.4",170050004L,36),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported("other.launcher","17.5.4",170050004L,37),IllegalStateException.class);
        pass(() -> FixedTargets.requireSupported(pkg,"17.6.3",170060003L,37));
        for (String name : new String[]{"17.6.2","17.6.4","17.6.3-beta","17.6.3.1"})
            reject(() -> FixedTargets.requireSupported(pkg,name,170060003L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.6.3",170060004L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.6.3",170050004L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.5.4",170060003L,37),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported(pkg,"17.6.3",170060003L,36),IllegalStateException.class);
        reject(() -> FixedTargets.requireSupported("other.launcher","17.6.3",170060003L,37),IllegalStateException.class);
        pass(() -> FixedTargets.constructor(Host.class,long.class));
        reject(() -> FixedTargets.constructor(Host.class,int.class), NoSuchMethodException.class);
        pass(() -> FixedTargets.method(Host.class,"named",boolean.class,int.class));
        pass(() -> FixedTargets.method(Host.class,"overload",void.class));
        pass(() -> FixedTargets.method(Host.class,"overload",void.class,long.class));
        reject(() -> FixedTargets.method(Host.class,"renamed",boolean.class,int.class), NoSuchMethodException.class);
        reject(() -> FixedTargets.method(Host.class,"named",void.class,int.class), NoSuchMethodException.class);
        reject(() -> FixedTargets.method(Host.class,"named",boolean.class,long.class), NoSuchMethodException.class);
        reject(() -> FixedTargets.method(Child.class,"named",boolean.class,int.class), NoSuchMethodException.class);
        reject(() -> FixedTargets.method(Host.class,"staticMethod",void.class), NoSuchMethodException.class);
        reject(() -> FixedTargets.method(Host.class,"nativeMethod",void.class), NoSuchMethodException.class);
        reject(() -> FixedTargets.method(AbstractHost.class,"abstractMethod",void.class), NoSuchMethodException.class);
        System.out.println("PASS: " + checks + " fixed-target checks; 16.6.x acceptance, other series/malformed versions rejected, SDK gate and exact member signatures/modifiers");
    }
}
