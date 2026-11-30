package com.zecadev.outervoice;

import android.bluetooth.*;
import android.content.*;
import android.location.LocationManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

/** Read-only snapshots plus explicit user-requested local export. No system Bluetooth toggle. */
final class BluetoothDiagnostics {
    private static final ThreadPoolExecutor system=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(1),r->{Thread t=new Thread(r,"bluetooth-health");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
    static String build(Context c){return build(c,true,190000);}
    private static String build(Context c,boolean includeMark,int historyLimit){
        Context app=c.getApplicationContext();StringBuilder out=new StringBuilder("Outer Voice 靈動貼／藍牙診斷\n");
        try{android.content.pm.PackageInfo p=app.getPackageManager().getPackageInfo(app.getPackageName(),0);out.append("App: ").append(p.versionName).append(" (").append(p.getLongVersionCode()).append(")\n");}catch(Exception ignored){}
        out.append("Time: ").append(new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX",Locale.US).format(new Date())).append("\n")
            .append("elapsed_ms=").append(SystemClock.elapsedRealtime()).append(" uptime_ms=").append(SystemClock.uptimeMillis()).append(" pid=").append(android.os.Process.myPid()).append(" uid=").append(android.os.Process.myUid()).append('\n')
            .append("Android: ").append(Build.VERSION.RELEASE).append(" SDK ").append(Build.VERSION.SDK_INT).append(" target ").append(app.getApplicationInfo().targetSdkVersion).append('\n')
            .append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" / ").append(Build.DEVICE).append('\n')
            .append("Firmware: ").append(Build.DISPLAY).append(" securityPatch=").append(Build.VERSION.SECURITY_PATCH).append('\n')
            .append("Context: ").append(app.getClass().getName()).append(" package=").append(app.getPackageName()).append('\n')
            .append("Method: ").append(PairingMethod.get(app)).append(" enabled=").append(SmartButtonStore.prefs(app).getBoolean("enabled",false)).append(" session=").append(SmartButtonStore.prefs(app).getBoolean("listening_session",false)).append(" foregroundService=").append(SmartButtonsService.activeForDiagnostics()).append('\n');
        for(String permission:new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT","android.permission.ACCESS_FINE_LOCATION","android.permission.RECORD_AUDIO"})out.append("Permission ").append(permission.substring(permission.lastIndexOf('.')+1)).append('=').append(app.checkSelfPermission(permission)==0?"granted":"denied").append('\n');
        out.append("\n== 即時藍牙／電源狀態 ==\n").append(systemSnapshot(app));
        out.append("\n== App 接收／GATT 狀態 ==\n").append(SmartButtonsController.install(app).captureSnapshot());
        if(includeMark){File mark=BluetoothJournal.markedFile();if(mark.isFile())try{out.append("\n\n== 上次標記問題時的現場（之前的狀態） ==\n").append(read(mark,450000));}catch(IOException e){out.append("\nMarked snapshot unavailable: ").append(e.getClass().getSimpleName());}}
        out.append("\n\n== 本機事件記錄（跨 App 重啟保留） ==\n").append(tail(BluetoothJournal.history(),historyLimit));
        out.append("\n\n說明：掃描請求接受／接收器自檢，不等於收到按鍵廣播。GATT 閒置斷線可以正常靠廣播接收。沒有廣播不代表已證實系統故障。此檔不含錄音、位置座標、VIN、配對密鑰或電話藍牙清單。\n");
        return scrub(app,out.toString());
    }
    static String systemSnapshot(Context app){
        Future<String> future;
        try{future=system.submit(()->{
            StringBuilder out=new StringBuilder();PowerManager power=(PowerManager)app.getSystemService(Context.POWER_SERVICE);LocationManager location=(LocationManager)app.getSystemService(Context.LOCATION_SERVICE);
            out.append("interactive=").append(power==null?"?":power.isInteractive()).append(" deviceIdle=").append(power==null?"?":power.isDeviceIdleMode()).append(" powerSave=").append(power==null?"?":power.isPowerSaveMode()).append('\n');
            if(power!=null)out.append("ignoringBatteryOptimizations=").append(power.isIgnoringBatteryOptimizations(app.getPackageName())).append('\n');
            out.append("locationEnabled=").append(location==null?"?":location.isLocationEnabled()).append('\n');
            BluetoothManager manager=(BluetoothManager)app.getSystemService(Context.BLUETOOTH_SERVICE);BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
            if(adapter==null)return out.append("Bluetooth adapter unavailable\n").toString();
            try{out.append("adapterState=").append(state(adapter.getState())).append(" enabled=").append(adapter.isEnabled()).append(" discovering=").append(adapter.isDiscovering()).append('\n');}catch(RuntimeException e){out.append("adapter status unavailable: ").append(e.getClass().getSimpleName()).append('\n');}
            for(int profile:new int[]{1,2,11,16})try{out.append("profile[").append(profile).append("]=").append(adapter.getProfileConnectionState(profile)).append('\n');}catch(RuntimeException e){out.append("profile[").append(profile).append("]=unavailable\n");}
            out.append("GATT binder (read-only): ").append(StaleGatt.inspect(adapter)).append('\n');return out.toString();
        });}catch(RejectedExecutionException busy){return "Previous Bluetooth status query is still blocked; metadata query not repeated.\n";}
        try{return future.get(1800,TimeUnit.MILLISECONDS);}catch(Exception e){future.cancel(true);system.purge();return "Bluetooth metadata did not respond within 1800 ms: "+e.getClass().getSimpleName()+"\n";}
    }
    static String mark(Context c)throws IOException{
        BluetoothJournal.event("user_problem_mark","user reports button unresponsive BEFORE changing Bluetooth");
        String report=build(c,false,85000);try(FileOutputStream out=new FileOutputStream(BluetoothJournal.markedFile())){out.write(report.getBytes(StandardCharsets.UTF_8));}return build(c);
    }
    static Uri save(Context c,String report)throws IOException{
        if(Build.VERSION.SDK_INT<29)throw new IOException("Use Android document picker on Android 9");
        String name="OuterVoice-Bluetooth-"+new SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.US).format(new Date())+".txt";
        ContentValues values=new ContentValues();values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);values.put(MediaStore.MediaColumns.MIME_TYPE,"text/plain");values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/OuterVoice");values.put(MediaStore.MediaColumns.IS_PENDING,1);
        ContentResolver resolver=c.getContentResolver();Uri uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);if(uri==null)throw new IOException("Downloads insert returned no URI");
        try{
            try(OutputStream out=resolver.openOutputStream(uri)){if(out==null)throw new IOException("Cannot open export");out.write(report.getBytes(StandardCharsets.UTF_8));}
            ContentValues ready=new ContentValues();ready.put(MediaStore.MediaColumns.IS_PENDING,0);resolver.update(uri,ready,null,null);
        }catch(Exception e){resolver.delete(uri,null,null);if(e instanceof IOException)throw(IOException)e;throw new IOException(e);}
        BluetoothJournal.event("report_exported",name);return uri;
    }
    static Intent shareFile(Context c,Uri uri){Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newUri(c.getContentResolver(),"Outer Voice 藍牙診斷",uri));return i;}
    static String preview(String report){return report.length()<=50000?report:report.substring(0,8500)+"\n\n[中間記錄略去；儲存／分享會包含完整檔案]\n\n"+tail(report,40000);}
    private static String tail(String text,int limit){if(text.length()<=limit)return text;int start=text.indexOf('\n',text.length()-limit);return "[earlier lines omitted]\n"+text.substring(start<0?text.length()-limit:start+1);}
    private static String read(File file,int limit)throws IOException{if(file.length()>limit)throw new IOException("Marked snapshot exceeds bound");try(FileInputStream in=new FileInputStream(file);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))>0)out.write(b,0,n);return new String(out.toByteArray(),StandardCharsets.UTF_8);}}
    private static String scrub(Context c,String text){String result=BluetoothJournal.redact(text);int index=0;for(String address:SmartButtonStore.devices(c)){String name=SmartButtonStore.name(c,address);if(!name.isEmpty())result=result.replace(name,"靈動貼#"+(++index));}return result;}
    private static String state(int value){switch(value){case BluetoothAdapter.STATE_ON:return "ON(12)";case BluetoothAdapter.STATE_OFF:return "OFF(10)";case BluetoothAdapter.STATE_TURNING_ON:return "TURNING_ON(11)";case BluetoothAdapter.STATE_TURNING_OFF:return "TURNING_OFF(13)";default:return String.valueOf(value);}}
}
