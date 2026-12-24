package dev.hifiphile.ooshomedelayfix;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Observes existing state changes. Never sets state or invokes completion methods. */
final class LifecycleTrace {
    private final Class<?> fallback;
    private final Field gesture, gestureCallback, handlerCallback, stateValue;
    private final Method setState, clearState;
    private final Map<Method, String> stages = new LinkedHashMap<>();
    private final Map<Object, Binding> callbacks = new WeakHashMap<>();
    private final Map<Integer, String> gestureFlags, handlerFlags;

    LifecycleTrace(ClassLoader loader) throws Exception {
        fallback = loader.loadClass("com.android.quickstep.FallbackSwipeHandler");
        Class<?> base = loader.loadClass("com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler");
        Class<?> abs = loader.loadClass("com.android.quickstep.AbsSwipeUpHandler");
        Class<?> logic = loader.loadClass("com.android.quickstep.SwipeUpAnimationLogic");
        Class<?> gs = loader.loadClass("com.android.quickstep.GestureState");
        Class<?> multi = loader.loadClass("com.android.quickstep.MultiStateCallback");
        gesture = HookEntry.field(logic, "mGestureState", gs);
        gestureCallback = HookEntry.field(gs, "mStateCallback", multi);
        handlerCallback = HookEntry.field(abs, "mStateCallback", multi);
        stateValue = HookEntry.field(multi, "mState", int.class);
        setState = HookEntry.observer(multi, "setState", void.class, int.class);
        clearState = HookEntry.observer(multi, "clearState", void.class, int.class);
        gestureFlags = flags(gs, "STATE_END_TARGET_ANIMATION_FINISHED", "STATE_RECENTS_SCROLLING_FINISHED",
                "STATE_RECENTS_ANIMATION_CANCELED", "STATE_RECENTS_ANIMATION_ENDED");
        handlerFlags = flags(abs, "STATE_GESTURE_COMPLETED", "STATE_SCALED_CONTROLLER_HOME",
                "STATE_PARALLEL_ANIM_FINISHED", "STATE_CURRENT_TASK_FINISHED", "STATE_HANDLER_INVALIDATED");
        stages.put(HookEntry.observer(base, "onWindowAnimationStart", void.class), "WINDOW_ANIMATION_START");
        stages.put(HookEntry.observer(base, "onWindowAnimationEnd", void.class, int.class), "WINDOW_END_CALLBACK");
        stages.put(HookEntry.observer(base, "resetPageScrollState", void.class), "PAGE_SCROLL_RESET");
        stages.put(HookEntry.observer(abs, "onSettledOnEndTarget", void.class), "END_TARGET_SETTLED");
        stages.put(HookEntry.observer(abs, "finishCurrentTransitionToHome", void.class), "FINISH_TRANSITION_HOME");
    }

    void install(ArrayList<XC_MethodHook.Unhook> hooks) {
        for (Map.Entry<Method, String> stage : stages.entrySet()) {
            if (stage.getKey() == null) continue;
            final String name = stage.getValue();
            hooks.add(XposedBridge.hookMethod(stage.getKey(), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (fallback.isInstance(p.thisObject)) {
                        HookEntry.trace(p.thisObject, name + (p.args.length == 1 ? " id=" + p.args[0] : ""));
                    }
                }
            }));
        }
        XC_MethodHook change = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                observe(p.thisObject, p.method.getName() + "_ENTER", (Integer) p.args[0]);
            }
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (!p.hasThrowable()) observe(p.thisObject, p.method.getName() + "_EXIT", (Integer) p.args[0]);
            }
        };
        if (setState != null) hooks.add(XposedBridge.hookMethod(setState, change));
        if (clearState != null) hooks.add(XposedBridge.hookMethod(clearState, change));

    }

    synchronized void bind(Object owner) {
        if (!HookEntry.debugEnabled()) return;
        try {
            Object gs = gesture.get(owner);
            if (gs != null) bindCallback(gestureCallback.get(gs), owner, "gesture", gestureFlags);
            bindCallback(handlerCallback.get(owner), owner, "handler", handlerFlags);
        } catch (Throwable error) { HookEntry.fault("state-bind", error); }
    }

    private void bindCallback(Object callback, Object owner, String kind, Map<Integer, String> flags)
            throws Exception {
        if (callback == null) return;
        callbacks.put(callback, new Binding(owner, kind, flags));
        HookEntry.trace(owner, "STATE_INITIAL kind=" + kind + " present=" + names(flags, stateValue.getInt(callback)));
    }

    private synchronized void observe(Object callback, String event, int requested) {
        if (!HookEntry.debugEnabled()) return;
        Binding binding = callbacks.get(callback);
        if (binding == null) return;
        Object owner = binding.owner.get();
        if (owner == null) return;
        try {
            HookEntry.trace(owner, "STATE_" + event + " kind=" + binding.kind
                    + " requested=" + names(binding.flags, requested)
                    + " present=" + names(binding.flags, stateValue.getInt(callback)));
        } catch (Throwable error) { HookEntry.fault("state-observe", error); }
    }

    private static Map<Integer, String> flags(Class<?> type, String... names) throws Exception {
        Map<Integer, String> result = new LinkedHashMap<>();
        for (String name : names) result.put(HookEntry.field(type, name, int.class).getInt(null), name.substring(6));
        return result;
    }

    private static String names(Map<Integer, String> flags, int bits) {
        StringBuilder result = new StringBuilder("0x" + Integer.toHexString(bits));
        for (Map.Entry<Integer, String> entry : flags.entrySet()) {
            if ((bits & entry.getKey()) == entry.getKey()) result.append('|').append(entry.getValue());
        }
        return result.toString();
    }

    private static final class Binding {
        final WeakReference<Object> owner;
        final String kind;
        final Map<Integer, String> flags;
        Binding(Object owner, String kind, Map<Integer, String> flags) {
            this.owner = new WeakReference<>(owner);
            this.kind = kind;
            this.flags = flags;
        }
    }
}
