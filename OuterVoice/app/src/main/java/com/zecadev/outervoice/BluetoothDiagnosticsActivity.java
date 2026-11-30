package com.zecadev.outervoice;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Persistent diagnostic history with explicit mark/share/export and app-only recovery. */
public final class BluetoothDiagnosticsActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ArrayList<Button> actions=new ArrayList<>();private TextView text,hint;private String report="";private Uri exported;private float scale=1;
    private int px(int value){return Math.round(value*scale);}
    interface Work{String run()throws Exception;}
    private Button button(LinearLayout row,String label,Runnable action){Button b=new Button(this);b.setText(label);b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(15));row.addView(b,new LinearLayout.LayoutParams(0,px(54),1));b.setOnClickListener(v->action.run());actions.add(b);return b;}
    @Override public void onCreate(Bundle state){super.onCreate(state);android.util.DisplayMetrics metrics=getResources().getDisplayMetrics();scale=Math.min(metrics.widthPixels/1024f,metrics.heightPixels/600f);getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(px(18),px(8),px(18),px(10));root.setBackgroundColor(0xff10191e);setContentView(root);
        LinearLayout head=new LinearLayout(this);Button back=new Button(this);back.setText("返回");back.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(16));head.addView(back,new LinearLayout.LayoutParams(px(90),px(48)));back.setOnClickListener(v->finish());TextView title=new TextView(this);title.setText("靈動貼／藍牙連線診斷");title.setTextColor(Color.WHITE);title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(23));title.setGravity(Gravity.CENTER_VERTICAL);head.addView(title,new LinearLayout.LayoutParams(0,px(48),1));root.addView(head);
        hint=new TextView(this);hint.setText("無反應時先「標記問題」，再重開藍牙；記錄會保留供你分享。完整檔案存於下載／OuterVoice。");hint.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(14));hint.setTextColor(0xffaabdc8);root.addView(hint,new LinearLayout.LayoutParams(-1,px(45)));
        LinearLayout first=new LinearLayout(this),second=new LinearLayout(this);root.addView(first);root.addView(second);
        button(first,"更新狀態",()->collect(false));button(first,"標記剛才無反應",()->collect(true));button(first,"重新建立接收",()->run(()->{
            BluetoothDiagnostics.mark(this);SmartButtonsController.install(this).action(SmartButtonsService.RECOVER);Thread.sleep(800);return BluetoothDiagnostics.build(this);
        },"已要求重建 App 接收；系統藍牙沒有關閉"));
        button(second,"分享診斷檔",()->export(true));button(second,"儲存診斷檔",()->export(false));button(second,"複製摘要",()->{((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Outer Voice 藍牙診斷",BluetoothDiagnostics.preview(report)));toast("已複製狀態及最近記錄；完整記錄可儲存或分享");});
        ScrollView scroll=new ScrollView(this);text=new TextView(this);text.setTextColor(0xffedf5f7);text.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(13));text.setTextIsSelectable(true);text.setPadding(px(10),px(8),px(10),px(10));scroll.addView(text);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));collect(false);
    }
    private void collect(boolean mark){run(()->mark?BluetoothDiagnostics.mark(this):BluetoothDiagnostics.build(this),mark?"已保存問題當刻現場；之後可連同恢復後記錄分享":"已更新即時狀態");}
    private void run(Work work,String done){setBusy(true);hint.setText("正在收集本機診斷…");worker.execute(()->{try{String value=work.run();runOnUiThread(()->{if(isFinishing()||isDestroyed())return;report=value;exported=null;text.setText(BluetoothDiagnostics.preview(value));hint.setText(done);setBusy(false);});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;hint.setText("診斷未完成："+e.getMessage());setBusy(false);});}});}
    private void export(boolean share){
        if(report.isEmpty()){collect(false);return;}
        if(Build.VERSION.SDK_INT<29){if(share){Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,BluetoothDiagnostics.preview(report));startActivity(Intent.createChooser(i,"分享藍牙診斷"));}else try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"OuterVoice-Bluetooth.txt"),91);}catch(ActivityNotFoundException e){toast("此車機沒有檔案選擇器，請使用分享或複製摘要");}return;}
        setBusy(true);String captured=report;worker.execute(()->{try{Uri uri=exported==null?BluetoothDiagnostics.save(this,captured):exported;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;exported=uri;setBusy(false);hint.setText("完整診斷檔已存於 下載／OuterVoice");if(share)try{startActivity(Intent.createChooser(BluetoothDiagnostics.shareFile(this,uri),"分享藍牙診斷"));}catch(ActivityNotFoundException e){toast("此車機沒有分享程式；可到下載／OuterVoice 複製檔案");}});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||isDestroyed())return;setBusy(false);hint.setText("儲存失敗："+e.getMessage()+"；仍可複製摘要");});}});
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==91&&result==RESULT_OK&&data!=null&&data.getData()!=null){Uri uri=data.getData();run(()->{try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IOException("Cannot write document");out.write(report.getBytes(StandardCharsets.UTF_8));}return report;},"診斷檔已儲存");}}
    private void setBusy(boolean busy){for(Button b:actions)b.setEnabled(!busy);}
    private void toast(String value){Toast.makeText(this,value,Toast.LENGTH_LONG).show();}
    @Override protected void onDestroy(){worker.shutdown();super.onDestroy();}
}
