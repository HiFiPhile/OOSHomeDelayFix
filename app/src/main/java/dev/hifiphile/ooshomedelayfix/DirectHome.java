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

/** Plain HOME after native recents release; no gesture-contract factory or window spring. */
final class DirectHome {
    private final SpringSpeed speed;
    private final Method cancel, reset, finish, controllerFinish, startHome;
    private final Field controller, finishRequested, targets, apps, allowPip, flexible, mode, activityType;
    private final Field runningWindows, activeFactory, handlerState, stateValue, taskInfo, pipParams;
    private final int invalidFlag, receivedFlag, completedFlag;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<Object, Long> claimed = new WeakHashMap<>();

    DirectHome(ClassLoader loader, SpringSpeed speed) throws Exception {
        this.speed = speed;
        Class<?> abs = loader.loadClass("com.android.quickstep.AbsSwipeUpHandler");
        Class<?> base = loader.loadClass("com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler");
        Class<?> fallback = loader.loadClass("com.android.quickstep.FallbackSwipeHandler");
        Class<?> factory = loader.loadClass("com.android.quickstep.FallbackSwipeHandler$FallbackHomeAnimationFactory");
        Class<?> ctl = loader.loadClass("com.android.quickstep.RecentsAnimationController");
        Class<?> rt = loader.loadClass("com.android.quickstep.RecentsAnimationTargets");
        Class<?> remote = loader.loadClass("com.android.systemui.shared.system.RemoteAnimationTargetCompat");
        Class<?> all = loader.loadClass("com.android.quickstep.RemoteAnimationTargets");
        Class<?> multi = loader.loadClass("com.android.quickstep.MultiStateCallback");
        cancel = HookEntry.method(abs, "cancelCurrentAnimation", void.class);
        reset = HookEntry.method(base, "reset", void.class);
        controllerFinish = HookEntry.method(ctl, "finish", void.class, boolean.class, Runnable.class, boolean.class);
        // Previously optional observations become mandatory for direct-home execution.
        finish = HookEntry.method(fallback, "finishRecentsControllerToHome", void.class, Runnable.class);
        startHome = HookEntry.method(fallback, "startHomeIntent", void.class, factory, remote);
        controller = HookEntry.field(abs, "mRecentsAnimationController", ctl);
        finishRequested = HookEntry.field(ctl, "mFinishRequested", boolean.class);
        targets = HookEntry.field(abs, "mRecentsAnimationTargets", rt);
        apps = HookEntry.field(all, "unfilteredApps", Array.newInstance(remote, 0).getClass());
        allowPip = HookEntry.field(remote, "allowEnterPip", boolean.class);
        flexible = HookEntry.field(remote, "isFlexibleWindow", boolean.class);
        taskInfo = HookEntry.field(remote, "taskInfo", ActivityManager.RunningTaskInfo.class);
        pipParams = ActivityManager.RunningTaskInfo.class.getField("pictureInPictureParams");
        if (pipParams.getType() != PictureInPictureParams.class || java.lang.reflect.Modifier.isStatic(pipParams.getModifiers()))
            throw new NoSuchFieldException("Unexpected PiP parameters layout");
        pipParams.setAccessible(true);
        mode = HookEntry.field(remote, "mode", int.class);
        activityType = HookEntry.field(remote, "activityType", int.class);
        runningWindows = HookEntry.field(abs, "mRunningWindowAnim", Array.newInstance(loader.loadClass("com.android.quickstep.SwipeUpAnimationLogic$RunningWindowAnim"), 0).getClass());
        activeFactory = HookEntry.field(fallback, "mActiveAnimationFactory", factory);
        handlerState = HookEntry.field(abs, "mStateCallback", multi);
        stateValue = HookEntry.field(multi, "mState", int.class);
        invalidFlag = HookEntry.field(abs, "STATE_HANDLER_INVALIDATED", int.class).getInt(null);
        receivedFlag = HookEntry.field(abs, "STATE_APP_CONTROLLER_RECEIVED", int.class).getInt(null);
        completedFlag = HookEntry.field(abs, "STATE_GESTURE_COMPLETED", int.class).getInt(null);
        if (Integer.bitCount(completedFlag) != 1 || completedFlag == invalidFlag || completedFlag == receivedFlag
                || Integer.bitCount(invalidFlag) != 1 || Integer.bitCount(receivedFlag) != 1 || invalidFlag == receivedFlag)
            throw new IllegalStateException("Invalid direct-home state flags");
    }

    private boolean skip(Object owner, String reason) {
        HookEntry.trace(owner, "DIRECT_HOME_SKIPPED " + reason); return false;
    }

    boolean tryHome(final Object owner, Object target) {
        if (!(target instanceof Enum) || !"HOME".equals(((Enum<?>) target).name())) return false;
        if (Looper.myLooper() != Looper.getMainLooper()) return false;
        if (Long.valueOf(speed.currentGeneration()).equals(claimed.get(owner))) return true; // Never start a second animation on this handler.
        final Object ctl;
        try {
            if (!speed.plainHomeCandidate(owner)) return skip(owner, "not_plain_home");
            ctl = controller.get(owner);
            int flags = stateValue.getInt(handlerState.get(owner));
            if (ctl == null || finishRequested.getBoolean(ctl) || (flags & invalidFlag) != 0
                    || (flags & receivedFlag) == 0 || (flags & completedFlag) == 0 || activeFactory.get(owner) != null) return skip(owner, "controller_or_handler_not_ready");
            Object windows = runningWindows.get(owner);
            if (windows != null && Array.getLength(windows) != 0) return skip(owner, "window_already_started");
            Object targetSet = targets.get(owner);
            if (targetSet == null) return skip(owner, "no_targets");
            Object array = apps.get(targetSet);
            if (array == null || Array.getLength(array) == 0) return skip(owner, "no_app_targets");
            int closingApps = 0;
            for (int i = 0; i < Array.getLength(array); i++) {
                Object a = Array.get(array, i);
                if (a == null) return false;
                Object info = taskInfo.get(a);
                boolean possiblePip = allowPip.getBoolean(a) && (info == null || pipParams.get(info) != null);
                if (flexible.getBoolean(a) || possiblePip) {
                    HookEntry.trace(owner, "DIRECT_HOME_SKIPPED pip_or_flexible"); return false;
                }
                if (mode.getInt(a) == 1 && activityType.getInt(a) == 1) closingApps++;
            }
            if (closingApps != 1) return skip(owner, "closing_apps=" + closingApps);
        } catch (Exception error) { HookEntry.fault("direct-eligibility", error); return false; }
        final long generation = speed.currentGeneration();
        claimed.put(owner, generation);
        new DirectHomeSequence(new DirectHomeSequence.Host() {
            public void cancel() throws Exception { cancel.invoke(owner); }
            public void finish(Runnable done) throws Exception { finish.invoke(owner, done); }
            public void finishController(Runnable done) throws Exception { controllerFinish.invoke(ctl, false, done, true); }
            public void post(Runnable action) {
                if (!main.post(action)) HookEntry.fault("direct-post", new IllegalStateException("Main looper stopped"));
            }
            public boolean current() { return generation == speed.currentGeneration(); }
            public void reset() throws Exception { reset.invoke(owner); }
            public void home() throws Exception { startHome.invoke(owner, new Object[]{null, null}); }
            public void event(String message) { HookEntry.trace(owner, message); }
            public void fault(String stage, Throwable error) { HookEntry.fault(stage, error); }
        }).start();
        return true;
    }
}
