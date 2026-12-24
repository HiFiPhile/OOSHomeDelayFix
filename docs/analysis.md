# Historical implementation notes

These notes describe earlier releases. Version 0.9.2 removed the v0.7/v0.9 automatic discovery implementation.
Version 0.9.3 allows the 16.6.x series using the same fixed bindings. Version 0.10.0 adds a separate fixed adapter for ColorOS 17 launcher 17.3.12.
The current source contains no discovery engine.

# v0.6: faster spring motion and a matching fade cap

The next iteration targeted faster animation after successful v0.5 testing. The
v0.5 log has nine HOME attempts requesting Recents finish at 291–306 ms. The
remaining interval is primarily normal window animation, with handoff adding
only 1–3 ms in those records.

SPEED is now 6 instead of 3. The same analytical spring scaling uses stiffness
*36 and initial velocity *6. The source now derives the spring alpha delay and
its log from the speed constant, avoiding a stale hardcoded divisor.

The fallback factory's original duration was 250 ms. Its supplied DEX/source
uses mDuration for both playAtomicAnimation's Home-alpha ObjectAnimator and
createActivityAnimationToHome's PendingAnimation. The constructor duration is
now capped at 120 ms for eligible plain fallback HOME transitions. The alpha
value itself is unchanged; all original animator callbacks remain in place.
Zero/short durations are retained. This is an argument change at construction,
not reflection overwriting a final duration field or forcing a running end.

The v0.5 ScrollHandoff implementation is retained verbatim. No new completion
or state-setting logic is introduced. Expected timing of roughly 150–180 ms is
an estimate until a v0.6 device log confirms it.

The numerical checks are rerun at speed 6, including comparison with v0.5's
speed-3 solver behavior. Other release-history observations below apply to
their named versions, not automatically to this faster build.

---

# v0.5: release leftover Recents page scrolling after window completion

Latest v0.4 device log:

| Gesture | Window start ms | Window end ms | Scroll flag ms | Recents request ms |
|---|---:|---:|---:|---:|
| 18 | 14 | 302 | 501 | 501 |
| 19 | 12 | 303 | 511 | 511 |
| 20 | 11 | 297 | 512 | 513 |
| 21 | 13 | 302 | 509 | 510 |
| 22 | 13 | 304 | 620 | 620 |
| 23 | 13 | 288 | 645 | 646 |

The spring tuning works on this device. The remaining gate is scrolling, not
window completion. No PAGE_SCROLL_TIMEOUT_RUN is logged, so the approximately
500 ms common finish time is not proof of the previously found timeout firing.
The three-button Home observation independently points toward the gesture path;
no System UI APK was supplied, so its exact button implementation was not traced.

Relevant supplied vendor code:
- StackPagedViewEx.setOnPageTransitionEndCallback stores callbacks while a page
  transition is active; otherwise it invokes them immediately.
- StackPagedViewEx/OplusRecentsViewImpl.pageEndTransition require a transition,
  no active drag and a finished scroller, then invoke onPageEndTransition.
- StackPagedViewEx.onPageEndTransition invokes its original pending callback.
- abortScrollerAnimation(true) calls OverScroller.abortAnimation, resets the
  next-page index and calls the virtual pageEndTransition path.
- OverScroller.abortAnimation calls its SplineOverScroller.finish, which cancels
  an active page spring, updates its internal position to its final position,
  and marks that scroller finished. It does not finish the app window animator.

The new handoff is one queued main-thread action after window completion and
home acceptance, subject to the identity/readiness checks described in README.
It does not overwrite the pending callback, mutate gesture flags, or invoke
Recents controller finish. The existing native callback performs those steps.
The original page-scroll abort can change subsequent Recents list positioning;
include reopening Recents and quick switching in on-device checks.

JVM fixture tests exercise the actual ScrollHandoff class's ordering, identity
checks and original-callback dispatch. They do not prove device behavior or
substitute for testing the vendor scroll cleanup on the phone.

---

# v0.4: natural spring acceleration

The frozen transition disappeared in v0.3 testing. The resulting log is the
baseline for this change:

| Gesture | Home target ms | Window start ms | Window end ms | Recents request ms |
|---|---:|---:|---:|---:|
| 1 | 45 | 20 | 885 | 894 |
| 2 | 39 | 10 | 872 | 880 |
| 3 | 60 | 13 | 874 | 882 |
| 4 | 57 | 29 | 891 | 891 |
| 5 | 31 | 11 | 875 | 883 |
| 6 | 31 | 8 | 872 | 1305 |

Spring duration is 861–865 ms. In gesture 4 RECENTS_SCROLLING_FINISHED arrives
at 13 ms, yet finishing still waits until window end at 891 ms. This isolates
the window animation as a sufficient cause of the common delay. In gesture 6,
window end is 872 ms and the scrolling flag arrives at 1304 ms, adding 432 ms.
The timeout observer did not fire in this log. No claim is made that the vendor
500 ms timeout caused that particular late flag.

The change tunes six stiffness/initial-velocity pairs before the captured
CustomRectFSpringAnim.initAllAnimations. DEX inspection confirms this initializer
reads all six pairs, configures SpringForce and SpringHolder instances, and sets
animRunning true. The original start invokes this initializer before queueing
the animation loop. Original configuration fields are restored before the
initializer hook returns. There are no finish/cancel/state-setting calls.

With damping ratio fixed, stiffness *9 and initial velocity *3 gives x_fast(t)
= x_original(3t) for the analytical spring. Scaling the alpha spring delay keeps
its relative timing. Runtime equilibrium velocity thresholds remain unchanged,
so elapsed completion is not exactly one third. Tests use the actual decompiled
vendor solver: 1,188 trajectory comparisons and natural settling checks pass.
This does not establish on-device surface correctness; the next device log
must show SPRING_SPEED_APPLIED and earlier natural window completion.

Guards retain the exact launcher/SDK gate and exclude non-fallback factories,
PiP, staged split, multiple handles, selection modes, cancellation, controller
replacement/finish, running/reversed/notification-only/pending-end/flexible
animations, and captures invalidated by another gesture. Initializations must
be on the main thread. The capture is consumed once, including on a skip.

The occasional Recents scrolling delay is observed but not bypassed in v0.4.
This keeps the new experiment focused on the proven common window interval.

---

# v0.3 recovery correction

v0.2 is withdrawn following a user-observed stuck app transition. Its previous
claims about safe normal completion below are historical design assumptions,
not validated behavior. v0.3 removes all behavior-changing hooks, including the
v0.1 alpha and fade changes, and adds read-only state lifecycle observers.

Latest user log (gestures 19–23):

| Gesture | Home target ms | Window end ms | Recents request ms | Callback ms |
|---|---:|---:|---:|---:|
| 19 | 48 | 222 | 513 | 516 |
| 20 | 53 | 214 | 515 | 517 |
| 21 | 54 | 209 | 888 | 890 |
| 22 | 38 | 213 | 1024 | 1026 |
| 23 | 41 | 217 | 772 | 774 |

Window callbacks ran but did not finish the entire transition. The screenshot
shows a shrunken translucent app. The direct skipToEnd/maybeEnd/onUpdate control
flow explains how a timer-driven early wrapper completion can suppress the
final surface update. This is a code-supported mechanism, not a device trace
of surface transactions. v0.3 avoids that path entirely.

Additional code evidence: AbsSwipeUpHandler.initStateCallbacks waits for both
GestureState.STATE_END_TARGET_ANIMATION_FINISHED and
STATE_RECENTS_SCROLLING_FINISHED before onSettledOnEndTarget. The vendor
resetPageScrollState clears the scrolling state, installs the page transition
callback, and schedules rvPageScrollTimeOutRunnable after 500 ms. Timing of
those gates in the recorded failing transitions was not included in v0.2 logs.
The new observers inspect them without modifying states, callbacks, or delays.

DEX checked: MultiStateCallback.setState is the actual state-writing method;
lambda$setStateOnUiThread$0 delegates to it. Observers hook setState and
clearState, logging actual mState before/after, with mappings to only traced
fallback handlers. Timeout observer hooks the original runnable's run method.
All weak-key maps store only weak owner references to avoid retaining handlers.

---

# Historical analysis from v0.1 and v0.2

# Inspection record

Input: user-provided `OplusLauncher.apk`.

- Package: `com.android.launcher`.
- Version: `16.6.17`, code `160060017`.
- SHA-256: `fbcbd137e1329b47f17d5d07c896d3da45b720ed3a0ce81af5b5ceeebc9916a0`.
- Decompiled with JADX 1.5.2; key fallback instructions and descriptors were
  independently inspected with Androguard 4.1.4.
- JADX reported 17 decompilation errors across the full APK. Large Oplus gesture
  methods include decompilation warnings. Their reconstructed branch logic is
  not treated as trustworthy enough to replace those methods.

## v0.1 behavior-changing hook retained

DEX `classes7.dex`:

```text
com.android.quickstep.FallbackSwipeHandler$FallbackHomeAnimationFactory
  <init>(com.android.quickstep.FallbackSwipeHandler, long)
  this$0: com.android.quickstep.FallbackSwipeHandler
  mHomeAlpha: com.android.quickstep.AnimatedFloat

com.android.quickstep.FallbackSwipeHandler
  mRunningOverHome: boolean
```

DEX `classes2.dex`:

```text
com.android.quickstep.AnimatedFloat
  value: float
```

The constructor's app-originating branch explicitly writes zero to
`mHomeAlpha.value`. The callback accepted by `handleHomeTaskAppeared` creates a
home target set and calls `updateHomeAlpha()`, which builds/applies surface
parameters. `playAtomicAnimation(float)` reads the alpha, animates it to 1,
and uses `mDuration` with `Interpolators.ACCEL`.

`createHomeAnimationFactory(ArrayList,long,boolean,boolean,RemoteAnimationTargetCompat,int)`
sets `mAppCanEnterPip`. If PiP is allowed it returns
`FallbackPipToHomeAnimationFactory`; otherwise it constructs the hooked fallback
factory and calls the original `startHomeIntent`.

## Observation-only hooks

```text
classes3.dex:
com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler
  animateToProgress(float,float,long,android.view.animation.Interpolator,
    com.android.quickstep.GestureState$GestureEndTarget,
    android.graphics.PointF,boolean,boolean): void

classes7.dex:
com.android.quickstep.FallbackSwipeHandler
  startHomeIntent(FallbackHomeAnimationFactory,RemoteAnimationTargetCompat): void
  finishRecentsControllerToHome(java.lang.Runnable): void

com.android.quickstep.FallbackSwipeHandler$FallbackHomeAnimationFactory
  handleHomeTaskAppeared(RemoteAnimationTargetCompat[]): boolean
  playAtomicAnimation(float): void
  onRectAnimationEnd(): void
```

The parent `animateToProgress` observation is filtered to instances of
`FallbackSwipeHandler` and target enum `HOME`. It does not change any arguments.
Every mandatory member is resolved before hooks are installed. Installation
failure unhooks the hooks installed by that attempt.

## Validation boundary

The APK can be compiled, signed, and structurally checked without a device.
Hook descriptors can be checked against the supplied DEX. Neither check proves
the timing improvement, LSPosed activation on the target firmware variant, visual
correctness, input responsiveness, or absence of on-device regressions.
Those require device logs and comparison with the module disabled.


## v0.2: evidence from device logs

The supplied `home-delay.txt` shows that v0.1's factory/opacity hooks ran on every
recorded swipe. Factory entry occurs in 0–7 ms, the home target in 38–48 ms,
and the Recents finish request in 869–1319 ms. Thus the long measured interval
is after home-target arrival; the fade-only patch was insufficient. These logs
alone do not prove the spring is the sole source of the visual delay.

| Gesture | Home target (ms) | Finish requested (ms) | Gap (ms) |
|---|---:|---:|---:|
| 6 | 41 | 887 | 846 |
| 7 | 38 | 869 | 831 |
| 8 | 48 | 882 | 834 |
| 9 | 41 | 1281 | 1240 |
| 10 | 45 | 1319 | 1274 |

The base home factory has both `setAnimation(RectFSpringAnim)` and
`setAnimation(CustomRectFSpringAnim)`. The fallback factory overrides only the
first. This explains why a custom spring can run without the v0.1
`onRectAnimationEnd()` probe reporting its end; absence of that log is not proof
that the window animation never completed.

v0.2 captures the return value of the exact private method:

```text
com.oplus.quickstep.gesture.OplusBaseSwipeUpHandler
  createAppToHomeAnimation(float, PointF, HomeAnimationFactory, boolean)
    : com.android.quickstep.util.animation.CustomRectFSpringAnim
```

Only fallback handler + fallback factory + plain single-app HOME state qualifies.
The start hook is `CustomRectFSpringAnim.start(): void`. The controlled operation
is `CustomRectFSpringAnim.skipToEnd(): void`. Its DEX was inspected: it checks
`isRunning`, executes existing pending-end work, posts to its own animation
executor, ends any associated flexible-window animation, and calls `maybeEnd`.
The latter dispatches the existing animation-end/actual-end callbacks. The
module excludes reversed, cancelled and notification-only custom animations.

The DEX getter names are `isReverseToOpen()` and `isJustNotifyEndCallback()`.
JADX displays renamed `getM...` names; those are not used as hook descriptors.

A rectangle fallback branch is captured through its overridden
`setAnimation(RectFSpringAnim)` and observed through `RectFSpringAnim.start`
or `OplusRectFSpringAnim.start`; it uses normal virtual `end()` dispatch.

The full additional descriptor set is checked by `scripts/verify_target.py`.
The cap waits until max(window start + 200 ms, home arrival + 48 ms). It runs on
the main thread and rechecks ownership/state immediately before invoking the
captured animation. It does not call controller finish directly, change global
animation scaling, replace readiness gates, or force end-state bits.


## v0.7 adaptive discovery

Replaces the exact launcher version-code gate with 25 reviewed reference profiles,
of which 16 are required for behavior. Methods are resolved structurally, with
seven call-graph constraints and three virtual-override constraints for cleanup.
Class and field names remain required anchors; this is not arbitrary obfuscation
support. All required profiles and typed fields resolve before behavior hooks.
Optional diagnostics do not require the old numbered timeout Runnable.

A local prototype-plus-reference match confused OverScroller.abortAnimation with
flingSpring because the former's references were a subset of the latter's.
The resolved caller/cleanup graph disambiguates this without preferring a name.
MultiStateCallback.clearState remains ambiguous with setState, so only that
observer is omitted; no behavioral hook depends on it.

Runtime parsing scans installed APK/split DEX files once. Unsupported formats,
missing core anchors or non-unique matches fail closed. Fingerprints inspect
reference patterns, not complete behavioral equivalence. Vendor control-flow
changes could retain these references, so later firmware needs device testing.

Animation settings remain speed 6 and fade 120 ms from v0.6. Only v0.5 currently
has successful on-device timing data; v0.6/v0.7 timings remain unverified on-device.


## v0.8 status and controls

Adds a native status page, acknowledged debug toggle, bounded module log display,
copy/share/clear and UI-only refresh timers. Runtime handshake starts before
compatibility discovery so failure/inactive reasons can also be reported.
Debug defaults off; the trace budget resets when toggled or cleared. The UI uses
a new request ID per refresh and compares the loaded module version to its own.
It never infers hook activation from package installation or a cached report.

SpringSpeed, SpringParameters, ScrollHandoff and adaptive discovery are unchanged
from v0.7. Diagnostic callbacks skip work while debug is off. The exported provider
checks actual Binder UID for every custom call, and report payloads are bounded.
Provider/observer IPC occurs on workers, not in animation callbacks. The new delayed tasks handle app-page refresh, response timeout and retrying
unavailable status IPC, never gesture completion. Real Binder delivery and screen layout remain unverified on-device.
