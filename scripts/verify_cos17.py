#!/usr/bin/env python3
"""Offline reviewed ColorOS 17 target validation; needs androguard 4.1.4.
Usage: verify_cos17.py launcher.apk module.apk
Not packaged in the installed module. Not a device compatibility guarantee.
"""
import hashlib,json,subprocess,sys,zipfile
from pathlib import Path
from loguru import logger
logger.disable('androguard')
from androguard.core.apk import APK
from androguard.core.dex import DEX
root=Path(__file__).resolve().parents[1]
target,module=sys.argv[1:]
spec=json.loads((root/'tests/cos17-members.json').read_text())
assert hashlib.file_digest(open(target,'rb'),'sha256').hexdigest()==spec['sha256']
apk=APK(target)
assert (apk.get_package(),apk.get_androidversion_name(),apk.get_androidversion_code(),apk.get_target_sdk_version())==('com.android.launcher','17.3.12','170030012','37')
classes={}
with zipfile.ZipFile(target) as z:
 for name in z.namelist():
  if name.endswith('.dex'):
   dex=DEX(z.read(name));classes.update({c.get_name():c for c in dex.get_classes()})
for r in spec['fields']:
 values=[f for f in classes[r['owner']].get_fields() if f.get_name()==r['name']]
 assert len(values)==1 and values[0].get_descriptor()==r['type'] and bool(values[0].get_access_flags()&8)==r['static'],r
for r in spec['methods']:
 values=[m for m in classes[r['owner']].get_methods() if m.get_name()==r['name'] and m.get_descriptor().replace(' ','')==r['proto']]
 assert len(values)==1 and values[0].get_access_flags()&0x508==r['access']&0x508,r
for child,parent in spec['parents'].items():assert classes[child].get_superclassname()==parent

def body(owner,name):
 methods=[m for m in classes[owner].get_methods() if m.get_name()==name]
 assert len(methods)==1
 return '\n'.join(i.get_name()+' '+i.get_output() for i in methods[0].get_instructions())

def edges(owner,name,needles):
 text=body(owner,name)
 for needle in needles:assert needle in text,(owner,name,needle)
q='Lcom/android/quickstep/'
edges('Lcom/oplus/quickstep/gesture/a;','s',[q+'v0;->Y0(Ljava/lang/Runnable;)V','Lro/y;-><init>'])
edges(q+'v0;','Y0',[q+'v0;->J()V'])
edges(q+'v0;','J',[q+'v0;->Q Lgi/a;','Ljava/lang/Runnable;->run()V'])
edges('Lro/y;','run',['Lcom/oplus/quickstep/gesture/a;->t(F F J Landroid/view/animation/Interpolator; Lcom/android/quickstep/GestureState$GestureEndTarget; Landroid/graphics/PointF; Z Z)V'])
edges('Lcom/oplus/quickstep/gesture/a;','t',['Lcom/oplus/quickstep/gesture/a;->S1 Lcom/android/quickstep/GestureState$GestureEndTarget;', 'Landroid/app/PictureInPictureParams;->isAutoEnterEnabled()Z'])
edges(q+'k2;','I',['Lcom/android/quickstep/views/RecentsView;->cleanupRemoteTargets()V',q+'m9;->i(Z Z Ljava/lang/Runnable;)V'])
edges(q+'m9;','i',[q+'m9;->m(Z Ljava/lang/Runnable; Z Lcom/android/quickstep/GestureState$GestureEndTarget; Z)V'])
edges(q+'m9;','m',[q+'m9;->i Z','Lfj/r0;->a(Ljava/lang/Runnable;)V',q+'g9;-><init>'])
edges(q+'g9;','run',['Lcom/oplus/animation/core/recents/a;->b(',q+'m9;->j Lfj/r0;','Lej/b;->execute(Ljava/lang/Runnable;)V'])
edges(q+'k2;','e4',['Landroid/app/ActivityOptions;->makeCustomAnimation','Landroid/content/Context;->startActivity','Lcom/android/launcher3/Utilities;->createHomeIntent'])
edges(q+'v0;','y',[q+'v0;->W Z'])
edges('Lcom/oplus/quickstep/gesture/a;','S0',[q+'v0;->S0()V'])
edges(q+'v0;','S0',[q+'v0;->X0 I',q+'q4;->i(I)V',q+'v0;->T0()V'])
edges(q+'GestureState$GestureEndTarget;','<clinit>',['"HOME"',q+'GestureState$GestureEndTarget;->a '])
print('PASS: reviewed ColorOS 17 APK hash/metadata,',len(spec['fields']),'fields,',len(spec['methods']),'methods, hierarchy, HOME enum and native cleanup/finish/launch call edges',flush=True)
subprocess.run([sys.executable,str(root/'scripts/verify_module.py'),module],check=True)
