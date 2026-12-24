#!/usr/bin/env python3
"""Check release APK packaging and constrained hook operations; needs androguard 4.1.4."""
import hashlib,sys,zipfile
from loguru import logger
logger.disable('androguard')
from androguard.core.apk import APK
from androguard.core.dex import DEX
module=sys.argv[1]
apk = APK(module)
assert apk.get_package() == 'dev.hifiphile.ooshomedelayfix'
assert apk.get_androidversion_code() == '20'
assert apk.get_androidversion_name() == '0.10.5-coloros17'
assert apk.get_target_sdk_version() == '35'
assert apk.get_min_sdk_version() == '35'
assert not apk.get_permissions(), apk.get_permissions()
manifest = apk.get_android_manifest_xml()
providers = manifest.findall('application/provider')
assert len(providers) == 1
ns = '{http://schemas.android.com/apk/res/android}'
assert providers[0].get(ns+'authorities') == 'dev.hifiphile.ooshomedelayfix.status'
assert providers[0].get(ns+'exported') == 'true'
assert providers[0].get(ns+'grantUriPermissions') == 'false'
with zipfile.ZipFile(module) as archive:
    assert archive.testzip() is None
    assert archive.read('assets/xposed_init').decode().strip() == 'dev.hifiphile.ooshomedelayfix.HookEntry'
    dex = DEX(archive.read('classes.dex'))
    names = {cls.get_name() for cls in dex.get_classes()}
    assert not any(name.startswith('Lde/robv/android/xposed/') for name in names)
    assert not any(name.startswith('Landroid/') for name in names)
    entry = dex.get_class('Ldev/hifiphile/ooshomedelayfix/HookEntry;')
    assert 'Lde/robv/android/xposed/IXposedHookLoadPackage;' in entry.get_interfaces()
    assert all(name.startswith('Ldev/hifiphile/ooshomedelayfix/') for name in names)
    assert not any(any(x in name for x in ['DexIndex', 'CompatibilityResolver', 'CompatibilityProfiles', 'DirectHomeResolver', 'DirectHomeProfiles']) for name in names)
    assert not any('WindowTailCap' in name or 'TailSession' in name for name in names)
    # Field writes are allowed only in SpringSpeed, and only through typed float/long setters.
    # DirectHome owns native finish/reset/home calls; only the committed HOME hook may suppress its original method.
    forbidden = ['->setThrowable(',
                 '->invokeOriginalMethod(', 'Landroid/os/Handler;->postAtTime',
                 '->skipToEnd(', '->requestEnd(', 'Ljava/util/zip/ZipFile;->', '->getDeclaredMethods(', '->getMethods(']
    for cls in dex.get_classes():
        for method in cls.get_methods():
            for instruction in method.get_instructions():
                # Check executable calls, including absence of APK scanning/method enumeration.
                if not instruction.get_name().startswith('invoke-'):
                    continue
                output = instruction.get_output()
                assert not any(item in output for item in forbidden), (method.get_name(), output)
                if '->setResult(' in output:
                    assert any(cls.get_name().startswith('Ldev/hifiphile/ooshomedelayfix/'+n) for n in ['HookEntry$', 'Cos17Home$']) and method.get_name() == 'beforeHookedMethod', (cls.get_name(), method.get_name())
                if 'Ljava/lang/reflect/Method;->invoke' in output:
                    assert (cls.get_name() == 'Ldev/hifiphile/ooshomedelayfix/ScrollHandoff;' and method.get_name() == 'finishPageScroll') or any(cls.get_name().startswith('Ldev/hifiphile/ooshomedelayfix/'+n) for n in ['DirectHome$', 'Cos17Home$']), (cls.get_name(), method.get_name())
                if 'Landroid/os/Handler;->postDelayed' in output:
                    assert any(cls.get_name().startswith('Ldev/hifiphile/ooshomedelayfix/' + n) for n in ['MainActivity','RuntimeBridge']), cls.get_name()
                if 'Landroid/os/Handler;->post(' in output:
                    assert any(cls.get_name().startswith('Ldev/hifiphile/ooshomedelayfix/' + n) for n in ['ScrollHandoff','MainActivity','RuntimeBridge','DirectHome$','Cos17Home$']), cls.get_name()
                if 'Ljava/lang/reflect/Field;->set' in output and '->setAccessible(' not in output:
                    assert cls.get_name().startswith('Ldev/hifiphile/ooshomedelayfix/SpringSpeed'), (cls.get_name(), output)
                    assert '->setFloat(' in output or '->setLong(' in output, output
print('PASS: discovery classes, APK scanning and method enumeration absent')
print('PASS: no old cap classes, gesture timers or window force-end calls; HOME hook replacement is explicitly scoped')
print('PASS: typed field mutations confined to SpringSpeed; reflective host invocation confined to ScrollHandoff and DirectHome adapters')
print('PASS: module manifest, no requested permissions, entrypoint, and compile-only APIs')
print('Module SHA-256:', hashlib.file_digest(open(module, 'rb'), 'sha256').hexdigest())
print('NOT TESTED: physical device, LSPosed activation, visual timing or gesture regressions')
