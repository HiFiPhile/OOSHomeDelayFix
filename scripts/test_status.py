#!/usr/bin/env python3
"""Exercise actual status provider, launcher bridge and buffer with JVM Android fixtures.
Tests IPC protocol/authorization, not Android Binder/ContentService or screen rendering.
"""
from pathlib import Path
import tempfile, subprocess
root=Path(__file__).resolve().parents[1]
fixtures={
'android/os/Bundle.java': '''package android.os; import java.util.*; public class Bundle {
private final Map<String,Object> m=new HashMap<>(); public static final Bundle EMPTY=new Bundle();
public Bundle(){} public Bundle(Bundle b){m.putAll(b.m);} public void putString(String k,String v){m.put(k,v);}
public String getString(String k,String d){Object v=m.get(k);return v instanceof String?(String)v:d;}
public void putBoolean(String k,boolean v){m.put(k,v);} public boolean getBoolean(String k){return Boolean.TRUE.equals(m.get(k));}
public boolean getBoolean(String k,boolean d){return m.containsKey(k)?getBoolean(k):d;} public void putInt(String k,int v){m.put(k,v);} public int getInt(String k){return (Integer)m.getOrDefault(k,0);}
public void putLong(String k,long v){m.put(k,v);} public boolean containsKey(String k){return m.containsKey(k);} }''',
'android/os/Binder.java': '''package android.os; public class Binder {public static int uid=1000; public static int getCallingUid(){return uid;} public static int getCallingPid(){return uid+10;} }''',
'android/os/Process.java': '''package android.os; public class Process {public static int myUid(){return 1000;} }''',
'android/os/SystemClock.java': '''package android.os; public class SystemClock {public static long elapsedRealtime(){return 123456L;} }''',
'android/os/Handler.java': '''package android.os; import java.util.*; public class Handler {
public static final ArrayDeque<Runnable> q=new ArrayDeque<>(); public Handler(Object looper){}
public boolean post(Runnable r){q.add(r);return true;} public boolean postDelayed(Runnable r,long d){q.add(r);return true;} public static void drain(){int n=0;while(!q.isEmpty()){if(++n>100)throw new AssertionError("feedback loop");q.remove().run();}} }''',
'android/os/HandlerThread.java': '''package android.os; public class HandlerThread {public HandlerThread(String n){} public void start(){} public Object getLooper(){return this;} }''',
'android/util/Log.java': '''package android.util; public class Log {public static int w(String t,String m){return 0;} }''',
'android/net/Uri.java': '''package android.net; public class Uri {private String s; private Uri(String s){this.s=s;} public static Uri parse(String s){return new Uri(s);} public static Uri withAppendedPath(Uri u,String p){return new Uri(u.s+"/"+p);} @Override public String toString(){return s;} }''',
'android/database/Cursor.java': '''package android.database; public interface Cursor {}''',
'android/database/ContentObserver.java': '''package android.database; import android.os.Handler; public class ContentObserver {public final Handler h; public ContentObserver(Handler h){this.h=h;} public void onChange(boolean self){} }''',
'android/content/ContentValues.java': '''package android.content; public class ContentValues {}''',
'android/content/SharedPreferences.java': '''package android.content; import java.util.*; public class SharedPreferences {
private Map<String,Object> data=new HashMap<>(); public boolean getBoolean(String k,boolean d){return (Boolean)data.getOrDefault(k,d);} public String getString(String k,String d){return (String)data.getOrDefault(k,d);} public Editor edit(){return new Editor();}
public class Editor {Map<String,Object> changes=new HashMap<>(); public Editor putBoolean(String k,boolean v){changes.put(k,v);return this;} public Editor putString(String k,String v){changes.put(k,v);return this;} public boolean commit(){data.putAll(changes);return true;} } }''',
'android/content/pm/PackageManager.java': '''package android.content.pm; public class PackageManager {public String[] getPackagesForUid(int u){if(u==2000)return new String[]{"com.android.launcher"};if(u==1000)return new String[]{"dev.hifiphile.ooshomedelayfix"};return new String[]{"unrelated.app"};} }''',
'android/content/Context.java': '''package android.content; import android.content.pm.PackageManager; public class Context {
public static final SharedPreferences prefs=new SharedPreferences(); final int uid; public Context(int uid){this.uid=uid;}
public SharedPreferences getSharedPreferences(String n,int m){return prefs;} public PackageManager getPackageManager(){return new PackageManager();} public ContentResolver getContentResolver(){return new ContentResolver(uid);} }''',
'android/content/ContentProvider.java': '''package android.content; import android.database.Cursor; import android.net.Uri; import android.os.Bundle; public abstract class ContentProvider {
public Context getContext(){return new Context(1000);} public abstract boolean onCreate(); public abstract Bundle call(String m,String a,Bundle e);
public abstract Cursor query(Uri u,String[] p,String s,String[] a,String o); public abstract String getType(Uri u);public abstract Uri insert(Uri u,ContentValues v);public abstract int delete(Uri u,String s,String[] a);public abstract int update(Uri u,ContentValues v,String s,String[] a); }''',
'android/content/ContentResolver.java': '''package android.content; import android.os.*;import android.net.Uri;import android.database.ContentObserver;import java.util.*; public class ContentResolver {
public static ContentProvider provider; public static int registrationFailures; public static final Map<String,List<ContentObserver>> obs=new HashMap<>(); private int uid;public ContentResolver(int uid){this.uid=uid;}
public Bundle call(Uri u,String m,String a,Bundle b){int old=Binder.uid;Binder.uid=uid;try{return provider.call(m,a,b);}finally{Binder.uid=old;}}
public void registerContentObserver(Uri u,boolean d,ContentObserver o){if(registrationFailures-->0)throw new IllegalStateException("temporarily unavailable");obs.computeIfAbsent(u.toString(),k->new ArrayList<>()).add(o);}
public void notifyChange(Uri u,ContentObserver o){for(ContentObserver c:obs.getOrDefault(u.toString(),Collections.emptyList()))c.h.post(()->c.onChange(false));} }''',
'dev/hifiphile/ooshomedelayfix/HookEntry.java': '''package dev.hifiphile.ooshomedelayfix; final class HookEntry {static boolean debug;static int resets;static boolean debugEnabled(){return debug;}static void setDebug(boolean d,boolean reset){if(debug!=d||reset)resets++;debug=d;} }''',
'dev/hifiphile/ooshomedelayfix/StatusTest.java': '''package dev.hifiphile.ooshomedelayfix;
import android.content.*;import android.os.*;
public class StatusTest {
static int checks;static void ok(boolean b,String m){if(!b)throw new AssertionError(m);checks++;}
static void denied(Runnable r){try{r.run();}catch(SecurityException good){checks++;return;}throw new AssertionError("unauthorized call allowed");}
static Bundle request(String id, Boolean debug, String clear){Bundle b=new Bundle();b.putString("request",id);if(debug!=null)b.putBoolean("debug",debug);if(clear!=null)b.putString("clear",clear);return new Context(1000).getContentResolver().call(StatusProvider.URI,"control",null,b);}
static Bundle snapshot(){return new Context(1000).getContentResolver().call(StatusProvider.URI,"snapshot",null,null);}
public static void main(String[] a){
StatusProvider p=new StatusProvider();p.onCreate();ContentResolver.provider=p;
ContentResolver outsider=new Context(3000).getContentResolver(), target=new Context(2000).getContentResolver(), ui=new Context(1000).getContentResolver();
for(String m:new String[]{"control","controls","report","snapshot"})denied(()->outsider.call(StatusProvider.URI,m,null,new Bundle()));
denied(()->target.call(StatusProvider.URI,"control",null,new Bundle()));
denied(()->target.call(StatusProvider.URI,"snapshot",null,null));
denied(()->ui.call(StatusProvider.URI,"report",null,new Bundle()));
ok(!snapshot().getBoolean("desiredDebug"),"debug defaults off");
ContentResolver.registrationFailures=1;RuntimeBridge.start(new Context(2000));RuntimeBridge.launcher("16.6.17");RuntimeBridge.status("ACTIVE: test");Handler.drain();
ok(!snapshot().getString("state","").isEmpty(),"transient bridge startup failure retries successfully");
request("one",true,null);Handler.drain();Bundle s=snapshot();
ok(s.getString("request","").equals("one"),"fresh request echoed");
ok(s.getBoolean("appliedDebug")&&HookEntry.debugEnabled(),"debug enabled without launcher restart");
ok("Active".equals(StatusState.title("one",s.getString("request",""),s.getString("version",""),s.getString("state",""),false)),"fresh active response");
ok("Launcher not connected".equals(StatusState.title("two","one",RuntimeBridge.VERSION,"ACTIVE",false)),"stale active rejected");
ok("Checking connection…".equals(StatusState.title("two","one",RuntimeBridge.VERSION,"ACTIVE",true)),"waiting doesn't show stale active");
ok("Restart required".equals(StatusState.title("one","one","older-build","ACTIVE",false)),"old loaded module rejected");
RuntimeBridge.record("test gesture");request("two",null,null);Handler.drain();ok(snapshot().getString("logs","").contains("test gesture"),"module log transferred");
request("three",false,null);Handler.drain();ok(!snapshot().getBoolean("appliedDebug")&&!HookEntry.debugEnabled(),"debug disabled and acknowledged");
int resets=HookEntry.resets;request("four",null,"clear1");Handler.drain();ok(!snapshot().getString("logs","").contains("test gesture")&&HookEntry.resets==resets+1,"clear resets buffer/capture");
request("five",null,null);Handler.drain();ok(HookEntry.resets==resets+1,"refresh doesn't reset capture");
request("six",true,null);Handler.drain();StatusProvider next=new StatusProvider();next.onCreate();ContentResolver.provider=next;
ok(snapshot().getBoolean("desiredDebug"),"setting survives provider recreation");
ok(snapshot().getString("state","").isEmpty(),"old report not restored as current");
request("seven",null,null);Handler.drain();ok(snapshot().getString("request","").equals("seven"),"observer reconnect after provider recreation");
RuntimeBridge.status("COS17_VERSION_OK launcher=17.3.12 (170030012)");Handler.drain();ok(snapshot().getString("message", "").contains("ColorOS 17: exact supported version"),"ColorOS 17 profile transferred");
RuntimeBridge.status("SERIES_VERSION_OK launcher=16.6.20");Handler.drain();ok(snapshot().getString("message", "").contains("16.6.x version match"),"Android 16 profile retained");
RuntimeBridge.status("INACTIVE: incompatible methods");Handler.drain();ok("INACTIVE".equals(snapshot().getString("state","")),"inactive reason transferred");
RuntimeBridge.status("HOOK_ERROR spring: failure");Handler.drain();ok("WARNING".equals(snapshot().getString("state","")),"hook warning transferred");
LogBuffer log=new LogBuffer();for(int i=0;i<1000;i++)log.add("line"+i);ok(!log.text().contains("line0\\n")&&log.text().contains("line999"),"line bound keeps newest");
String huge=new String(new char[100000]).replace('\\0','x');for(int i=0;i<100;i++)log.add(huge);ok(log.text().length()<=56000,"byte transfer size bounded");log.clear();ok(log.text().isEmpty(),"clear buffer");
System.out.println("PASS: "+checks+" status/bridge checks (UID authorization, stale responses, live debug acknowledgement, capture reset, provider restart, warnings, bounded logs)");
System.out.println("NOT TESTED: real Android Binder/ContentService delivery, LSPosed injection, phone UI rendering");
} }'''
}
with tempfile.TemporaryDirectory(prefix='oos-status-') as temp:
 t=Path(temp)
 for name,body in fixtures.items():
  f=t/name;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(body)
 src=root/'app/src/main/java/dev/hifiphile/ooshomedelayfix'
 files=[src/(n+'.java') for n in ['StatusProvider','RuntimeBridge','LogBuffer','StatusState']]
 subprocess.run(['java','com.sun.tools.javac.Main','-d',str(t/'classes'),*map(str,t.rglob('*.java')),*map(str,files)],check=True)
 subprocess.run(['java','-cp',str(t/'classes'),'dev.hifiphile.ooshomedelayfix.StatusTest'],check=True)
