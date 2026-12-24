#!/usr/bin/env python3
"""Run numerical tests against SpringForce decompiled from the supplied APK.
Usage: python scripts/test_spring_model.py /path/to/jadx/sources
Requires Java 17. Vendor source is only copied into a disposable test directory.
"""
import pathlib
import shutil
import subprocess
import sys
import tempfile

project = pathlib.Path(__file__).resolve().parents[1]
vendor = pathlib.Path(sys.argv[1]) / 'com/android/quickstep/util/animation'
with tempfile.TemporaryDirectory(prefix='oos-spring-test-') as directory:
    scratch = pathlib.Path(directory)
    for name in ['SpringForce.java', 'Force.java']:
        shutil.copyfile(vendor / name, scratch / name)
    # Only the solver's MassState data container is needed; no Android runtime mock.
    (scratch / 'DynamicAnimation.java').write_text('''package com.android.quickstep.util.animation;
public class DynamicAnimation {
    public static class MassState { float mValue; float mVelocity; }
}
''')
    subprocess.run(['java', 'com.sun.tools.javac.Main', '-d', str(scratch),
                    *map(str, scratch.glob('*.java')),
                    str(project / 'app/src/main/java/dev/hifiphile/ooshomedelayfix/SpringParameters.java'),
                    str(project / 'tests/SpringModelTest.java')], check=True)
    subprocess.run(['java', '-cp', str(scratch), 'dev.hifiphile.ooshomedelayfix.SpringModelTest'], check=True)
