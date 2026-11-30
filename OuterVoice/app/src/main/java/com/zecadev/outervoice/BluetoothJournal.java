package com.zecadev.outervoice;

import android.content.Context;
import android.os.*;
import org.json.JSONObject;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.regex.*;

/** Local-only persistent BLE journal. No audio, location, bonded-phone list or identifiers are collected. */
final class BluetoothJournal {
    private static DiagnosticRingStore store;private static Context app;
    private static final AtomicLong sequence=new AtomicLong(),dropped=new AtomicLong();
    private static final Pattern MAC=Pattern.compile("(?i)(?:[0-9a-f]{2}:){5}[0-9a-f]{2}");
    private static final ThreadPoolExecutor io=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(256),r->{Thread t=new Thread(r,"bluetooth-journal");t.setDaemon(true);return t;},(r,e)->dropped.incrementAndGet());
    static synchronized void install(Context context){
        if(store!=null)return;app=context.getApplicationContext();
        try{store=new DiagnosticRingStore(new File(app.getFilesDir(),"bluetooth-diagnostics"),256*1024);}catch(IOException e){android.util.Log.w("OuterVoice","BLE journal unavailable: "+e);return;}
        String version="?";try{version=app.getPackageManager().getPackageInfo(app.getPackageName(),0).versionName;}catch(Exception ignored){}
        event("process_start","version="+version+" method="+PairingMethod.get(app)+" sdk="+Build.VERSION.SDK_INT+" target="+app.getApplicationInfo().targetSdkVersion);
    }
    static String redact(String text){
        if(text==null)return "";Matcher matcher=MAC.matcher(text);StringBuffer out=new StringBuffer();
        while(matcher.find()){String value=matcher.group();matcher.appendReplacement(out,Matcher.quoteReplacement("**:**:**:**:"+value.substring(12)));}matcher.appendTail(out);return out.toString();
    }
    static void event(String kind,String message){
        if(store==null)return;final long wall=System.currentTimeMillis(),elapsed=SystemClock.elapsedRealtime(),uptime=SystemClock.uptimeMillis(),seq=sequence.incrementAndGet();
        final String value=redact(message==null?"":message.length()>2200?message.substring(0,2200):message);
        io.execute(()->{try{
            JSONObject entry=new JSONObject();entry.put("time",new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX",Locale.US).format(new Date(wall)));
            entry.put("elapsed_ms",elapsed);entry.put("uptime_ms",uptime);entry.put("pid",android.os.Process.myPid());entry.put("seq",seq);entry.put("event",kind);entry.put("detail",value);store.append(entry.toString());
        }catch(Exception e){dropped.incrementAndGet();android.util.Log.w("OuterVoice","BLE journal write: "+e.getClass().getSimpleName());}});
    }
    static String history(){
        if(store==null)return "診斷記錄未能開啟";
        try{io.submit(()->{}).get(1200,TimeUnit.MILLISECONDS);}catch(Exception ignored){}
        try{return "Dropped diagnostic entries: "+dropped.get()+"\n"+store.read();}catch(IOException e){return "診斷記錄讀取失敗："+e;}
    }
    static File markedFile(){return new File(new File(app.getFilesDir(),"bluetooth-diagnostics"),"last-problem.txt");}
}
