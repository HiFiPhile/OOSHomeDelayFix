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
    private final String profile;
    private final int layout;
    /** 17.6.3 only: false while the launcher queues controller-finish requests. */
    private final Field recentsStarted;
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

    Cos17Home(ClassLoader loader) throws Exception { this(loader, "17.3.12"); }

    Cos17Home(ClassLoader loader, String version) throws Exception {
        profile = version;
        layout = java.util.Arrays.asList("17.3.12", "17.5.4", "17.6.3").indexOf(version);
        if (layout < 0) throw new IllegalStateException("No ColorOS 17 layout for " + version);
        Class<?> abs = loader.loadClass(pick("com.android.quickstep.v0", "i3", "i3"));
        Class<?> base = loader.loadClass(pick("com.oplus.quickstep.gesture.a", "com.oplus.quickstep.gesture.c", "com.oplus.quickstep.gesture.c"));
        fallback = loader.loadClass(pick("com.android.quickstep.k2", "fo3", "mp3"));
        Class<?> factory = loader.loadClass(pick("com.android.quickstep.k2$a", "co3", "jp3"));
        Class<?> ctl = loader.loadClass(pick("com.android.quickstep.m9", "qz8", "k09"));
        Class<?> rt = loader.loadClass(pick("gi.a", "h09", "d19"));
        Class<?> remote = loader.loadClass(pick("gi.c", "aa9", "fb9"));
        Class<?> all = loader.loadClass(pick("gi.e", "ca9", "hb9"));
        Class<?> multi = loader.loadClass(pick("com.android.quickstep.q4", "xo6", "mq6"));
        Class<?> logic = loader.loadClass(pick("com.android.quickstep.qa", "wna", "cpa"));
        Class<?> end = loader.loadClass("com.android.quickstep.GestureState$GestureEndTarget");
        if (fallback.getSuperclass() != base || base.getSuperclass() != abs
                || abs.getSuperclass() != logic || rt.getSuperclass() != all || !end.isEnum())
            throw new IllegalStateException("ColorOS 17 handler hierarchy mismatch");
        homeTarget = staticField(end, pick("a", "c", "c"), end).get(null);
        if (!(homeTarget instanceof Enum) || !"HOME".equals(((Enum<?>) homeTarget).name()))
            throw new IllegalStateException("ColorOS 17 HOME enum mismatch");
        animate = HookEntry.method(base, pick("s", "C0", "C0"), void.class, float.class, float.class,
                long.class, android.view.animation.Interpolator.class, end,
                android.graphics.PointF.class, boolean.class, boolean.class);
        animateInternal = HookEntry.method(base, pick("t", "D0", "D0"), void.class, float.class, float.class,
                long.class, android.view.animation.Interpolator.class, end,
                android.graphics.PointF.class, boolean.class, boolean.class);
        selectedTarget = field(base, pick("S1", "Y1", "c2"), end);
        gestureStarted = HookEntry.method(base, pick("G0", "Z", "Z"), void.class, boolean.class, boolean.class);
        overHome = field(fallback, pick("G3", "O3", "S3"), boolean.class);
        canPip = field(fallback, pick("J3", "R3", "V3"), boolean.class);
        canceled = field(abs, pick("W", "c0", "c0"), boolean.class);
        split = field(logic, pick("s", "y", "y"), boolean.class);
        options = field(base, pick("k2", "q2", "u2"), int.class);
        handles = field(logic, pick("o", "u", "u"), Array.newInstance(loader.loadClass(pick("com.android.quickstep.ea$a", "na9", "tb9")), 0).getClass());
        cancel = HookEntry.method(abs, pick("y", "l", "l"), void.class);
        reset = HookEntry.method(base, pick("S0", "e0", "e0"), void.class);
        controllerFinish = layout > 0
                ? HookEntry.method(ctl, "g", void.class, Runnable.class, boolean.class, boolean.class)
                : HookEntry.method(ctl, "i", void.class, boolean.class, boolean.class, Runnable.class);
        // Previously optional observations become mandatory for direct-home execution.
        finish = HookEntry.method(fallback, pick("I", "x", "x"), void.class, Runnable.class);
        startHome = HookEntry.method(fallback, pick("e4", "L2", "M2"), void.class, factory, remote);
        controller = field(abs, pick("P", "V", "V"), ctl);
        finishRequested = field(ctl, "i", boolean.class);
        targets = field(abs, pick("Q", "W", "W"), rt);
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
        runningWindows = field(abs, pick("h0", "n0", "n0"), Array.newInstance(loader.loadClass(pick("com.android.quickstep.qa$b", "una", "apa")), 0).getClass());
        activeFactory = field(fallback, pick("F3", "N3", "R3"), factory);
        handlerState = field(abs, pick("V", "b0", "b0"), multi);
        stateValue = field(multi, "e", int.class);
        invalidFlag = staticField(abs, pick("X0", "c1", "e1"), int.class).getInt(null);
        receivedFlag = staticField(abs, pick("U0", "Z0", "b1"), int.class).getInt(null);
        recentsStarted = layout == 2 ? staticField(loader.loadClass("wa7"), "y", boolean.class) : null;
        completedFlag = staticField(abs, pick("a1", "f1", "h1"), int.class).getInt(null);
        if (Integer.bitCount(completedFlag) != 1 || completedFlag == invalidFlag || completedFlag == receivedFlag
                || Integer.bitCount(invalidFlag) != 1 || Integer.bitCount(receivedFlag) != 1 || invalidFlag == receivedFlag)
            throw new IllegalStateException("Invalid direct-home state flags");
    }

    /** Fixed member name for the selected layout: 17.3.12, 17.5.4, 17.6.3. */
    private String pick(String v17312, String v1754, String v1763) {
        return layout == 0 ? v17312 : layout == 1 ? v1754 : v1763;
    }

    // Only the reviewed 17.3.12, 17.5.4 and 17.6.3 layouts. No method enumeration or runtime APK reading.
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
            // 17.6.3 queues finish requests until Recents really starts and may drop that queue
            // on cleanup. Never cancel the gesture for a callback that might not arrive.
            if (recentsStarted != null && !recentsStarted.getBoolean(null))
                return skip(owner, "recents_start_pending");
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
                if (layout > 0) controllerFinish.invoke(ctl, done, false, true);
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
