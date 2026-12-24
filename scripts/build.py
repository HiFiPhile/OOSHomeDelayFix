#!/usr/bin/env python3
"""Build without Gradle using installed SDK tools, Java 17, and the real Xposed API.

The Xposed API is a compile-time dependency only, never packaged in the APK.
Supply an existing signing key and a private password file. Keys are never generated implicitly.
"""
import argparse
import os
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET
import zipfile

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--android-jar', required=True, type=Path)
parser.add_argument('--build-tools', required=True, type=Path)
parser.add_argument('--xposed-api', required=True, type=Path)
parser.add_argument('--keystore', required=True, type=Path)
parser.add_argument('--ks-pass-file', required=True, type=Path)
parser.add_argument('--ks-alias', default='ooshomedelayfix')
parser.add_argument('--output', required=True, type=Path)
args = parser.parse_args()
for name in ('android_jar', 'build_tools', 'xposed_api', 'keystore', 'ks_pass_file', 'output'):
    setattr(args, name, getattr(args, name).resolve())
if not args.keystore.is_file() or not args.ks_pass_file.is_file():
    parser.error('An existing keystore and private password file are required')
root = Path(__file__).resolve().parents[1]
build = root / 'build' / 'manual'
src = root / 'app' / 'src' / 'main'
classes = build / 'classes'
dex = build / 'dex'
classes.mkdir(parents=True, exist_ok=True)
dex.mkdir(parents=True, exist_ok=True)


def run(*argv):
    subprocess.run([str(x) for x in argv], check=True)


android = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('android', android)
manifest = ET.parse(src / 'AndroidManifest.xml')
node = manifest.getroot()
node.set('package', 'dev.hifiphile.ooshomedelayfix')
node.set('{' + android + '}versionCode', '21')
node.set('{' + android + '}versionName', '0.10.6-coloros17')
sdk = ET.Element('uses-sdk', {'{' + android + '}minSdkVersion': '35',
                             '{' + android + '}targetSdkVersion': '35'})
node.insert(0, sdk)
manifest.write(build / 'AndroidManifest.xml', encoding='utf-8', xml_declaration=True)

# Clear old class output so removed classes cannot survive a rebuild.
for old in classes.rglob('*.class'):
    old.unlink()
run('java', 'com.sun.tools.javac.Main', '-source', '8', '-target', '8',
    '-Xlint:all,-options', '-classpath',
    os.pathsep.join(map(str, [args.android_jar, args.xposed_api])),
    '-d', classes, *sorted((src / 'java').rglob('*.java')))
# Build Tools 35's D8 accepts API 34. Emit code compatible with 34+ while the
# manifest requires 35+: no API-35-specific bytecode feature is needed here.
run(args.build_tools / 'd8', '--min-api', '34', '--lib', args.android_jar,
    '--classpath', args.xposed_api, '--output', dex, *sorted(classes.rglob('*.class')))
unsigned = build / 'unsigned.apk'
run(args.build_tools / 'aapt', 'package', '-f', '-M', build / 'AndroidManifest.xml',
    '-S', src / 'res', '-A', src / 'assets', '-I', args.android_jar, '-F', unsigned)
with zipfile.ZipFile(unsigned, 'a', compression=zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(dex.glob('classes*.dex')):
        archive.write(path, path.name)
aligned = build / 'aligned.apk'
run(args.build_tools / 'zipalign', '-f', '4', unsigned, aligned)
args.output.parent.mkdir(parents=True, exist_ok=True)
run(args.build_tools / 'apksigner', 'sign', '--ks', args.keystore,
    '--ks-pass', 'file:' + str(args.ks_pass_file), '--ks-key-alias',
    args.ks_alias, '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'true',
    '--v3-signing-enabled', 'true', '--v4-signing-enabled', 'false',
    '--out', args.output, aligned)
run(args.build_tools / 'apksigner', 'verify', '--verbose', args.output)
print('Built:', args.output)
