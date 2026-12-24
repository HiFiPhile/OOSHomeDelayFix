package dev.hifiphile.ooshomedelayfix;

import android.graphics.PointF;
import android.os.Looper;
import java.lang.ref.WeakReference;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicLong;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Tunes only the first initialization of a captured fallback HOME spring. */
final class SpringSpeed {
    private static final String SNAPSHOT = "dev.hifiphile.ooshomedelayfix.springSnapshot";
    private final Class<?> fallback, factory, custom;
    private final Method create, init, newGesture;
    private final AtomicLong generation = new AtomicLong();
    private final Field overHome, pip, canceled, split, selected, handles, state, target;
    private final Field controller, finishRequested, running, reverse, notifyOnly, animCanceled;
    private final Field flexible, pendingEnd, animType, delay;
    private final Field[] values = new Field[12];
    private final Map<Object, Binding> pending = new WeakHashMap<>();
    interface TunedListener { void onTuned(Object owner, Object animation, Object controller, long generation); }
    private TunedListener tunedListener;
    void setTunedListener(TunedListener listener) { tunedListener = listener; }
    long currentGeneration() { return generation.get(); }

    SpringSpeed(ClassLoader loader) throws Exception {
        fallback = loader.loadClass("com.android.quickstep.FallbackSwipeHandler");
        factory = loader.loadClass("com.android.quickstep.FallbackSwipeHandler$FallbackHomeAnimationFactory");
        custom = loader.loadClass("com.android.quickstep.util.animation.CustomRectFSpringAnim");
        Class<?> base = loader.loadClass("com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler");
        Class<?> abs = loader.loadClass("com.android.quickstep.AbsSwipeUpHandler");
        Class<?> logic = loader.loadClass("com.android.quickstep.SwipeUpAnimationLogic");
        Class<?> gs = loader.loadClass("com.android.quickstep.GestureState");
        Class<?> ctl = loader.loadClass("com.android.quickstep.RecentsAnimationController");
        Class<?> handle = loader.loadClass("com.android.quickstep.RemoteTargetGluer$RemoteTargetHandle");
        create = HookEntry.method(base, "createAppToHomeAnimation", custom, float.class, PointF.class,
                loader.loadClass("com.android.quickstep.SwipeUpAnimationLogic$HomeAnimationFactory"), boolean.class);
        init = HookEntry.method(custom, "initAllAnimations", void.class);
        newGesture = HookEntry.method(base, "onGestureStarted", void.class, boolean.class, boolean.class);
        overHome = HookEntry.field(fallback, "mRunningOverHome", boolean.class);
        pip = HookEntry.field(fallback, "mAppCanEnterPip", boolean.class);
        canceled = HookEntry.field(abs, "mCanceled", boolean.class);
        controller = HookEntry.field(abs, "mRecentsAnimationController", ctl);
        finishRequested = HookEntry.field(ctl, "mFinishRequested", boolean.class);
        split = HookEntry.field(logic, "mIsSwipeForStagedSplit", boolean.class);
        handles = HookEntry.field(logic, "mRemoteTargetHandles", Array.newInstance(handle, 0).getClass());
        selected = HookEntry.field(base, "selectedOptionsType", int.class);
        state = HookEntry.field(logic, "mGestureState", gs);
        target = HookEntry.field(gs, "mEndTarget", loader.loadClass("com.android.quickstep.GestureState$GestureEndTarget"));
        running = HookEntry.field(custom, "animRunning", boolean.class);
        reverse = HookEntry.field(custom, "mReverseToOpen", boolean.class);
        notifyOnly = HookEntry.field(custom, "mJustNotifyEndCallback", boolean.class);
        animCanceled = HookEntry.field(custom, "mCanceled", boolean.class);
        flexible = HookEntry.field(custom, "flexibleWindowAnimation", loader.loadClass("com.android.quickstep.util.animation.FlexibleWindowAnimatorSet"));
        pendingEnd = HookEntry.field(custom, "mPendingEnd", java.util.function.Consumer.class);
        animType = HookEntry.field(custom, "mAnimType", loader.loadClass("com.android.quickstep.util.animation.CustomRectFSpringAnim$AnimType"));
        delay = HookEntry.field(custom, "mAlphaStartDelay", long.class);
        String[] names = {"mCenterX", "mRectY", "mWidth", "mRectRadius", "mRadio", "mAlpha"};
        for (int i = 0; i < names.length; i++) {
            values[i * 2] = HookEntry.field(custom, names[i] + "Stiffness", float.class);
            values[i * 2 + 1] = HookEntry.field(custom, names[i] + "Velocity", float.class);
        }
    }

    void install(ArrayList<XC_MethodHook.Unhook> hooks) {
        hooks.add(XposedBridge.hookMethod(newGesture, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                generation.incrementAndGet();
                synchronized (pending) { pending.clear(); }
            }
        }));
        hooks.add(XposedBridge.hookMethod(create, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable() || !fallback.isInstance(p.thisObject)
                        || !factory.isInstance(p.args[2]) || !custom.isInstance(p.getResult())) return;
                try {
                    if (!plainHome(p.thisObject)) {
                        HookEntry.trace(p.thisObject, "SPRING_SKIPPED not_plain_home");
                        return;
                    }
                    Object ctl = controller.get(p.thisObject);
                    if (ctl == null || finishRequested.getBoolean(ctl)) return;
                    synchronized (pending) { pending.put(p.getResult(), new Binding(p.thisObject, ctl, generation.get())); }
                    HookEntry.trace(p.thisObject, "SPRING_BOUND speed=" + SpringParameters.SPEED);
                } catch (Throwable error) { HookEntry.fault("spring-bind", error); }
            }
        }));
        hooks.add(XposedBridge.hookMethod(init, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                Binding binding;
                synchronized (pending) { binding = pending.remove(p.thisObject); }
                if (binding == null) return; // Consume once; reversals/restarts retain original parameters.
                Object owner = binding.owner.get();
                try {
                    Object ctl = binding.controller.get();
                    Object a = p.thisObject;
                    if (owner == null || ctl == null || binding.generation != generation.get()
                            || Looper.myLooper() != Looper.getMainLooper()
                            || !plainHome(owner) || controller.get(owner) != ctl || finishRequested.getBoolean(ctl)
                            || running.getBoolean(a) || reverse.getBoolean(a) || notifyOnly.getBoolean(a)
                            || animCanceled.getBoolean(a) || flexible.get(a) != null || pendingEnd.get(a) != null
                            || !isNamed(animType.get(a), "SWIPE_TO_HOME")) {
                        if (owner != null) HookEntry.trace(owner, "SPRING_SKIPPED excluded_state type="
                                + animType.get(a) + " flexible=" + (flexible.get(a) != null)
                                + " pendingEnd=" + (pendingEnd.get(a) != null)
                                + " running=" + running.getBoolean(a) + " reverse=" + reverse.getBoolean(a));
                        return;
                    }
                    float[] original = new float[values.length];
                    for (int i = 0; i < values.length; i++) original[i] = values[i].getFloat(a);
                    float[] faster = SpringParameters.accelerated(original);
                    long originalDelay = delay.getLong(a);
                    if (originalDelay < 0) throw new IllegalArgumentException("Negative alpha delay");
                    Snapshot snapshot = new Snapshot(owner, original, originalDelay);
                    p.setObjectExtra(SNAPSHOT, snapshot);
                    try {
                        for (int i = 0; i < values.length; i++) values[i].setFloat(a, faster[i]);
                        delay.setLong(a, originalDelay / SpringParameters.SPEED);
                    } catch (Throwable error) {
                        restore(a, snapshot);
                        p.setObjectExtra(SNAPSHOT, null);
                        throw error;
                    }
                } catch (Throwable error) { HookEntry.fault("spring-prepare", error); }
            }
            @Override protected void afterHookedMethod(MethodHookParam p) {
                Snapshot snapshot = (Snapshot) p.getObjectExtra(SNAPSHOT);
                if (snapshot == null) return;
                try {
                    // The original initializer has copied these values into its forces/holders.
                    // Restore configuration fields immediately so reuse does not compound speed.
                    restore(p.thisObject, snapshot);
                    if (!p.hasThrowable()) HookEntry.trace(snapshot.owner, "SPRING_SPEED_APPLIED speed="
                            + SpringParameters.SPEED + " stiffnessMultiplier=" + (SpringParameters.SPEED * SpringParameters.SPEED) + " alphaDelayMs="
                            + snapshot.delay + "->" + snapshot.delay / SpringParameters.SPEED);
                    if (!p.hasThrowable() && tunedListener != null) {
                        tunedListener.onTuned(snapshot.owner, p.thisObject, controller.get(snapshot.owner), generation.get());
                    }
                } catch (Throwable error) { HookEntry.fault("spring-restore", error); }
            }
        }));
    }

    boolean plainHomeCandidate(Object owner) throws Exception {
        if (!fallback.isInstance(owner) || overHome.getBoolean(owner) || pip.getBoolean(owner)
                || canceled.getBoolean(owner) || split.getBoolean(owner) || selected.getInt(owner) != 0) return false;
        Object remoteHandles = handles.get(owner);
        return remoteHandles != null && Array.getLength(remoteHandles) == 1;
    }

    boolean plainHome(Object owner) throws Exception {
        if (!plainHomeCandidate(owner)) return false;
        Object gs = state.get(owner);
        return gs != null && isNamed(target.get(gs), "HOME");
    }

    boolean canHandoff(Object owner, Object animation, Object ctl, long epoch) throws Exception {
        return owner != null && animation != null && ctl != null && epoch == generation.get()
                && plainHome(owner) && controller.get(owner) == ctl && !finishRequested.getBoolean(ctl)
                && !running.getBoolean(animation) && !reverse.getBoolean(animation)
                && !notifyOnly.getBoolean(animation) && !animCanceled.getBoolean(animation)
                && flexible.get(animation) == null && pendingEnd.get(animation) == null
                && isNamed(animType.get(animation), "SWIPE_TO_HOME");
    }

    private static boolean isNamed(Object value, String name) {
        return value instanceof Enum && name.equals(((Enum<?>) value).name());
    }

    private void restore(Object animation, Snapshot snapshot) throws Exception {
        Exception first = null;
        for (int i = 0; i < values.length; i++) {
            try { values[i].setFloat(animation, snapshot.values[i]); }
            catch (Exception error) { if (first == null) first = error; }
        }
        try { delay.setLong(animation, snapshot.delay); }
        catch (Exception error) { if (first == null) first = error; }
        if (first != null) throw first;
    }

    private static final class Binding {
        final WeakReference<Object> owner, controller;
        final long generation;
        Binding(Object owner, Object controller, long generation) {
            this.owner = new WeakReference<>(owner);
            this.controller = new WeakReference<>(controller);
            this.generation = generation;
        }
    }
    private static final class Snapshot {
        final Object owner;
        final float[] values;
        final long delay;
        Snapshot(Object owner, float[] values, long delay) {
            this.owner = owner;
            this.values = values;
            this.delay = delay;
        }
    }
}
