#!/usr/bin/env python3
"""Offline reviewed ColorOS 17 target validation; needs androguard 4.1.4.
Usage: verify_cos1763.py launcher.apk module.apk
Not packaged in the installed module. Not a device compatibility guarantee.
"""
import hashlib,json,re,subprocess,sys,zipfile
from pathlib import Path
from loguru import logger
logger.disable('androguard')
from androguard.core.apk import APK
from androguard.core.dex import DEX
root=Path(__file__).resolve().parents[1]
target,module=sys.argv[1:]
spec=json.loads((root/'tests/cos1763-members.json').read_text())
assert hashlib.file_digest(open(target,'rb'),'sha256').hexdigest()==spec['sha256']
apk=APK(target)
assert (apk.get_package(),apk.get_androidversion_name(),apk.get_androidversion_code(),apk.get_target_sdk_version())==('com.android.launcher','17.6.3','170060003','37')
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
edges(base,'C0',['Li3;->i0(Ljava/lang/Runnable;)V','Lo77;','Li2;'])
edges('Li3;','i0',['Li3;->y()V'])
edges('Li3;','y',['Li3;->W Ld19;','Ljava/lang/Runnable;->run()V'])
d0=base+'->D0(F F J Landroid/view/animation/Interpolator; Lcom/android/quickstep/GestureState$GestureEndTarget; Landroid/graphics/PointF; Z Z)V'
edges('Li2;','run',[d0])
edges('Lo77;','run',[d0,'Ls57;'])
edges(base,'D0',[base+'->c2 Lcom/android/quickstep/GestureState$GestureEndTarget;','Landroid/app/PictureInPictureParams;->isAutoEnterEnabled()Z'])
edges('Lmp3;','x',['Lb49;->j1 [Ltb9;','Lmp3;->V3 Z','Lk09;->g(Ljava/lang/Runnable; Z Z)V'])
edges('Lmp3;','q',['Lmp3;->V3 Z','Lmp3;->R3 Ljp3;'])
edges('Lk09;','g',['Lk09;->h(Z Ljava/lang/Runnable; Z Lcom/android/quickstep/GestureState$GestureEndTarget; Z)V'])
# A finish requested before Recents really starts is queued and may be dropped; the module
# requires the started flag, which makes h take the immediate path below.
edges('Lk09;','h',['Lwa7;->y Z','Lwa7;->i(Ljava/lang/Runnable; Ljava/lang/String;)V','Lk09;->i Z','Lol9;->a(Ljava/lang/Runnable;)V','Le09;'])
edges('Lsra;','a',['Lwa7;->y Z','Ljava/lang/Runnable;->run()V'])
edges('Lxsa;','m',['Lwa7;->y Z','Ljava/util/ArrayList;->clear()V'])
edges('Le09;','run',['Ll09;->b(Ly19;)V','Lk09;->j Lol9;','Lki0;'])
edges('Lki0;','run',['Lol9;->b()V'])
# Native finish request precedes dispatch of callbacks; this is not a shell-frame guarantee.
runner=body('Le09;','run')
assert runner.index('Ll09;->b(Ly19;)V') < runner.index('Lk09;->j Lol9;')
edges('Lmp3;','M2',['Landroid/app/ActivityOptions;->makeCustomAnimation','Landroid/content/Context;->startActivity','Lcom/android/launcher3/Utilities;->createHomeIntent'])
edges('Li3;','l',['Li3;->c0 Z'])
edges(base,'e0',['Li3;->e1 I','Lmq6;->i(I)V',base+'->q2(Z)V'])
edges('Lcom/android/quickstep/GestureState$GestureEndTarget;','<clinit>',['"HOME"','Lcom/android/quickstep/GestureState$GestureEndTarget;->c '])
# State flags are named by the launcher itself: check each name is assigned to the bound field.
flags=body('Li3;','<clinit>')
for name,member in (('STATE_APP_CONTROLLER_RECEIVED','b1'),('STATE_HANDLER_INVALIDATED','e1'),('STATE_GESTURE_COMPLETED','h1')):
 tail=flags[flags.index('"'+name+'"'):]
 assert re.search(r'sput \S+ (\S+)',tail)[1]=='Li3;->'+member,(name,member)
print('PASS: reviewed 17.6.3 APK hash/metadata,',len(spec['fields']),'fields,',len(spec['methods']),'methods, hierarchy, HOME enum and native cleanup/finish/launch call edges',flush=True)
subprocess.run([sys.executable,str(root/'scripts/verify_module.py'),module],check=True)
