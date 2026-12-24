#!/usr/bin/env python3
"""Offline reviewed ColorOS 17 target validation; needs androguard 4.1.4.
Usage: verify_cos1754.py launcher.apk module.apk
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
spec=json.loads((root/'tests/cos1754-members.json').read_text())
assert hashlib.file_digest(open(target,'rb'),'sha256').hexdigest()==spec['sha256']
apk=APK(target)
assert (apk.get_package(),apk.get_androidversion_name(),apk.get_androidversion_code(),apk.get_target_sdk_version())==('com.android.launcher','17.5.4','170050004','37')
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
base='Lcom/oplus/quickstep/gesture/c;'
edges(base,'C0',['Li3;->i0(Ljava/lang/Runnable;)V','Lf67;'])
edges('Li3;','i0',['Li3;->y()V'])
edges('Li3;','y',['Li3;->W Lh09;','Ljava/lang/Runnable;->run()V'])
edges('Lf67;','run',[base+'->D0(F F J Landroid/view/animation/Interpolator; Lcom/android/quickstep/GestureState$GestureEndTarget; Landroid/graphics/PointF; Z Z)V','Ln47;'])
edges('Ln47;','run',['Lu47;', 'Landroid/os/Handler;->post(Ljava/lang/Runnable;)Z'])
edges('Lu47;','run',[base+'->D0('])
edges(base,'D0',[base+'->Y1 Lcom/android/quickstep/GestureState$GestureEndTarget;','Landroid/app/PictureInPictureParams;->isAutoEnterEnabled()Z'])
edges('Lfo3;','x',['Lb39;->j1 [Lna9;','Lqz8;->g(Ljava/lang/Runnable; Z Z)V'])
edges('Lqz8;','g',['Lqz8;->h(Z Ljava/lang/Runnable; Z Lcom/android/quickstep/GestureState$GestureEndTarget; Z)V'])
edges('Lqz8;','h',['Lqz8;->i Z','Lvj9;->a(Ljava/lang/Runnable;)V','Llz8;'])
edges('Llz8;','run',['Lrz8;->b(Lz09;)V','Lqz8;->j Lvj9;','Lt46;->execute(Ljava/lang/Runnable;)V'])
# Native finish request precedes dispatch of callbacks; this is not a shell-frame guarantee.
runner=body('Llz8;','run')
assert runner.index('Lrz8;->b(Lz09;)V') < runner.index('Lqz8;->j Lvj9;')
edges('Lfo3;','L2',['Landroid/app/ActivityOptions;->makeCustomAnimation','Landroid/content/Context;->startActivity','Lcom/android/launcher3/Utilities;->createHomeIntent'])
edges('Li3;','l',['Li3;->c0 Z'])
# Parent reset was inlined into the concrete base handler in this R8 layout.
edges(base,'e0',['Li3;->c1 I','Lxo6;->i(I)V',base+'->q2(Z)V'])
edges('Lcom/android/quickstep/GestureState$GestureEndTarget;','<clinit>',['"HOME"','Lcom/android/quickstep/GestureState$GestureEndTarget;->c '])
print('PASS: reviewed 17.5.4 APK hash/metadata,',len(spec['fields']),'fields,',len(spec['methods']),'methods, hierarchy, HOME enum and native cleanup/finish/launch call edges',flush=True)
subprocess.run([sys.executable,str(root/'scripts/verify_module.py'),module],check=True)
