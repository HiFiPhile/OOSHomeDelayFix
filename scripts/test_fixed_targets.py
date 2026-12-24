#!/usr/bin/env python3
"""Exercise production fixed-version gating and exact named reflection on a JVM."""
from pathlib import Path
import subprocess
import tempfile
root = Path(__file__).resolve().parents[1]
with tempfile.TemporaryDirectory(prefix='oos-fixed-') as temp:
    subprocess.run(['java','com.sun.tools.javac.Main','-d',temp,
        str(root/'app/src/main/java/dev/hifiphile/ooshomedelayfix/FixedTargets.java'),
        str(root/'tests/FixedTargetsTest.java')],check=True)
    subprocess.run(['java','-cp',temp,'dev.hifiphile.ooshomedelayfix.FixedTargetsTest'],check=True)
