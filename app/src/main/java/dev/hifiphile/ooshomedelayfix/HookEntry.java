package dev.hifiphile.ooshomedelayfix;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.PointF;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.animation.Interpolator;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Fixed-version HOME handling, fallback spring tuning and lifecycle diagnostics. */
public final class HookEntry implements IXposedHookLoadPackage {
    private static final String TAG = "OOSHomeDelayFix";
    private static final String TARGET = "com.android.launcher";
    private static final int MAX_TRACES = 40;
    private static final AtomicBoolean ATTACHED = new AtomicBoolean();
    private static final Map<Object, Timing> TIMINGS = new WeakHashMap<>();
    private static int nextTrace;
    private static volatile boolean debug;

    @Override public void handleLoadPackage(final XC_LoadPackage.LoadPackageParam lp) {
        if (!TARGET.equals(lp.packageName) || !TARGET.equals(lp.processName)) return;
        XposedHelpers.findAndHookMethod(Application.class, "attach", Context.class, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam param) {
                if (param.hasThrowable() || !ATTACHED.compareAndSet(false, true)) return;
                try {
                    Context context = (Context) param.args[0];
                    RuntimeBridge.start(context);
                    PackageInfo info = context.getPackageManager().getPackageInfo(TARGET, 0);
                    RuntimeBridge.launcher(info.versionName + " (" + info.getLongVersionCode() + ")");
                    FixedTargets.requireSupported(info.packageName, info.versionName,
                            info.getLongVersionCode(), Build.VERSION.SDK_INT);
                    status((Build.VERSION.SDK_INT == 37 ? "COS17_VERSION_OK launcher=" : "SERIES_VERSION_OK launcher=") + info.versionName + " (" + info.getLongVersionCode() + ")");
                    if (Build.VERSION.SDK_INT == 37) {
                        new Cos17Home(lp.classLoader, "17.5.4".equals(info.versionName)).install();
                        status("ACTIVE: module=0.10.5-coloros17, launcher=" + info.versionName
                                + " (" + info.getLongVersionCode()
                                + "), mode=direct-home, bindings=fixed, profile=cos17-" + info.versionName + ", specialCases=native");
                    } else install(lp.classLoader, info);
                } catch (Throwable error) {
                    status("INACTIVE: " + error);
                }
            }
        });
    }

    private static void install(ClassLoader loader, PackageInfo info) throws Throwable {
        final Class<?> fallback = loader.loadClass("com.android.quickstep.FallbackSwipeHandler");
        Class<?> factory = loader.loadClass("com.android.quickstep.FallbackSwipeHandler$FallbackHomeAnimationFactory");
        Class<?> base = loader.loadClass("com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler");
        Class<?> endTarget = loader.loadClass("com.android.quickstep.GestureState$GestureEndTarget");
        Class<?> remote = loader.loadClass("com.android.systemui.shared.system.RemoteAnimationTargetCompat");
        Class<?> animatedFloat = loader.loadClass("com.android.quickstep.AnimatedFloat");
        Class<?> abs = loader.loadClass("com.android.quickstep.AbsSwipeUpHandler");
        Class<?> logic = loader.loadClass("com.android.quickstep.SwipeUpAnimationLogic");
        Class<?> stack = loader.loadClass("com.oplus.quickstep.views.StackPagedViewEx");
        Class<?> recents = loader.loadClass("com.android.quickstep.views.RecentsView");
        Class<?> impl = loader.loadClass("com.android.quickstep.views.OplusRecentsViewImpl");
        if (!base.isAssignableFrom(fallback) || !abs.isAssignableFrom(base)
                || !logic.isAssignableFrom(abs) || !stack.isAssignableFrom(recents)
                || !recents.isAssignableFrom(impl))
            throw new IllegalStateException("Incompatible handler/view hierarchy");
        final Field runningOverHome = field(fallback, "mRunningOverHome", boolean.class);
        final Field outer = field(factory, "this$0", fallback);
        final Field alpha = field(factory, "mHomeAlpha", animatedFloat);
        final Field alphaValue = field(animatedFloat, "value", float.class);
        Constructor<?> factoryConstructor = FixedTargets.constructor(factory, fallback, long.class);
        Method animate = method(base, "animateToProgress", void.class, float.class, float.class,
                long.class, Interpolator.class, endTarget, PointF.class, boolean.class, boolean.class);
        Method startHome = observer(fallback, "startHomeIntent", void.class, factory, remote);
        Method homeAppeared = method(factory, "handleHomeTaskAppeared", boolean.class,
                Array.newInstance(remote, 0).getClass());
        Method atomic = method(factory, "playAtomicAnimation", void.class, float.class);
        Method rectEnd = observer(factory, "onRectAnimationEnd", void.class);
        Method finish = observer(fallback, "finishRecentsControllerToHome", void.class, Runnable.class);
        LifecycleTrace optionalTrace = null;
        try { optionalTrace = new LifecycleTrace(loader); }
        catch (Exception error) { status("STATE_TRACE_SKIPPED: " + error); }
        final LifecycleTrace lifecycle = optionalTrace;
        final SpringSpeed springSpeed = new SpringSpeed(loader);
        final DirectHome directHome = new DirectHome(loader, springSpeed);
        final ScrollHandoff scrollHandoff = new ScrollHandoff(loader, springSpeed);
        springSpeed.setTunedListener(scrollHandoff);

        // Resolve every mandatory member before installing observers.
        ArrayList<XC_MethodHook.Unhook> hooks = new ArrayList<>();
        try {
            if (lifecycle != null) {
                ArrayList<XC_MethodHook.Unhook> observers = new ArrayList<>();
                try { lifecycle.install(observers); hooks.addAll(observers); }
                catch (Throwable error) {
                    for (XC_MethodHook.Unhook hook : observers) hook.unhook();
                    status("STATE_TRACE_SKIPPED install: " + error);
                }
            }
            springSpeed.install(hooks);
            scrollHandoff.install(hooks);
            hooks.add(XposedBridge.hookMethod(animate, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (!fallback.isInstance(p.thisObject)) return;
                    Object target = p.args[4];
                    if (!(target instanceof Enum) || !"HOME".equals(((Enum<?>) target).name())) return;
                    begin(p.thisObject, "HOME_SELECTED requestedDurationMs=" + p.args[2]);
                    if (lifecycle != null) lifecycle.bind(p.thisObject);
                    if (directHome.tryHome(p.thisObject, target)) p.setResult(null);
                    else trace(p.thisObject, "DIRECT_HOME_FALLBACK native_gesture");
                }
            }));
            hooks.add(XposedBridge.hookMethod(factoryConstructor, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    try {
                        long original = (Long) p.args[1];
                        if (original > SpringParameters.FADE_MS && springSpeed.plainHome(p.args[0])) {
                            p.args[1] = SpringParameters.FADE_MS;
                            trace(p.args[0], "FACTORY_FADE_CAP durationMs=" + original + "->" + SpringParameters.FADE_MS);
                        }
                    } catch (Throwable error) { fault("factory-fade", error); }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable()) return;
                    try {
                        trace(p.args[0], "FACTORY durationMs=" + p.args[1]
                                + " homeAlpha=" + alphaValue.getFloat(alpha.get(p.thisObject))
                                + " runningOverHome=" + runningOverHome.getBoolean(p.args[0])
                                + " earlyAlphaPatch=false");
                    } catch (Throwable error) { fault("factory-observe", error); }
                }
            }));
            if (startHome != null) hooks.add(XposedBridge.hookMethod(startHome, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    trace(p.thisObject, "START_HOME_INTENT");
                }
            }));
            hooks.add(XposedBridge.hookMethod(homeAppeared, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (!p.hasThrowable() && Boolean.TRUE.equals(p.getResult())) {
                        traceOuter(outer, p.thisObject, "HOME_TARGET_APPEARED");
                        try { scrollHandoff.homeAppeared(outer.get(p.thisObject)); }
                        catch (Throwable error) { fault("handoff-home", error); }

                    }
                }
            }));
            hooks.add(XposedBridge.hookMethod(atomic, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    traceOuter(outer, p.thisObject, "ATOMIC_ANIMATION_START");
                }
            }));
            if (rectEnd != null) hooks.add(XposedBridge.hookMethod(rectEnd, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    traceOuter(outer, p.thisObject, "RECT_ANIMATION_END");
                }
            }));
            if (finish != null) hooks.add(XposedBridge.hookMethod(finish, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    trace(p.thisObject, "FINISH_RECENTS_REQUESTED");
                }
            }));
            status("ACTIVE: module=0.10.5-coloros17, launcher=" + info.versionName + " (" + info.getLongVersionCode() + "), mode=direct-home, bindings=fixed, fallbackSpringSpeed=" + SpringParameters.SPEED + ", fadeCapMs=" + SpringParameters.FADE_MS + ", windowForcedCompletion=false, scrollHandoff=true, timingLimit=" + MAX_TRACES);
        } catch (Throwable error) {
            for (XC_MethodHook.Unhook hook : hooks) {
                try { hook.unhook(); } catch (Throwable ignored) { }
            }
            throw error;
        }
    }

    static Field field(Class<?> type, String name, Class<?> expected) throws Exception {
        Field result = type.getDeclaredField(name);
        if (result.getType() != expected
                || java.lang.reflect.Modifier.isStatic(result.getModifiers()) != name.startsWith("STATE_"))
            throw new NoSuchFieldException(type.getName() + "." + name + " type/static mismatch");
        result.setAccessible(true);
        return result;
    }

    static Method method(Class<?> type, String name, Class<?> returns, Class<?>... args)
            throws Exception {
        return FixedTargets.method(type, name, returns, args);
    }

    static Method observer(Class<?> type, String name, Class<?> returns, Class<?>... args) {
        try { return method(type, name, returns, args); }
        catch (Exception error) { status("OBSERVER_SKIPPED " + name + ": " + error); return null; }
    }

    private static void traceOuter(Field outer, Object factory, String event) {
        try { trace(outer.get(factory), event); }
        catch (Throwable error) { fault("trace", error); }
    }

    static synchronized void begin(Object owner, String event) {
        if (!debug) { TIMINGS.remove(owner); return; }
        if (nextTrace >= MAX_TRACES) { TIMINGS.remove(owner); return; }
        TIMINGS.put(owner, new Timing(++nextTrace, SystemClock.uptimeMillis()));
        trace(owner, event);
    }

    static synchronized void trace(Object owner, String event) {
        if (!debug) return;
        Timing timing = TIMINGS.get(owner);
        if (timing == null) return;
        String line = "gesture=" + timing.id + " elapsedMs="
                + (SystemClock.uptimeMillis() - timing.start) + " " + event;
        Log.i(TAG, line);
        RuntimeBridge.record(line);
    }

    private static final AtomicBoolean ERROR_LOGGED = new AtomicBoolean();
    static void fault(String stage, Throwable error) {
        if (ERROR_LOGGED.compareAndSet(false, true)) status("HOOK_ERROR " + stage + ": " + error);
    }

    static boolean debugEnabled() { return debug; }
    static synchronized void setDebug(boolean enabled, boolean reset) {
        if (debug != enabled || reset) {
            debug = enabled; nextTrace = 0; TIMINGS.clear();
            RuntimeBridge.record("DEBUG " + (enabled ? "ON" : "OFF") + (reset ? " capture cleared" : ""));
        }
    }

    private static void status(String message) {
        if (!debug && (message.startsWith("RESOLVED ") || message.startsWith("OBSERVER_SKIPPED "))) return;
        RuntimeBridge.status(message);
        XposedBridge.log(TAG + ": " + message);
        Log.i(TAG, message);
    }

    private static final class Timing {
        final int id;
        final long start;
        Timing(int id, long start) { this.id = id; this.start = start; }
    }
}
