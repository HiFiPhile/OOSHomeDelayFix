#!/usr/bin/env python3
"""Exercise the actual DirectHome adapter and sequence against JVM Android/vendor fixtures.
No SurfaceControl, Binder, or physical phone is simulated by these tests.
"""
from pathlib import Path
import subprocess,tempfile
root=Path(__file__).resolve().parents[1]
src=root/'app/src/main/java/dev/hifiphile/ooshomedelayfix'
files={
'android/os/Looper.java':'''package android.os; public class Looper {public static final Looper MAIN=new Looper(); public static Looper current=MAIN;public static Looper getMainLooper(){return MAIN;}public static Looper myLooper(){return current;}}''',
'android/os/Handler.java':'''package android.os; import java.util.*; public class Handler {public static final Queue<Runnable> q=new ArrayDeque<>();public Handler(Looper l){}public boolean post(Runnable r){q.add(r);return true;}public static void drain(){while(!q.isEmpty())q.remove().run();}}''',
'android/app/PictureInPictureParams.java':'''package android.app; public class PictureInPictureParams {}''',
'android/app/ActivityManager.java':'''package android.app; public class ActivityManager {public static class RunningTaskInfo {public PictureInPictureParams pictureInPictureParams;}}''',
'com/android/systemui/shared/system/RemoteAnimationTargetCompat.java':'''package com.android.systemui.shared.system;public class RemoteAnimationTargetCompat {public boolean allowEnterPip,isFlexibleWindow;public int mode=1,activityType=1;public android.app.ActivityManager.RunningTaskInfo taskInfo=new android.app.ActivityManager.RunningTaskInfo();}''',
'com/android/quickstep/RemoteAnimationTargets.java':'''package com.android.quickstep;import com.android.systemui.shared.system.RemoteAnimationTargetCompat;public class RemoteAnimationTargets {public RemoteAnimationTargetCompat[] unfilteredApps={new RemoteAnimationTargetCompat()};}''',
'com/android/quickstep/RecentsAnimationTargets.java':'''package com.android.quickstep;public class RecentsAnimationTargets extends RemoteAnimationTargets {}''',
'com/android/quickstep/MultiStateCallback.java':'''package com.android.quickstep;public class MultiStateCallback {public int mState=4|1024;}''',
'com/android/quickstep/SwipeUpAnimationLogic.java':'''package com.android.quickstep;public class SwipeUpAnimationLogic {public static class RunningWindowAnim {}}''',
'com/android/quickstep/RecentsAnimationController.java':'''package com.android.quickstep;public class RecentsAnimationController {public boolean mFinishRequested,sync,fail;public Runnable callback;public int requests; public void finish(boolean toRecents,Runnable r,boolean hint) {if(toRecents||!hint)throw new AssertionError();requests++;if(fail)throw new IllegalStateException("finish");mFinishRequested=true;callback=r;if(sync)r.run();} public void done(){callback.run();}}''',
'com/android/quickstep/AbsSwipeUpHandler.java':'''package com.android.quickstep;public class AbsSwipeUpHandler extends SwipeUpAnimationLogic {public static int STATE_HANDLER_INVALIDATED=128,STATE_APP_CONTROLLER_RECEIVED=4,STATE_GESTURE_COMPLETED=1024; public RecentsAnimationController mRecentsAnimationController=new RecentsAnimationController();public RecentsAnimationTargets mRecentsAnimationTargets=new RecentsAnimationTargets();public RunningWindowAnim[] mRunningWindowAnim;public MultiStateCallback mStateCallback=new MultiStateCallback();public int cancels,resets;public boolean failCancel,failReset;public void cancelCurrentAnimation(){cancels++;if(failCancel)throw new IllegalStateException("cancel");}public void reset(){resets++;if(failReset)throw new IllegalStateException("reset");}}''',
'com/oplus/quickstep/gesture/OplusBaseSwipeUpHandler.java':'''package com.oplus.quickstep.gesture;public class OplusBaseSwipeUpHandler extends com.android.quickstep.AbsSwipeUpHandler {@Override public void reset(){super.reset();}}''',
'com/android/quickstep/FallbackSwipeHandler.java':'''package com.android.quickstep;import com.android.systemui.shared.system.RemoteAnimationTargetCompat;public class FallbackSwipeHandler extends com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler {public static class FallbackHomeAnimationFactory {}public FallbackHomeAnimationFactory mActiveAnimationFactory;public int launches;public boolean failWrapper,failHome;public void finishRecentsControllerToHome(Runnable r){if(failWrapper)throw new IllegalStateException("wrapper");mRecentsAnimationController.finish(false,r,true);}private void startHomeIntent(FallbackHomeAnimationFactory f,RemoteAnimationTargetCompat t){if(f!=null||t!=null)throw new AssertionError("Gesture contract must be absent");if(failHome)throw new IllegalStateException("home");launches++;}}''',
'dev/hifiphile/ooshomedelayfix/SpringSpeed.java':'''package dev.hifiphile.ooshomedelayfix;final class SpringSpeed {boolean eligible=true;long epoch;boolean plainHomeCandidate(Object o){return eligible;}long currentGeneration(){return epoch;}}''',
'dev/hifiphile/ooshomedelayfix/HookEntry.java':'''package dev.hifiphile.ooshomedelayfix;import java.lang.reflect.*;import java.util.*;final class HookEntry {static final List<String> events=new ArrayList<>();static int faults;static Field field(Class<?> c,String n,Class<?> type)throws Exception {Field f=c.getDeclaredField(n);if(f.getType()!=type)throw new AssertionError(n);f.setAccessible(true);return f;}static Method method(Class<?> c,String n,Class<?> r,Class<?>... p)throws Exception {return FixedTargets.method(c,n,r,p);}static void trace(Object o,String event){events.add(event);}static void fault(String s,Throwable t){faults++;}}''',
'dev/hifiphile/ooshomedelayfix/DirectHomeTest.java':'''package dev.hifiphile.ooshomedelayfix;
import android.os.*;import com.android.quickstep.*;import com.android.systemui.shared.system.RemoteAnimationTargetCompat;
public class DirectHomeTest {
enum Target { HOME, RECENTS, NEW_TASK, LAST_TASK }
static int checks;
static void yes(boolean b,String reason){if(!b)throw new AssertionError(reason);checks++;}
static class Fixture {
 SpringSpeed speed=new SpringSpeed();FallbackSwipeHandler owner=new FallbackSwipeHandler();DirectHome home;
 Fixture()throws Exception {Handler.drain();Looper.current=Looper.MAIN;HookEntry.events.clear();HookEntry.faults=0;home=new DirectHome(DirectHomeTest.class.getClassLoader(),speed);}
 void reject(){yes(!home.tryHome(owner,Target.HOME),"ineligible");Handler.drain();yes(owner.cancels==0&&owner.resets==0&&owner.launches==0,"no changes on rejection");}
}
public static void main(String[] args)throws Exception {
 Fixture f=new Fixture();for(Object target:new Object[]{null,Target.RECENTS,Target.NEW_TASK,Target.LAST_TASK,"HOME"})yes(!f.home.tryHome(f.owner,target),"non-HOME unchanged");yes(f.home.tryHome(f.owner,Target.HOME),"claimed");yes(f.owner.cancels==1&&f.owner.launches==0,"cancel but no premature home");
 Handler.drain();yes(f.owner.launches==0,"no callback means no forced finish timer");
 f.owner.mRecentsAnimationController.done();yes(f.owner.launches==0,"callback posted, not inline");Handler.drain();yes(f.owner.resets==1&&f.owner.launches==1,"reset then home");
 f.owner.mRecentsAnimationController.done();Handler.drain();yes(f.owner.launches==1,"duplicate finish callback ignored");
 yes(f.home.tryHome(f.owner,Target.HOME)&&f.owner.cancels==1,"repeated entry consumed once");
 f.speed.epoch++;f.owner.mRecentsAnimationController=new RecentsAnimationController();yes(f.home.tryHome(f.owner,Target.HOME),"same handler can be claimed in new generation");f.owner.mRecentsAnimationController.done();Handler.drain();yes(f.owner.launches==2,"second generation completes");
 f=new Fixture();f.owner.mRecentsAnimationController.sync=true;yes(f.home.tryHome(f.owner,Target.HOME),"sync finish claimed");yes(f.owner.launches==0,"sync callback still deferred");Handler.drain();yes(f.owner.launches==1,"sync completion");
 f=new Fixture();f.home.tryHome(f.owner,Target.HOME);f.speed.epoch++;f.owner.mRecentsAnimationController.done();Handler.drain();yes(f.owner.launches==0&&f.owner.resets==0,"stale callback cannot disrupt next gesture");
 f=new Fixture();f.owner.failWrapper=true;f.home.tryHome(f.owner,Target.HOME);yes(f.owner.mRecentsAnimationController.requests==1,"native wrapper failure retries captured controller");f.owner.mRecentsAnimationController.done();Handler.drain();yes(f.owner.launches==1&&HookEntry.faults==1,"recovery after confirmed finish");
 f=new Fixture();f.owner.failWrapper=true;f.owner.mRecentsAnimationController.fail=true;f.home.tryHome(f.owner,Target.HOME);Handler.drain();yes(f.owner.launches==1&&HookEntry.events.contains("DIRECT_HOME_RECOVERY finish_unconfirmed"),"exception recovery is labeled unconfirmed");
 f=new Fixture();f.owner.failCancel=true;f.owner.failReset=true;f.home.tryHome(f.owner,Target.HOME);f.owner.mRecentsAnimationController.done();Handler.drain();yes(f.owner.launches==1&&HookEntry.faults==2,"cleanup errors do not prevent home attempt");
 f=new Fixture();f.owner.failHome=true;f.home.tryHome(f.owner,Target.HOME);f.owner.mRecentsAnimationController.done();Handler.drain();yes(f.owner.launches==0&&HookEntry.faults==1,"launch error reported");
 f=new Fixture();f.speed.eligible=false;f.reject();
 f=new Fixture();f.owner.mRecentsAnimationController=null;f.reject();
 f=new Fixture();f.owner.mRecentsAnimationController.mFinishRequested=true;f.reject();
 f=new Fixture();f.owner.mStateCallback.mState|=128;f.reject();
 f=new Fixture();f.owner.mStateCallback.mState&=~4;f.reject();
 f=new Fixture();f.owner.mStateCallback.mState&=~1024;f.reject();
 f=new Fixture();f.owner.mActiveAnimationFactory=new FallbackSwipeHandler.FallbackHomeAnimationFactory();f.reject();
 f=new Fixture();f.owner.mRunningWindowAnim=new SwipeUpAnimationLogic.RunningWindowAnim[]{new SwipeUpAnimationLogic.RunningWindowAnim()};f.reject();
 f=new Fixture();f.owner.mRecentsAnimationTargets=null;f.reject();
 f=new Fixture();f.owner.mRecentsAnimationTargets.unfilteredApps=null;f.reject();
 f=new Fixture();f.owner.mRecentsAnimationTargets.unfilteredApps=new RemoteAnimationTargetCompat[0];f.reject();
 f=new Fixture();f.owner.mRecentsAnimationTargets.unfilteredApps[0]=null;f.reject();
 f=new Fixture();f.owner.mRecentsAnimationTargets.unfilteredApps[0].isFlexibleWindow=true;f.reject();
 f=new Fixture();RemoteAnimationTargetCompat a=f.owner.mRecentsAnimationTargets.unfilteredApps[0];a.allowEnterPip=true;a.taskInfo.pictureInPictureParams=new android.app.PictureInPictureParams();f.reject();
 f=new Fixture();a=f.owner.mRecentsAnimationTargets.unfilteredApps[0];a.allowEnterPip=true;a.taskInfo=null;f.reject();
 f=new Fixture();a=f.owner.mRecentsAnimationTargets.unfilteredApps[0];a.allowEnterPip=true;yes(f.home.tryHome(f.owner,Target.HOME),"allowEnterPip alone does not exclude ordinary app");f.owner.mRecentsAnimationController.done();Handler.drain();
 f=new Fixture();f.owner.mRecentsAnimationTargets.unfilteredApps[0].mode=0;f.reject();
 f=new Fixture();f.owner.mRecentsAnimationTargets.unfilteredApps[0].activityType=2;f.reject();
 f=new Fixture();f.owner.mRecentsAnimationTargets.unfilteredApps=new RemoteAnimationTargetCompat[]{new RemoteAnimationTargetCompat(),new RemoteAnimationTargetCompat()};f.reject();
 f=new Fixture();Looper.current=new Looper();f.reject();Looper.current=Looper.MAIN;
 System.out.println("PASS: "+checks+" direct-home checks; adapter eligibility, native finish ordering, one-shot callbacks, stale generations and failure recovery");
}}
'''}
with tempfile.TemporaryDirectory(prefix='oos-direct-home-') as temp:
 t=Path(temp)
 for name,data in files.items():
  p=t/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(data)
 classes=t/'classes';classes.mkdir()
 subprocess.run(['java','com.sun.tools.javac.Main','-d',str(classes),*map(str,t.rglob('*.java')),str(src/'DirectHome.java'),str(src/'DirectHomeSequence.java'),str(src/'FixedTargets.java')],check=True)
 subprocess.run(['java','-cp',str(classes),'dev.hifiphile.ooshomedelayfix.DirectHomeTest'],check=True)
