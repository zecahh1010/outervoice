package com.zecadev.outervoice.probe;

import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.TextView;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;

/** Native UI, persistent marker, redacted full-file export and app-only repair checks. */
public final class BluetoothDiagnosticsProbe extends Instrumentation {
    private Context c;private Activity activity,diagnostics;private Object voice;private Uri exported;private File dir,marked;private byte[] oldMarked;
    private final StringBuilder report=new StringBuilder();private final Map<String,Map<String,?>> backup=new HashMap<>();
    private static final String ADDRESS="AA:BB:CC:DD:EE:64",PRIVATE_NAME="PRIVATE_DEVICE_NAME_164";
    interface Task{void run()throws Exception;}interface Condition{boolean ok()throws Exception;}
    private Class<?> cls(String n)throws Exception{return Class.forName("com.zecadev.outervoice."+n,true,c.getClassLoader());}
    private Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
    private Object stat(String cl,String n,Class<?>[] p,Object...a)throws Exception{Method m=cls(cl).getDeclaredMethod(n,p);m.setAccessible(true);return m.invoke(null,a);}
    private Object call(Object o,String n,Class<?>[] p,Object...a)throws Exception{Method m=o.getClass().getDeclaredMethod(n,p);m.setAccessible(true);return m.invoke(o,a);}
    private void ui(Task task)throws Exception{Throwable[] e={null};runOnMainSync(()->{try{task.run();}catch(Throwable t){e[0]=t;}});if(e[0]!=null)throw new Exception(e[0]);}
    private Object mainField(Object o,String n)throws Exception{Object[] result={null};ui(()->result[0]=field(o,n));return result[0];}
    private SharedPreferences prefs(String n){return c.getSharedPreferences(n,0);}
    private void check(boolean value,String text){if(!value)throw new AssertionError(text);report.append("PASS ").append(text).append('\n');}
    private void await(Condition condition,String label)throws Exception{long until=SystemClock.elapsedRealtime()+9000;while(SystemClock.elapsedRealtime()<until){if(condition.ok())return;Thread.sleep(80);}throw new AssertionError(label);}
    private TextView find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return(TextView)v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){TextView found=find(((ViewGroup)v).getChildAt(i),text);if(found!=null)return found;}return null;}
    private void click(Activity a,String text)throws Exception{ui(()->{TextView v=find(a.getWindow().getDecorView(),text);if(v==null||!v.isEnabled())throw new AssertionError("button unavailable: "+text);v.performClick();});}
    private byte[] read(InputStream in)throws IOException{try(InputStream input=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=input.read(b))>0)out.write(b,0,n);return out.toByteArray();}}
    private void restore(){for(String key:backup.keySet()){SharedPreferences.Editor e=prefs(key).edit().clear();for(Map.Entry<String,?> item:backup.get(key).entrySet()){Object value=item.getValue();if(value instanceof String)e.putString(item.getKey(),(String)value);else if(value instanceof Boolean)e.putBoolean(item.getKey(),(Boolean)value);else if(value instanceof Integer)e.putInt(item.getKey(),(Integer)value);else if(value instanceof Long)e.putLong(item.getKey(),(Long)value);else if(value instanceof Float)e.putFloat(item.getKey(),(Float)value);}e.commit();}}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){new Thread(()->{Bundle result=new Bundle();try{
        c=getTargetContext();dir=new File(c.getExternalFilesDir(null),"v164-qa");dir.mkdirs();
        for(String key:new String[]{"smart_buttons","speaking","floating"})backup.put(key,new HashMap<>(prefs(key).getAll()));
        marked=(File)stat("BluetoothJournal","markedFile",new Class<?>[0]);if(marked.isFile())oldMarked=read(new FileInputStream(marked));
        prefs("floating").edit().putBoolean("enabled",false).commit();prefs("speaking").edit().putInt("screen_mode",0).commit();
        prefs("smart_buttons").edit().clear().putBoolean("enabled",true).putBoolean("listening_session",true).putString("pairing_method","callback").putString("devices","[\""+ADDRESS+"\"]").putString("name."+ADDRESS,PRIVATE_NAME).commit();
        activity=startActivitySync(new Intent().setClassName(c,"com.zecadev.outervoice.MainActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Thread.sleep(700);
        ui(()->{voice=stat("VoiceSession","get",new Class<?>[]{Context.class},c);Object owner=stat("SmartButtonsController","install",new Class<?>[]{Context.class},c);call(voice,"toggle",new Class<?>[]{Object.class,int.class},owner,1);call(activity,"showSmartButtons",new Class<?>[0]);});
        ActivityMonitor monitor=addMonitor("com.zecadev.outervoice.BluetoothDiagnosticsActivity",null,false);click(activity,"連線診斷");diagnostics=waitForMonitorWithTimeout(monitor,5000);check(diagnostics!=null,"pairing page opens the native connection diagnostics screen");
        await(()->!((String)mainField(diagnostics,"report")).isEmpty(),"initial report collection");check((Boolean)call(voice,"recording",new Class<?>[0]),"opening diagnostics preserves controller-owned recording");
        String initial=(String)mainField(diagnostics,"report");check(initial.contains("wake_resume")&&initial.contains("scanner_wake_after"),"wake evidence survives earlier app-process restarts");
        stat("BluetoothJournal","event",new Class<?>[]{String.class,String.class},"test_redaction",PRIVATE_NAME+" "+ADDRESS);
        click(diagnostics,"標記剛才無反應");await(()->marked.isFile()&&((String)mainField(diagnostics,"report")).contains("user_problem_mark"),"problem mark persistence");
        String markedText=new String(read(new FileInputStream(marked)),"UTF-8");check(markedText.contains("user_problem_mark"),"problem marker persists the before-recovery scene to private storage");
        click(diagnostics,"儲存診斷檔");await(()->mainField(diagnostics,"exported")!=null,"Downloads export");exported=(Uri)mainField(diagnostics,"exported");
        String saved=new String(read(c.getContentResolver().openInputStream(exported)),"UTF-8");check(saved.contains("Outer Voice 靈動貼／藍牙診斷")&&saved.contains("user_problem_mark"),"full UTF-8 diagnostic file includes marked and recent history");
        check(!saved.contains(ADDRESS)&&!saved.contains(PRIVATE_NAME),"export masks full device addresses and custom names");
        try(Cursor row=c.getContentResolver().query(exported,new String[]{MediaStore.MediaColumns.DISPLAY_NAME,MediaStore.MediaColumns.RELATIVE_PATH,MediaStore.MediaColumns.IS_PENDING},null,null,null)){
            check(row!=null&&row.moveToFirst()&&row.getString(0).startsWith("OuterVoice-Bluetooth-")&&row.getString(1).contains("OuterVoice")&&row.getInt(2)==0,"export is published in Downloads/OuterVoice");
        }
        Intent share=(Intent)stat("BluetoothDiagnostics","shareFile",new Class<?>[]{Context.class,Uri.class},c,exported);check(Intent.ACTION_SEND.equals(share.getAction())&&(share.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0&&exported.equals(share.getClipData().getItemAt(0).getUri()),"share uses a readable content URI without sending to any recipient");
        BluetoothAdapter adapter=((BluetoothManager)c.getSystemService(Context.BLUETOOTH_SERVICE)).getAdapter();int before=adapter.getState();click(diagnostics,"重新建立接收");
        await(()->((TextView)mainField(diagnostics,"hint")).getText().toString().contains("已要求重建"),"app-only recovery snapshot");
        check(adapter.getState()==before&&before==BluetoothAdapter.STATE_ON,"app-only receiver recovery does not toggle system Bluetooth");
        check(prefs("smart_buttons").getString("devices","").contains(ADDRESS)&&(Boolean)call(voice,"recording",new Class<?>[0])&&prefs("speaking").getInt("screen_mode",-1)==0,"manual recovery preserves binding, recording and independent mode");
        Thread.sleep(200);Bitmap shot=getUiAutomation().takeScreenshot();try(FileOutputStream out=new FileOutputStream(new File(dir,"connection-diagnostics.png"))){shot.compress(Bitmap.CompressFormat.PNG,100,out);}shot.recycle();
        report.append("BOUNDARY: native Android UI/export and injected controller state; prior radio tests exercise virtual BLE, not physical Zeekr/VLite.\n");result.putString("result","PASS");
    }catch(Throwable e){report.append("FAIL ").append(e).append('\n');StringWriter trace=new StringWriter();e.printStackTrace(new PrintWriter(trace));report.append(trace);result.putString("result","FAIL");}
    finally{try{if(voice!=null)ui(()->call(voice,"cancel",new Class<?>[0]));if(exported!=null)c.getContentResolver().delete(exported,null,null);if(diagnostics!=null)ui(()->diagnostics.finish());if(activity!=null)ui(()->activity.finish());if(c!=null){ui(()->stat("SmartButtonsService","command",new Class<?>[]{Context.class,String.class},c,"stop"));Thread.sleep(700);restore();}if(marked!=null){if(oldMarked==null)marked.delete();else try(FileOutputStream out=new FileOutputStream(marked)){out.write(oldMarked);}}if(dir!=null)try(FileOutputStream out=new FileOutputStream(new File(dir,"diagnostics-report.txt"))){out.write(report.toString().getBytes("UTF-8"));}}catch(Exception e){report.append("cleanup ").append(e);}result.putString("report",report.toString());finish("PASS".equals(result.getString("result"))?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);}
    },"diagnostic-probe").start();}
}
