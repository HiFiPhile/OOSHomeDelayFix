#!/usr/bin/env python3
"""Exercise the actual ScrollHandoff class with JVM fixtures for Android/LSPosed.
This checks callback ordering and guard behavior, not device surface rendering.
The SpringSpeed eligibility provider is a fixture; APK checks cover its descriptors.
"""
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
sources = {
'android/os/Looper.java': '''package android.os; public class Looper {
private static final Looper MAIN=new Looper(); public static Looper getMainLooper(){return MAIN;}
public static Looper myLooper(){return MAIN;} }''',
'android/os/Handler.java': '''package android.os; import java.util.ArrayDeque; public class Handler {
public static final ArrayDeque<Runnable> queue=new ArrayDeque<>(); public Handler(Looper l){}
public Looper getLooper(){return Looper.getMainLooper();} public boolean post(Runnable r){queue.add(r);return true;}
public static void drain(){while(!queue.isEmpty())queue.remove().run();} }''',
'de/robv/android/xposed/XC_MethodHook.java': '''package de.robv.android.xposed; public class XC_MethodHook {
public static class Unhook{} public static class MethodHookParam { public Object thisObject; public Object[] args={-1}; public boolean hasThrowable(){return false;} }
protected void afterHookedMethod(MethodHookParam p){} }''',
'de/robv/android/xposed/XposedBridge.java': '''package de.robv.android.xposed; import java.lang.reflect.Method; public class XposedBridge {
public static XC_MethodHook hook; public static XC_MethodHook.Unhook hookMethod(Method m,XC_MethodHook h){hook=h;return new XC_MethodHook.Unhook();}
public static void end(Object owner){XC_MethodHook.MethodHookParam p=new XC_MethodHook.MethodHookParam();p.thisObject=owner;hook.afterHookedMethod(p);} }''',
'dev/hifiphile/ooshomedelayfix/HookEntry.java': '''package dev.hifiphile.ooshomedelayfix; import java.lang.reflect.*; public class HookEntry {
static Field field(Class<?> c,String n,Class<?> t)throws Exception{Field f=c.getDeclaredField(n);if(f.getType()!=t)throw new AssertionError(n);f.setAccessible(true);return f;}
static Method method(Class<?> c,String n,Class<?> t,Class<?>... a)throws Exception{Method m=c.getDeclaredMethod(n,a);if(m.getReturnType()!=t)throw new AssertionError(n);m.setAccessible(true);return m;}
static void trace(Object o,String s){} static void fault(String s,Throwable t){throw new AssertionError(s,t);} }''',
'dev/hifiphile/ooshomedelayfix/SpringSpeed.java': '''package dev.hifiphile.ooshomedelayfix; final class SpringSpeed {
interface TunedListener{void onTuned(Object o,Object a,Object c,long g);} long generation; boolean allowed=true;
long currentGeneration(){return generation;} boolean canHandoff(Object o,Object a,Object c,long g){return allowed&&o!=null&&a!=null&&c!=null&&g==generation;} }''',
'com/android/quickstep/MultiStateCallback.java': '''package com.android.quickstep; public class MultiStateCallback{public int mState;}''',
'com/android/quickstep/GestureState.java': '''package com.android.quickstep; public class GestureState {
public static int STATE_END_TARGET_ANIMATION_FINISHED=2,STATE_RECENTS_SCROLLING_FINISHED=128;
public MultiStateCallback mStateCallback=new MultiStateCallback();}''',
'com/android/quickstep/SwipeUpAnimationLogic.java': '''package com.android.quickstep; public class SwipeUpAnimationLogic{public GestureState mGestureState=new GestureState();}''',
'com/android/quickstep/AbsSwipeUpHandler.java': '''package com.android.quickstep; import com.android.quickstep.views.RecentsView; public class AbsSwipeUpHandler extends SwipeUpAnimationLogic{
public static int STATE_HANDLER_INVALIDATED=128; public RecentsView mRecentsView=new RecentsView(); public MultiStateCallback mStateCallback=new MultiStateCallback();}''',
'com/oplus/quickstep/gesture/OplusBaseSwipeUpHandler.java': '''package com.oplus.quickstep.gesture; public class OplusBaseSwipeUpHandler extends com.android.quickstep.AbsSwipeUpHandler{public void onWindowAnimationEnd(int i){}}''',
'com/android/launcher3/util/OverScroller.java': '''package com.android.launcher3.util; public class OverScroller{}''',
'com/oplus/quickstep/views/StackPagedViewEx.java': '''package com.oplus.quickstep.views; import com.android.launcher3.util.OverScroller; public class StackPagedViewEx {
public OverScroller mScroller=new OverScroller(); public Runnable mOnPageTransitionEndCallback; public boolean mIsBeingDragged,mIsPageInTransition=true;public int aborts;
public void abortScrollerAnimation(boolean reset){if(!reset)throw new AssertionError();aborts++;mIsPageInTransition=false;Runnable r=mOnPageTransitionEndCallback;if(r!=null)r.run();mOnPageTransitionEndCallback=null;} }''',
'com/android/quickstep/views/RecentsView.java': '''package com.android.quickstep.views; public class RecentsView extends com.oplus.quickstep.views.StackPagedViewEx{}''',
'com/android/quickstep/util/animation/CustomRectFSpringAnim.java': '''package com.android.quickstep.util.animation; import java.util.concurrent.atomic.AtomicBoolean; public class CustomRectFSpringAnim{public AtomicBoolean mAnimEnd=new AtomicBoolean();}''',
'dev/hifiphile/ooshomedelayfix/HandoffTest.java': '''package dev.hifiphile.ooshomedelayfix;
import android.os.Handler; import de.robv.android.xposed.XposedBridge; import java.util.ArrayList;
import com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler;
import com.android.quickstep.util.animation.CustomRectFSpringAnim;
public class HandoffTest {
static int tests; static class Fixture {
 final SpringSpeed speed=new SpringSpeed(); final OplusBaseSwipeUpHandler owner=new OplusBaseSwipeUpHandler();
 final CustomRectFSpringAnim anim=new CustomRectFSpringAnim(); final Object controller=new Object(); final ScrollHandoff handoff;
 Fixture()throws Exception{handoff=new ScrollHandoff(HandoffTest.class.getClassLoader(),speed);handoff.install(new ArrayList<>());
 owner.mRecentsView.mOnPageTransitionEndCallback=()->owner.mGestureState.mStateCallback.mState|=128;}
 void bind(){handoff.onTuned(owner,anim,controller,speed.generation);}
 void ready(){handoff.homeAppeared(owner);}
 void end(){anim.mAnimEnd.set(true);XposedBridge.end(owner);owner.mGestureState.mStateCallback.mState|=2;}
 void done(int expected){Handler.drain();if(owner.mRecentsView.aborts!=expected)throw new AssertionError("case "+tests+" aborts="+owner.mRecentsView.aborts);tests++;}
}
public static void main(String[] args)throws Exception{
 Fixture f=new Fixture();f.bind();f.ready();f.end();if(f.owner.mRecentsView.aborts!=0)throw new AssertionError("inline handoff");f.done(1);
 if((f.owner.mGestureState.mStateCallback.mState&128)==0)throw new AssertionError("original callback not run");
 f=new Fixture();f.bind();f.end();f.done(0);f.ready();f.done(1);
 f=new Fixture();f.ready();f.bind();f.end();f.done(1);
 f=new Fixture();f.bind();f.ready();f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.speed.generation++;f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.speed.allowed=false;f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.anim.mAnimEnd.set(false);f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.owner.mGestureState.mStateCallback.mState=0;f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.owner.mStateCallback.mState=128;f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.owner.mRecentsView.mIsBeingDragged=true;f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.owner.mRecentsView.mOnPageTransitionEndCallback=()->{};f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.owner.mRecentsView.mScroller=new com.android.launcher3.util.OverScroller();f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.owner.mRecentsView=new com.android.quickstep.views.RecentsView();f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.owner.mGestureState.mStateCallback.mState|=128;f.done(0);
 f=new Fixture();f.bind();f.ready();f.end();f.ready();XposedBridge.end(f.owner);f.done(1);
 f=new Fixture();f.ready();f.speed.generation++;f.bind();f.end();f.done(0);f.ready();f.done(1);
 System.out.println("PASS: "+tests+" handoff lifecycle checks (queued ordering, normal callback, readiness, stale gesture, identity replacement, duplicates)");
 System.out.println("NOT TESTED: actual Android scrolling, surface cleanup, SpringSpeed eligibility implementation or device behavior");
}}
'''
}
with tempfile.TemporaryDirectory(prefix='oos-handoff-test-') as tmp:
    tmp=Path(tmp)
    for name, content in sources.items():
        p=tmp/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(content)
    subprocess.run(['java','com.sun.tools.javac.Main','-d',str(tmp),*map(str,tmp.rglob('*.java')),
                    str(root/'app/src/main/java/dev/hifiphile/ooshomedelayfix/ScrollHandoff.java')],check=True)
    subprocess.run(['java','-cp',str(tmp),'dev.hifiphile.ooshomedelayfix.HandoffTest'],check=True)
