package dev.hifiphile.ooshomedelayfix;

import android.os.Handler;
import android.os.Looper;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** Stops only the leftover Recents page scroll after a captured HOME window ends. */
final class ScrollHandoff implements SpringSpeed.TunedListener {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SpringSpeed speed;
    private final Map<Object, Binding> bindings = new WeakHashMap<>();
    private final Map<Object, Long> readyHomes = new WeakHashMap<>();
    private final Field recents, scroller, callback, dragging, transitioning, gesture;
    private final Field gestureCallback, handlerCallback, stateValue, animEnd;
    private final int endFlag, scrollFlag, invalidFlag;
    private final Method windowEnd, abortScroll;

    ScrollHandoff(ClassLoader loader, SpringSpeed speed) throws Exception {
        this.speed = speed;
        Class<?> abs = loader.loadClass("com.android.quickstep.AbsSwipeUpHandler");
        Class<?> base = loader.loadClass("com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler");
        Class<?> logic = loader.loadClass("com.android.quickstep.SwipeUpAnimationLogic");
        Class<?> view = loader.loadClass("com.android.quickstep.views.RecentsView");
        Class<?> stack = loader.loadClass("com.oplus.quickstep.views.StackPagedViewEx");
        Class<?> gs = loader.loadClass("com.android.quickstep.GestureState");
        Class<?> multi = loader.loadClass("com.android.quickstep.MultiStateCallback");
        Class<?> custom = loader.loadClass("com.android.quickstep.util.animation.CustomRectFSpringAnim");
        recents = HookEntry.field(abs, "mRecentsView", view);
        scroller = HookEntry.field(stack, "mScroller", loader.loadClass("com.android.launcher3.util.OverScroller"));
        callback = HookEntry.field(stack, "mOnPageTransitionEndCallback", Runnable.class);
        dragging = HookEntry.field(stack, "mIsBeingDragged", boolean.class);
        transitioning = HookEntry.field(stack, "mIsPageInTransition", boolean.class);
        gesture = HookEntry.field(logic, "mGestureState", gs);
        gestureCallback = HookEntry.field(gs, "mStateCallback", multi);
        handlerCallback = HookEntry.field(abs, "mStateCallback", multi);
        stateValue = HookEntry.field(multi, "mState", int.class);
        animEnd = HookEntry.field(custom, "mAnimEnd", AtomicBoolean.class);
        endFlag = HookEntry.field(gs, "STATE_END_TARGET_ANIMATION_FINISHED", int.class).getInt(null);
        scrollFlag = HookEntry.field(gs, "STATE_RECENTS_SCROLLING_FINISHED", int.class).getInt(null);
        invalidFlag = HookEntry.field(abs, "STATE_HANDLER_INVALIDATED", int.class).getInt(null);
        if (Integer.bitCount(endFlag) != 1 || Integer.bitCount(scrollFlag) != 1
                || Integer.bitCount(invalidFlag) != 1 || (endFlag & scrollFlag) != 0)
            throw new IllegalStateException("Incompatible gesture state flags");
        windowEnd = HookEntry.method(base, "onWindowAnimationEnd", void.class, int.class);
        abortScroll = HookEntry.method(stack, "abortScrollerAnimation", void.class, boolean.class);
    }

    void install(ArrayList<XC_MethodHook.Unhook> hooks) {
        hooks.add(XposedBridge.hookMethod(windowEnd, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable()) return;
                final Object owner = p.thisObject;
                onMain(() -> {
                    Binding b = bindings.get(owner);
                    if (b != null) { b.windowEnded = true; queueIfReady(b); }
                });
            }
        }));
    }

    @Override public void onTuned(Object owner, Object animation, Object controller, long generation) {
        onMain(() -> {
            try {
                Object view = recents.get(owner);
                if (view == null || controller == null) return;
                Object currentScroller = scroller.get(view), currentCallback = callback.get(view);
                if (currentScroller == null || currentCallback == null) {
                    HookEntry.trace(owner, "SCROLL_HANDOFF_NOT_BOUND no_pending_page_callback");
                    return;
                }
                Binding b = new Binding(owner, animation, controller, view, currentScroller, currentCallback, generation);
                b.homeReady = Long.valueOf(generation).equals(readyHomes.get(owner));
                bindings.put(owner, b);
                HookEntry.trace(owner, "SCROLL_HANDOFF_BOUND");
            } catch (Throwable error) { HookEntry.fault("handoff-bind", error); }
        });
    }

    void homeAppeared(Object owner) {
        onMain(() -> {
            long generation = speed.currentGeneration();
            readyHomes.put(owner, generation);
            Binding b = bindings.get(owner);
            if (b != null && b.generation == generation) { b.homeReady = true; queueIfReady(b); }
        });
    }

    private void queueIfReady(Binding b) {
        if (!b.homeReady || !b.windowEnded || b.queued) return;
        b.queued = true;
        // Run after the current window-end callback stack sets the original end-target state.
        // There is no elapsed-time deadline and no window-animation end/cancel call.
        main.post(() -> finishPageScroll(b));
    }

    private void finishPageScroll(Binding b) {
        Object owner = b.owner.get();
        try {
            Object animation = b.animation.get(), ctl = b.controller.get(), view = b.view.get();
            Object oldScroller = b.scroller.get(), oldCallback = b.callback.get();
            if (owner == null) return;
            if (bindings.get(owner) != b || !speed.canHandoff(owner, animation, ctl, b.generation)
                    || view == null || recents.get(owner) != view || oldScroller == null
                    || scroller.get(view) != oldScroller) {
                HookEntry.trace(owner, "SCROLL_HANDOFF_SKIPPED stale_or_excluded");
                return;
            }
            Object gs = gesture.get(owner), hc = handlerCallback.get(owner);
            int bits = stateValue.getInt(gestureCallback.get(gs));
            if ((bits & scrollFlag) != 0) {
                HookEntry.trace(owner, "SCROLL_HANDOFF_SKIPPED already_finished");
                return;
            }
            if ((bits & endFlag) == 0 || (stateValue.getInt(hc) & invalidFlag) != 0
                    || !((AtomicBoolean) animEnd.get(animation)).get()
                    || dragging.getBoolean(view) || !transitioning.getBoolean(view)
                    || oldCallback == null || callback.get(view) != oldCallback) {
                HookEntry.trace(owner, "SCROLL_HANDOFF_SKIPPED readiness_or_callback_changed");
                return;
            }
            HookEntry.trace(owner, "SCROLL_HANDOFF_REQUESTED windowEnded=true homeReady=true");
            abortScroll.invoke(view, true);
            // The original page-end callback performs state updates and Recents cleanup.
            int after = stateValue.getInt(gestureCallback.get(gs));
            HookEntry.trace(owner, "SCROLL_HANDOFF_RETURN scrollingFinished=" + ((after & scrollFlag) != 0));
        } catch (Throwable error) {
            HookEntry.fault("handoff-scroll", error);
        } finally {
            if (owner != null && bindings.get(owner) == b) bindings.remove(owner);
        }
    }

    private void onMain(Runnable work) {
        Runnable safe = () -> {
            try { work.run(); }
            catch (Throwable error) { HookEntry.fault("handoff-observe", error); }
        };
        if (Looper.myLooper() == main.getLooper()) safe.run(); else main.post(safe);
    }

    private static final class Binding {
        final WeakReference<Object> owner, animation, controller, view, scroller, callback;
        final long generation;
        boolean homeReady, windowEnded, queued;
        Binding(Object owner, Object animation, Object controller, Object view, Object scroller,
                Object callback, long generation) {
            this.owner = new WeakReference<>(owner);
            this.animation = new WeakReference<>(animation);
            this.controller = new WeakReference<>(controller);
            this.view = new WeakReference<>(view);
            this.scroller = new WeakReference<>(scroller);
            this.callback = new WeakReference<>(callback);
            this.generation = generation;
        }
    }
}
