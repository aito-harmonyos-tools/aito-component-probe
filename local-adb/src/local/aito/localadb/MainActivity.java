package local.aito.localadb;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;
import android.view.WindowManager;
import android.view.View;
import android.graphics.Color;

public final class MainActivity extends Activity {
 private TextView status;
 private Button connect,usb;
 private volatile boolean busy;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){refresh();handler.postDelayed(this,1000);}};

 public void onCreate(Bundle state){
  super.onCreate(state);
  LinearLayout root=new LinearLayout(this);
  root.setOrientation(1);root.setPadding(64,32,64,32);root.setBackgroundColor(Color.rgb(20,24,28));
  TextView title=new TextView(this);title.setText("Локальный ADB · только включение");title.setTextSize(28);title.setTextColor(Color.WHITE);root.addView(title);
  TextView help=new TextView(this);
  help.setText("Тест включения ADB. Нужны заранее выданные права. Для сетевого подключения нужны доверенная Wi-Fi-сеть и сопряжённый ключ. Значение флага не гарантирует работу USB. Не отключайте ADB через другие настройки: инженерное меню может не вернуть доступ.");
  help.setTextSize(18);help.setTextColor(Color.LTGRAY);root.addView(help);
  connect=new Button(this);connect.setText("Включить сетевой ADB и проверить связь");root.addView(connect);
  usb=new Button(this);usb.setText("Запросить включение USB ADB");root.addView(usb);
  status=new TextView(this);status.setTextSize(18);status.setTextColor(Color.WHITE);root.addView(status);
  connect.setOnClickListener(new View.OnClickListener(){public void onClick(View view){runConnect();}});
  usb.setOnClickListener(new View.OnClickListener(){public void onClick(View view){
   try{AdbControl.enableUsb(MainActivity.this);}catch(Exception error){AdbControl.log(MainActivity.this,"USB_ENABLE_ERROR "+error);}
   refresh();
  }});
  ScrollView scroll=new ScrollView(this);scroll.addView(root);setContentView(scroll);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
 }

 private void runConnect(){
  if(busy)return;
  busy=true;refresh();
  new Thread(new Runnable(){public void run(){
   try{AdbControl.connect(MainActivity.this);}catch(Exception error){AdbControl.log(MainActivity.this,"CONNECT_ERROR "+error);}
   finally{busy=false;handler.post(new Runnable(){public void run(){refresh();}});}
  }},"local-adb").start();
 }

 private void refresh(){
  String text="Флаг USB ADB (не проверка кабеля): "+AdbControl.value(this,"adb_enabled")+
   " · Wi-Fi ADB: "+AdbControl.value(this,"adb_wifi_enabled")+"\n"+AdbControl.state(this).getString("last","");
  if(!text.contentEquals(status.getText()))status.setText(text);
  connect.setEnabled(!busy);usb.setEnabled(!busy);
 }
 protected void onResume(){super.onResume();handler.post(tick);}
 protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
}
