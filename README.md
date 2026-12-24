# OOS Home Delay Fix — 0.10.6-coloros17

LSPosed module for OxygenOS 16 / Android 16 and the reviewed ColorOS 17 / Android 17 launcher, scoped to System Launcher
(`com.android.launcher`), with a third-party default launcher such as Smart Launcher.

## Changes in 0.10.6

Adds fixed bindings for System Launcher **17.6.3 (170060003)** on Android 17, as a
third reviewed layout. The Direct Home sequence and existing layouts are unchanged.

17.6.3 can queue a controller-finish request until Recents has really started, and
may drop that queue during cleanup. On this version Direct Home therefore leaves the
gesture native while the start is pending (`DIRECT_HOME_SKIPPED recents_start_pending`)
and re-checks at the existing deferred retry. Desktop checks passed, and the
user reports that it works well so far on a phone with 17.6.3.

## Changes in 0.10.5

Adds fixed bindings for System Launcher **17.5.4 (170050004)** on Android 17.
This release has a separate reviewed layout for its renamed classes and members,
HOME enum field, inlined reset/cleanup, and reordered controller-finish arguments.
The Direct Home sequence, deferred retry and automatic-PiP guard are retained.
There is no runtime method discovery. Existing 17.3.12 and Android 16 support remain.
Desktop checks passed; the 17.5.4 update needs confirmation on a phone.

## Changes in 0.10.4

On ColorOS 17, PiP parameters alone no longer exclude an app from Direct Home.
The guard checks `isAutoEnterEnabled()`, as the reviewed launcher does for its
PiP animation decision. Automatic PiP entry, unknown task metadata when PiP is
allowed, and flexible windows still retain native handling. The debug reasons
are now `pip_auto_enter`, `pip_task_unknown` and `flexible_window`.

The submitted log showed three `pip_or_flexible` exclusions. It could not distinguish
which branch each gesture took. This fixes a verified overly broad PiP check;
a new device capture is needed to confirm the remaining cases. Android 16's
existing guard and the exact launcher/SDK gates are unchanged.

## Changes in 0.10.3

Removes the informational “Gesture settings / Direct Home” card from the app page.
Status, debug controls, logs and setup instructions remain. This is a UI-only change.

## Changes in 0.10.2

Removes the “test build” label from the app page. Gesture behavior is unchanged
from 0.10.1. The user reports that 0.10.1 works well so far.

## Changes in 0.10.1

Retries Direct Home at the native deferred animation entry when the initial HOME
check could not claim the gesture. This handles targets/controller readiness that
changes between the outer selection and internal animation stages. The retry is
restricted to an observed HOME request in the same gesture generation, with the
native selected target still HOME, and repeats every eligibility check. No polling,
forced completion or artificial timeout is added.

Debug logs now distinguish missing controller, missing targets, unfinished gesture,
PiP, split/floating selection, existing animation and other skip reasons. A first
skip followed by `DIRECT_HOME_RETRY` and `DIRECT_HOME_REQUESTED` is a recovered
case; `DIRECT_HOME_FALLBACK` at the internal stage means native animation remains.
This code path was found by static inspection; the user's intermittent case has
not yet been confirmed by a device log. The change does not promise zero delay in
all situations or bypass PiP/split-screen handling.

## ColorOS 17

Fixed layouts are provided for these exact `com.android.launcher` releases:

| Version | Version code | Required Android SDK |
| --- | --- | --- |
| 17.3.12 | 170030012 | 37 |
| 17.5.4 | 170050004 | 37 |
| 17.6.3 | 170060003 | 37 |

All use the shared Direct Home logic with version-specific class, field and method
bindings. The 17.5.4 and 17.6.3 APKs declare minimum SDK 36 and target SDK 37; this release keeps
the existing Android 17-only gate for 17.x because Android 16 behavior is unverified.
Other 17.x versions remain inactive until their APKs are reviewed. Version metadata
and member checks are not an APK hash check inside the module.

Eligible third-party-launcher HOME gestures use Direct Home: native animation
cancellation, native Recents finish callback, handler reset, then a plain Home
intent. PiP, split/floating selection, existing window animations and other
ineligible cases retain **unmodified native ColorOS 17 animation**. The OxygenOS 16
fallback spring/scroll tuning is not installed on ColorOS 17.

Desktop checks pass for the reviewed APK and adapter fixtures. Earlier builds have
user-reported success with some native fallbacks. The user reports that 17.6.3 works well so far. **The 17.5.4 layout and the retained PiP guard still need device confirmation.** The native finish callback is the launcher's
completion signal; it does not measure Home's first drawn frame or prove that a
shell transition has visibly finished.

## Launcher 16.6.x

The version gate accepts `com.android.launcher` on Android 16 (SDK 36) when
versionName is exactly `16.6.` followed by one or more ASCII digits, for example
16.6.5, 16.6.11, 16.6.17 or 16.6.20. The versionCode is shown in diagnostics but
is no longer an acceptance condition. Within the Android 16 policy, other series, beta suffixes and malformed
version names are rejected.

APK checks have covered 16.6.5 / 160060005, 16.6.11 / 160060011,
16.6.17 / 160060017 and 16.6.20 / 160060020. Other 16.6.x versions are allowed to
attempt loading; this does not establish behavioral compatibility for every patch.
The gate checks version metadata, not APK identity.

Method bindings remain fixed. Runtime DEX scanning, structural discovery and
fingerprint profiles remain removed. Methods use exact class names, method names
and signatures through `getDeclaredMethod`; constructors use exact parameter
types. Return types, instance/concrete modifiers, field types/staticness,
inheritance and state flags are checked before behavior-changing hooks are
installed. Missing mandatory members leave the module inactive. Optional
diagnostic hooks may be skipped. A change in method behavior can still require
a module update even when names and types match.

There is no method enumeration, fallback search, APK reading, downloaded profile
or third-party discovery library. Android 16 keeps its existing bindings and behavior;
Android 17 uses the separate exact-version adapter described above.

## Direct Home behavior

A committed, eligible swipe-up HOME gesture requests a plain Home launch. The
module cancels the handler's current animation, cleans up remote targets through
the native finish method, and waits for the native Recents finish callback. It
then posts a main-thread continuation, resets the old handler, and invokes
the fixed native Home-intent method with `(null, null)`. This requests the configured default Home app with
the launcher's zero-resource custom animation options and no gesture-contract
factory. It does not inject a literal Home key or execute a root shell command.

The callback is one-shot. A newer gesture invalidates the old Home request.
Direct Home requires a received/live controller, a completed HOME selection, one
closing standard app and remote handle, and no active home factory/window
animation, cancellation, split/floating selection or possible PiP entry. Dragging
before release, swipe-and-hold Recents and quick switching retain native handling.

On Android 16, excluded cases retain the previous fallback tuning: 6x nominal spring speed,
stiffness multiplied by 36, initial velocity multiplied by 6, a 120 ms eligible
fade cap, and guarded page-scroll handoff after natural window completion. There
is no forced window-end timer or synthetic completion-state flag.

If the native finish wrapper throws, the captured controller is tried directly.
If both fail, the module logs `DIRECT_HOME_RECOVERY finish_unconfirmed` and makes
a best-effort reset/Home request. This does not prove surface cleanup completed.
Direct Home can briefly reveal the app before Home appears. Its visual behavior
and timing still need device testing. The existing Direct Home sequence is shared by both adapters.

## Install and update

1. Install `OOSHomeDelayFix-0.10.6-coloros17.apk` over the existing hifiphile release.
2. Enable it in LSPosed, scoped only to System Launcher (`com.android.launcher`).
3. Keep your preferred third-party launcher as the default Home app and reboot.
4. Open the module to check its live status. A supported version logs
   `SERIES_VERSION_OK` (16.x) or `COS17_VERSION_OK` (17.3.12, 17.5.4 or 17.6.3); successful hook installation reports `ACTIVE` with
   `bindings=fixed`.

Keep only one Home Delay Fix module enabled. Disable the module and reboot to
undo its hooks. The package remains `dev.hifiphile.ooshomedelayfix` and the release
signing certificate is unchanged (`CN=hifiphile`). Earlier packages with a different
package identity are separate installations.

## Status and debug logging

The app shows the installed launcher version, live hook status, compatibility profile
and a Debug logging switch. Status refreshes on opening, on demand and every ten
seconds while the page is visible. Each request has a fresh ID; stale ACTIVE
reports cannot confirm a new request. No response after four seconds is shown as
disconnected. Unavailable status IPC is retried every five seconds, including
locked-user startup. Animation callbacks do not perform provider IPC.

Debug defaults to OFF and changes apply without reboot when the launcher is
connected. The saved setting and launcher acknowledgement are shown separately.
Captures cover up to 40 HOME gestures; Clear or toggling off/on starts another
capture. The in-memory buffer retains at most 400 lines / 56,000 UTF-16 characters.
Turning debug off stops new gesture timing events but retains existing logs and
essential errors. Copy/Share includes module events, status and versions; sharing
opens the Android chooser and does not send anything automatically.

For a Direct Home test, look for `DIRECT_HOME_REQUESTED`,
`DIRECT_HOME_FINISH_CALLBACK` and `DIRECT_HOME_LAUNCH_REQUESTED`. The last event
means the native launch method returned, not that the first Home frame appeared.
Ineligible cases log `DIRECT_HOME_SKIPPED` and `DIRECT_HOME_FALLBACK`.

The exported status provider checks Binder caller UID. Only the module UID can
change settings or read reports; only a UID containing `com.android.launcher` may
publish a report. The launcher may read controls. Shared UIDs are one trust
boundary. Generic query/insert/update/delete/file access is not implemented.
Controls use private preferences; reports are memory-only. The module requests
no permissions and needs no internet access, READ_LOGS or root shell.

## Build and signing

JDK 17 or newer, Android SDK 35 and Xposed API 82 (compile-only). The Gradle project uses
Gradle 8.9 and AGP 8.7.3. The delivered APK is built with:

```sh
python3 scripts/build.py \
  --android-jar "$ANDROID_SDK_ROOT/platforms/android-35/android.jar" \
  --build-tools "$ANDROID_SDK_ROOT/build-tools/35.0.0" \
  --xposed-api /path/to/api-82.jar \
  --keystore /private/path/hifiphile-release.p12 \
  --ks-pass-file /private/path/release-password.txt \
  --ks-alias ooshomedelayfix \
  --output /path/to/OOSHomeDelayFix-0.10.6-coloros17.apk
```

Keep the release keystore, alias and password privately for future updates. The
build script requires an existing keystore and does not generate a replacement.
The public source archive contains no signing key/password, vendor APK or vendor
source, uploaded screenshot or raw user log. Never publish the separate private
signing backup. Review any new debug reports before sharing them.

## Releases

Pushing a tag named `v` + the exact `versionName` (for example `v0.10.6-coloros17`)
makes CI test, build and sign the APK, then publish a GitHub Release with the APK,
`SHA256SUMS` and that version's "Changes in" section from this file. A tag that does
not match `versionName`, or a version without such a section, fails without publishing.

## Validation

- `scripts/test_cos17.py`, `scripts/test_cos1754.py` and `scripts/test_cos1763.py`: all production ColorOS 17 layouts, native argument order,
  duplicate/stale callbacks, eligibility guards and partial-install rollback.
- `scripts/verify_cos17.py launcher.apk module.apk`: reviewed 17.3.12 APK hash,
  exact fields/methods, native cleanup/finish/launch call edges and module packaging.
- `scripts/verify_cos1754.py launcher.apk module.apk`: reviewed 17.5.4 APK hash,
  exact fields/methods, deferred retry and native cleanup/finish/launch call edges.
- `scripts/verify_cos1763.py launcher.apk module.apk`: reviewed 17.6.3 APK hash,
  exact fields/methods, named state flags, queued-finish path and native
  cleanup/finish/launch call edges.
- `scripts/test_fixed_targets.py`: production 16.6.x and all exact 17.x gates and reflection;
  rejects other series/malformed versions, unsupported SDKs, renamed/missing methods,
  wrong types and static/native/abstract methods.
- `scripts/test_direct_home.py`: actual Direct Home adapter and sequencing with
  JVM fixtures, including eligibility, callback order, duplicate callbacks,
  stale generations and exception recovery.
- `scripts/test_status.py`: provider UID checks, fresh responses, live debug
  acknowledgement, capture resets, provider restart and bounded logs.
- `scripts/test_handoff.py`: handoff ordering, readiness, stale gestures,
  identity replacement and duplicate callbacks.
- `scripts/verify_target.py launcher.apk module.apk`: offline checks against each
  of the four reviewed APK hashes. Confirms all 29 fixed member descriptors,
  field layouts, inheritance and enums, module packaging, absence of discovery
  classes/APK scanning/method enumeration, and constrained mutations. This
  desktop verifier is not included in the installed APK.

`tests/fixed-members.json`, `tests/cos17-members.json`, `tests/cos1754-members.json` and `tests/cos1763-members.json` contain exact names/descriptors for offline validation,
not reference fingerprints or discovery rules. The older spring model test remains
available for maintainers with a local decompilation. See `docs/validation.txt`
for this release's results. There is no connected phone/emulator; static and JVM
checks do not establish LSPosed activation, surface cleanup or visual latency.
