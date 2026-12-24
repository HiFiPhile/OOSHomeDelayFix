#!/usr/bin/env python3
"""Verify real target hook descriptors and module packaging; needs androguard 4.1.4.
Usage: python3 scripts/verify_target.py OplusLauncher.apk module.apk
This is a static compatibility check, not a substitute for an on-device test.
"""
import hashlib
import json
from pathlib import Path
import sys
import zipfile
from loguru import logger
logger.disable('androguard')
from androguard.core.apk import APK
from androguard.core.dex import DEX

target, module = sys.argv[1:]
target_hash = hashlib.file_digest(open(target, 'rb'), 'sha256').hexdigest()
assert target_hash in {'fbcbd137e1329b47f17d5d07c896d3da45b720ed3a0ce81af5b5ceeebc9916a0',
                       'ed45a09b1bc8829011b3f7a4e9ccf8b397de5077c1a2d1c2dd41715d9c32f516',
                       '11029377975ee42b92c78f35000550d5a279026720f44fe67cc2188d92f67581',
                       'c982a8e6c1fe9d1932d9564f2b606b1952b68ec8f8e8d179be2e8c86f03895f7'}
print('PASS: exact target APK SHA-256')
f = 'Lcom/android/quickstep/FallbackSwipeHandler;'
h = 'Lcom/android/quickstep/FallbackSwipeHandler$FallbackHomeAnimationFactory;'
a = 'Lcom/android/quickstep/AnimatedFloat;'
b = 'Lcom/oplus/quickstep/gesture/OplusBaseSwipeUpHandler;'
r = 'Lcom/android/systemui/shared/system/RemoteAnimationTargetCompat;'
custom = 'Lcom/android/quickstep/util/animation/CustomRectFSpringAnim;'
rect = 'Lcom/android/quickstep/util/RectFSpringAnim;'
oplus_rect = 'Lcom/android/quickstep/util/OplusRectFSpringAnim;'
gesture = 'Lcom/android/quickstep/GestureState;'
end_target = 'Lcom/android/quickstep/GestureState$GestureEndTarget;'
controller = 'Lcom/android/quickstep/RecentsAnimationController;'
home_factory = 'Lcom/android/quickstep/SwipeUpAnimationLogic$HomeAnimationFactory;'
multi = 'Lcom/android/quickstep/MultiStateCallback;'
abs_handler = 'Lcom/android/quickstep/AbsSwipeUpHandler;'
expected = {
    'classes2.dex': {
        a: ({'value': 'F'}, {}),
        gesture: ({'mStateCallback': multi, **{name: 'I' for name in [
            'STATE_END_TARGET_ANIMATION_FINISHED', 'STATE_RECENTS_SCROLLING_FINISHED',
            'STATE_RECENTS_ANIMATION_CANCELED', 'STATE_RECENTS_ANIMATION_ENDED']}}, {}),
        multi: ({'mState': 'I'}, {'setState': '(I)V', 'clearState': '(I)V'}),
        abs_handler: ({'mStateCallback': multi, **{name: 'I' for name in [
            'STATE_GESTURE_COMPLETED', 'STATE_SCALED_CONTROLLER_HOME', 'STATE_PARALLEL_ANIM_FINISHED',
            'STATE_CURRENT_TASK_FINISHED', 'STATE_HANDLER_INVALIDATED']}}, {
            'onSettledOnEndTarget': '()V', 'finishCurrentTransitionToHome': '()V'}),
        'Lcom/android/quickstep/SwipeUpAnimationLogic;': ({'mGestureState': gesture}, {})
    },
    'classes3.dex': {
        b: ({}, {
            'animateToProgress': '(FFJLandroid/view/animation/Interpolator;Lcom/android/quickstep/GestureState$GestureEndTarget;Landroid/graphics/PointF;ZZ)V',
            'onWindowAnimationStart': '()V', 'onWindowAnimationEnd': '(I)V', 'resetPageScrollState': '()V'})
    },
    'classes7.dex': {
        f: ({'mRunningOverHome': 'Z'}, {
            'startHomeIntent': '(' + h + r + ')V',
            'finishRecentsControllerToHome': '(Ljava/lang/Runnable;)V'}),
        h: ({'this$0': f, 'mHomeAlpha': a}, {
            '<init>': '(' + f + 'J)V', 'handleHomeTaskAppeared': '([' + r + ')Z',
            'playAtomicAnimation': '(F)V', 'onRectAnimationEnd': '()V'})
    }
}
# Additional v0.4 members: captured spring initialization and read-only eligibility checks.
expected['classes2.dex'][custom] = ({
    **{name: 'Z' for name in ['animRunning', 'mReverseToOpen', 'mJustNotifyEndCallback', 'mCanceled']},
    **{prefix + suffix: 'F' for prefix in ['mCenterX', 'mRectY', 'mWidth', 'mRectRadius', 'mRadio', 'mAlpha']
       for suffix in ['Stiffness', 'Velocity']},
    'mAlphaStartDelay': 'J', 'mPendingEnd': 'Ljava/util/function/Consumer;',
    'mAnimType': 'Lcom/android/quickstep/util/animation/CustomRectFSpringAnim$AnimType;',
    'flexibleWindowAnimation': 'Lcom/android/quickstep/util/animation/FlexibleWindowAnimatorSet;'
}, {'initAllAnimations': '()V'})
expected['classes2.dex'][gesture][0]['mEndTarget'] = end_target
expected['classes2.dex'][controller] = ({'mFinishRequested': 'Z'}, {})
expected['classes2.dex'][abs_handler][0].update({'mCanceled': 'Z', 'mRecentsAnimationController': controller})
expected['classes2.dex']['Lcom/android/quickstep/SwipeUpAnimationLogic;'][0].update({
    'mIsSwipeForStagedSplit': 'Z', 'mRemoteTargetHandles': '[Lcom/android/quickstep/RemoteTargetGluer$RemoteTargetHandle;'})
expected['classes3.dex'][b][0]['selectedOptionsType'] = 'I'
expected['classes3.dex'][b][1].update({
    'createAppToHomeAnimation': '(FLandroid/graphics/PointF;' + home_factory + 'Z)' + custom,
    'onGestureStarted': '(ZZ)V'})
expected['classes7.dex'][f][0]['mAppCanEnterPip'] = 'Z'
# v0.5 uses the existing page-scroll abort method after natural window completion.
stack = 'Lcom/oplus/quickstep/views/StackPagedViewEx;'
expected['classes3.dex'][stack] = ({
    'mScroller': 'Lcom/android/launcher3/util/OverScroller;',
    'mOnPageTransitionEndCallback': 'Ljava/lang/Runnable;',
    'mIsBeingDragged': 'Z', 'mIsPageInTransition': 'Z'
}, {'abortScrollerAnimation': '(Z)V'})
expected['classes2.dex'][abs_handler][0]['mRecentsView'] = 'Lcom/android/quickstep/views/RecentsView;'
expected['classes2.dex'][custom][0]['mAnimEnd'] = 'Ljava/util/concurrent/atomic/AtomicBoolean;'
expected['classes2.dex'][abs_handler][0].update({
    'mRecentsAnimationTargets': 'Lcom/android/quickstep/RecentsAnimationTargets;',
    'mRunningWindowAnim': '[Lcom/android/quickstep/SwipeUpAnimationLogic$RunningWindowAnim;',
    'STATE_APP_CONTROLLER_RECEIVED': 'I'})
expected['classes2.dex']['Lcom/android/quickstep/RemoteAnimationTargets;'] = ({'unfilteredApps': '[' + r}, {})
expected['classes2.dex'][r] = ({'allowEnterPip': 'Z', 'isFlexibleWindow': 'Z', 'mode': 'I', 'activityType': 'I', 'taskInfo': 'Landroid/app/ActivityManager$RunningTaskInfo;'}, {})
expected['classes7.dex'][f][0]['mActiveAnimationFactory'] = h
with zipfile.ZipFile(target) as archive:
    classes = {}
    for entry in archive.namelist():
        if entry.endswith('.dex'):
            dex = DEX(archive.read(entry))
            for cls in dex.get_classes():
                classes[cls.get_name()] = cls
    for expected_classes in expected.values():
        for name, (fields, methods) in expected_classes.items():
            cls = classes.get(name)
            assert cls is not None, name
            found_fields = {x.get_name(): x.get_descriptor() for x in cls.get_fields()}
            found_methods = {(x.get_name(), x.get_descriptor().replace(' ', ''))
                             for x in cls.get_methods()}
            for field, desc in fields.items():
                assert found_fields.get(field) == desc, (name, field)
            for method, desc in methods.items():
                assert (method, desc) in found_methods, (name, method)
            print('PASS: hook members', name)

# Offline validation of every fixed binding and native cleanup member.
for member in json.loads((Path(__file__).resolve().parents[1]/'tests/fixed-members.json').read_text()):
    cls = classes[member['owner']]
    matches = [m for m in cls.get_methods() if m.get_name() == member['name']
               and m.get_descriptor().replace(' ', '') == member['proto']]
    assert len(matches) == 1, member
    assert (matches[0].get_access_flags() & 0x508) == (member['access'] & 0x508), member
print('PASS: all 29 fixed method/constructor descriptors and modifiers')

# The hook installation also validates assignability, including intermediate bases.
def inherits(child, parent):
    seen = set()
    while child != parent:
        assert child not in seen and child in classes, (child, parent)
        seen.add(child)
        child = classes[child].get_superclassname()
    return True
view = 'Lcom/android/quickstep/views/RecentsView;'
impl = 'Lcom/android/quickstep/views/OplusRecentsViewImpl;'
logic = 'Lcom/android/quickstep/SwipeUpAnimationLogic;'
for child, parent in [(f,b),(b,abs_handler),(abs_handler,logic),(view,stack),(impl,view)]:
    assert inherits(child,parent)
for owner, member in [(end_target,'HOME'),(custom[:-1]+'$AnimType;','SWIPE_TO_HOME')]:
    assert member in {x.get_name() for x in classes[owner].get_fields()}
print('PASS: handler/view hierarchy and HOME/SWIPE_TO_HOME enum members')

import subprocess
subprocess.run([sys.executable,str(Path(__file__).with_name('verify_module.py')),module],check=True)
