package dev.hifiphile.ooshomedelayfix;

import android.app.ActivityManager;
import android.app.PictureInPictureParams;
import android.os.Handler;
import android.os.Looper;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

/** Fixed ColorOS 17 / reviewed launcher Direct Home adapter. Special cases retain native handling. */
final class Cos17Home {
    private final java.util.concurrent.atomic.AtomicLong generation = new java.util.concurrent.atomic.AtomicLong();
    private final Class<?> fallback;
    private final boolean layout1754;
    private final String profile;
    private final Object homeTarget;
    private final Method animate, animateInternal, gestureStarted;
    private final Field overHome, canPip, canceled, split, options, handles, selectedTarget;
    private final Method cancel, reset, finish, controllerFinish, startHome;
    private final Field controller, finishRequested, targets, apps, allowPip, flexible, mode, activityType;
    private final Field runningWindows, activeFactory, handlerState, stateValue, taskInfo, pipParams;
    private final int invalidFlag, receivedFlag, completedFlag;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<Object, Long> claimed = new WeakHashMap<>();
    private final Map<Object, Long> pending = new WeakHashMap<>();

    Cos17Home(ClassLoader loader) throws Exception { this(loader, false); }

    Cos17Home(ClassLoader loader, boolean layout1754) throws Exception {
        this.layout1754 = layout1754;
        profile = layout1754 ? "17.5.4" : "17.3.12";
        Class<?> abs = loader.loadClass(layout1754 ? "i3" : "com.android.quickstep.v0");
        Class<?> base = loader.loadClass(layout1754 ? "com.oplus.quickstep.gesture.c" : "com.oplus.quickstep.gesture.a");
        fallback = loader.loadClass(layout1754 ? "fo3" : "com.android.quickstep.k2");
        Class<?> factory = loader.loadClass(layout1754 ? "co3" : "com.android.quickstep.k2$a");
        Class<?> ctl = loader.loadClass(layout1754 ? "qz8" : "com.android.quickstep.m9");
        Class<?> rt = loader.loadClass(layout1754 ? "h09" : "gi.a");
        Class<?> remote = loader.loadClass(layout1754 ? "aa9" : "gi.c");
        Class<?> all = loader.loadClass(layout1754 ? "ca9" : "gi.e");
        Class<?> multi = loader.loadClass(layout1754 ? "xo6" : "com.android.quickstep.q4");
        Class<?> logic = loader.loadClass(layout1754 ? "wna" : "com.android.quickstep.qa");
        Class<?> end = loader.loadClass("com.android.quickstep.GestureState$GestureEndTarget");
        if (fallback.getSuperclass() != base || base.getSuperclass() != abs
                || abs.getSuperclass() != logic || rt.getSuperclass() != all || !end.isEnum())
            throw new IllegalStateException("ColorOS 17 handler hierarchy mismatch");
        homeTarget = staticField(end, layout1754 ? "c" : "a", end).get(null);
        if (!(homeTarget instanceof Enum) || !"HOME".equals(((Enum<?>) homeTarget).name()))
            throw new IllegalStateException("ColorOS 17 HOME enum mismatch");
        animate = HookEntry.method(base, layout1754 ? "C0" : "s", void.class, float.class, float.class,
                long.class, android.view.animation.Interpolator.class, end,
                android.graphics.PointF.class, boolean.class, boolean.class);
        animateInternal = HookEntry.method(base, layout1754 ? "D0" : "t", void.class, float.class, float.class,
                long.class, android.view.animation.Interpolator.class, end,
                android.graphics.PointF.class, boolean.class, boolean.class);
        selectedTarget = field(base, layout1754 ? "Y1" : "S1", end);
        gestureStarted = HookEntry.method(base, layout1754 ? "Z" : "G0", void.class, boolean.class, boolean.class);
        overHome = field(fallback, layout1754 ? "O3" : "G3", boolean.class);
        canPip = field(fallback, layout1754 ? "R3" : "J3", boolean.class);
        canceled = field(abs, layout1754 ? "c0" : "W", boolean.class);
        split = field(logic, layout1754 ? "y" : "s", boolean.class);
        options = field(base, layout1754 ? "q2" : "k2", int.class);
        handles = field(logic, layout1754 ? "u" : "o", Array.newInstance(loader.loadClass(layout1754 ? "na9" : "com.android.quickstep.ea$a"), 0).getClass());
        cancel = HookEntry.method(abs, layout1754 ? "l" : "y", void.class);
        reset = HookEntry.method(base, layout1754 ? "e0" : "S0", void.class);
        controllerFinish = layout1754
                ? HookEntry.method(ctl, "g", void.class, Runnable.class, boolean.class, boolean.class)
                : HookEntry.method(ctl, "i", void.class, boolean.class, boolean.class, Runnable.class);
        // Previously optional observations become mandatory for direct-home execution.
        finish = HookEntry.method(fallback, layout1754 ? "x" : "I", void.class, Runnable.class);
        startHome = HookEntry.method(fallback, layout1754 ? "L2" : "e4", void.class, factory, remote);
        controller = field(abs, layout1754 ? "V" : "P", ctl);
        finishRequested = field(ctl, "i", boolean.class);
        targets = field(abs, layout1754 ? "W" : "Q", rt);
        apps = field(all, "b", Array.newInstance(remote, 0).getClass());
        allowPip = field(remote, "p", boolean.class);
        flexible = field(remote, "u", boolean.class);
        taskInfo = field(remote, "o", ActivityManager.RunningTaskInfo.class);
        pipParams = ActivityManager.RunningTaskInfo.class.getField("pictureInPictureParams");
        if (pipParams.getType() != PictureInPictureParams.class || java.lang.reflect.Modifier.isStatic(pipParams.getModifiers()))
            throw new NoSuchFieldException("Unexpected PiP parameters layout");
        pipParams.setAccessible(true);
        mode = field(remote, "c", int.class);
        activityType = field(remote, "s", int.class);
        runningWindows = field(abs, layout1754 ? "n0" : "h0", Array.newInstance(loader.loadClass(layout1754 ? "una" : "com.android.quickstep.qa$b"), 0).getClass());
        activeFactory = field(fallback, layout1754 ? "N3" : "F3", factory);
        handlerState = field(abs, layout1754 ? "b0" : "V", multi);
        stateValue = field(multi, "e", int.class);
        invalidFlag = staticField(abs, layout1754 ? "c1" : "X0", int.class).getInt(null);
        receivedFlag = staticField(abs, layout1754 ? "Z0" : "U0", int.class).getInt(null);
        completedFlag = staticField(abs, layout1754 ? "f1" : "a1", int.class).getInt(null);
        if (Integer.bitCount(completedFlag) != 1 || completedFlag == invalidFlag || completedFlag == receivedFlag
                || Integer.bitCount(invalidFlag) != 1 || Integer.bitCount(receivedFlag) != 1 || invalidFlag == receivedFlag)
            throw new IllegalStateException("Invalid direct-home state flags");
    }

    // Only the reviewed 17.3.12 and 17.5.4 layouts. No method enumeration or runtime APK reading.
    void install() throws Throwable {
        java.util.ArrayList<de.robv.android.xposed.XC_MethodHook.Unhook> hooks = new java.util.ArrayList<>();
        try {
            hooks.add(de.robv.android.xposed.XposedBridge.hookMethod(gestureStarted,
                    new de.robv.android.xposed.XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    // Any new gesture, including stock-launcher gestures, invalidates an old request.
                    generation.incrementAndGet();
                }
            }));
            hooks.add(de.robv.android.xposed.XposedBridge.hookMethod(animate,
                    new de.robv.android.xposed.XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!fallback.isInstance(p.thisObject) || p.args[4] != homeTarget) return;
                    HookEntry.begin(p.thisObject, "HOME_SELECTED profile=cos17-" + profile);
                    if (tryHome(p.thisObject, p.args[4])) p.setResult(null);
                    else {
                        pending.put(p.thisObject, generation.get());
                        HookEntry.trace(p.thisObject, "DIRECT_HOME_DEFERRED awaiting_native_animation_stage");
                    }
                }
            }));
            hooks.add(de.robv.android.xposed.XposedBridge.hookMethod(animateInternal,
                    new de.robv.android.xposed.XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!fallback.isInstance(p.thisObject) || p.args[4] != homeTarget) return;
                    // Only retry an observed HOME request from this gesture. Never intercept
                    // a delayed callback after a newer gesture or a different selected target.
                    if (!Long.valueOf(generation.get()).equals(pending.get(p.thisObject))) return;
                    try {
                        if (selectedTarget.get(p.thisObject) != homeTarget) {
                            pending.remove(p.thisObject);
                            HookEntry.trace(p.thisObject, "DIRECT_HOME_RETRY_SKIPPED target_changed");
                            return;
                        }
                    } catch (Exception error) { HookEntry.fault("direct-retry-target", error); return; }
                    HookEntry.trace(p.thisObject, "DIRECT_HOME_RETRY native_animation_stage");
                    if (tryHome(p.thisObject, p.args[4])) p.setResult(null);
                    else HookEntry.trace(p.thisObject, "DIRECT_HOME_FALLBACK native_gesture");
                }
            }));
        } catch (Throwable error) {
            for (de.robv.android.xposed.XC_MethodHook.Unhook hook : hooks) {
                try { hook.unhook(); } catch (Throwable ignored) { }
            }
            throw error;
        }
    }

    private boolean plainHomeCandidate(Object owner) throws Exception {
        if (!fallback.isInstance(owner)) return skip(owner, "not_fallback_handler");
        if (overHome.getBoolean(owner)) return skip(owner, "already_over_home");
        if (canPip.getBoolean(owner)) return skip(owner, "pip_selected");
        if (canceled.getBoolean(owner)) return skip(owner, "handler_canceled");
        if (split.getBoolean(owner)) return skip(owner, "staged_split");
        if (options.getInt(owner) != 0) return skip(owner, "special_selection=" + options.getInt(owner));
        Object array = handles.get(owner);
        if (array == null || Array.getLength(array) != 1)
            return skip(owner, "remote_handles=" + (array == null ? -1 : Array.getLength(array)));
        return true;
    }

    private static Field field(Class<?> owner, String name, Class<?> type) throws Exception {
        return field(owner, name, type, false);
    }
    private static Field staticField(Class<?> owner, String name, Class<?> type) throws Exception {
        return field(owner, name, type, true);
    }
    private static Field field(Class<?> owner, String name, Class<?> type, boolean isStatic) throws Exception {
        Field value = owner.getDeclaredField(name);
        if (value.getType() != type || java.lang.reflect.Modifier.isStatic(value.getModifiers()) != isStatic)
            throw new NoSuchFieldException(owner.getName() + "." + name + " type/static mismatch");
        value.setAccessible(true);
        return value;
    }

    private boolean skip(Object owner, String reason) {
        HookEntry.trace(owner, "DIRECT_HOME_SKIPPED " + reason); return false;
    }

    boolean tryHome(final Object owner, Object target) {
        if (target != homeTarget) return false;
        if (Looper.myLooper() != Looper.getMainLooper()) return skip(owner, "not_main_thread");
        if (Long.valueOf(generation.get()).equals(claimed.get(owner))) return true; // Never start a second animation on this handler.
        final Object ctl;
        try {
            if (!plainHomeCandidate(owner)) return false;
            ctl = controller.get(owner);
            int flags = stateValue.getInt(handlerState.get(owner));
            if (ctl == null) return skip(owner, "controller_missing");
            if (finishRequested.getBoolean(ctl)) return skip(owner, "controller_finishing");
            if ((flags & invalidFlag) != 0) return skip(owner, "handler_invalidated");
            if ((flags & receivedFlag) == 0) return skip(owner, "controller_not_received");
            if ((flags & completedFlag) == 0) return skip(owner, "gesture_not_completed");
            if (activeFactory.get(owner) != null) return skip(owner, "home_factory_exists");
            Object windows = runningWindows.get(owner);
            if (windows != null && Array.getLength(windows) != 0) return skip(owner, "window_already_started");
            Object targetSet = targets.get(owner);
            if (targetSet == null) return skip(owner, "no_targets");
            Object array = apps.get(targetSet);
            if (array == null || Array.getLength(array) == 0) return skip(owner, "no_app_targets");
            int closingApps = 0;
            for (int i = 0; i < Array.getLength(array); i++) {
                Object a = Array.get(array, i);
                if (a == null) return skip(owner, "null_app_target");
                if (flexible.getBoolean(a)) return skip(owner, "flexible_window");
                Object info = taskInfo.get(a);
                if (allowPip.getBoolean(a)) {
                    // PiP capability/parameters alone do not mean this HOME gesture enters PiP.
                    // The reviewed launcher's internal animation checks auto-enter explicitly.
                    if (info == null) return skip(owner, "pip_task_unknown");
                    PictureInPictureParams params = (PictureInPictureParams) pipParams.get(info);
                    if (params != null && params.isAutoEnterEnabled()) return skip(owner, "pip_auto_enter");
                }
                if (mode.getInt(a) == 1 && activityType.getInt(a) == 1) closingApps++;
            }
            if (closingApps != 1) return skip(owner, "closing_apps=" + closingApps);
        } catch (Exception error) { HookEntry.fault("direct-eligibility", error); return false; }
        final long token = generation.get();
        claimed.put(owner, token);
        new DirectHomeSequence(new DirectHomeSequence.Host() {
            public void cancel() throws Exception { cancel.invoke(owner); }
            public void finish(Runnable done) throws Exception { finish.invoke(owner, done); }
            public void finishController(Runnable done) throws Exception {
                if (layout1754) controllerFinish.invoke(ctl, done, false, true);
                else controllerFinish.invoke(ctl, false, true, done);
            }
            public void post(Runnable action) {
                if (!main.post(action)) HookEntry.fault("direct-post", new IllegalStateException("Main looper stopped"));
            }
            public boolean current() { return token == generation.get(); }
            public void reset() throws Exception { reset.invoke(owner); }
            public void home() throws Exception { startHome.invoke(owner, new Object[]{null, null}); }
            public void event(String message) { HookEntry.trace(owner, message); }
            public void fault(String stage, Throwable error) { HookEntry.fault(stage, error); }
        }).start();
        return true;
    }
}
