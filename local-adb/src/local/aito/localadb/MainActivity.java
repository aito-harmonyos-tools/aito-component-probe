package local.aito.localadb;
import android.app.*;import android.os.*;import android.widget.*;import android.view.*;import android.graphics.Color;
public final class MainActivity extends Activity {
 private TextView status;private Button connect,wifi,both,usb;private volatile boolean busy;private final Handler h=new Handler(Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){refresh();h.postDelayed(this,1000);}};
 public void onCreate(Bundle b){super.onCreate(b);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(64,32,64,32);root.setBackgroundColor(Color.rgb(20,24,28));
  TextView title=new TextView(this);title.setText("Локальный ADB · без USB-хаба");title.setTextSize(28);title.setTextColor(Color.WHITE);root.addView(title);
  TextView help=new TextView(this);help.setText("Приложение подключается к ADB этого ГУ через Wi-Fi. Нужна ранее разрешённая сеть. Подключение запускается кнопкой. Проверка читает идентификатор ГУ и USB-конфигурацию.");help.setTextSize(18);help.setTextColor(Color.LTGRAY);root.addView(help);
  connect=new Button(this);connect.setText("Включить сетевой ADB и подключиться");root.addView(connect);
  usb=new Button(this);usb.setText("Восстановить USB ADB — без отключения Wi-Fi");root.addView(usb);
  usb.setOnClickListener(new View.OnClickListener(){public void onClick(View v){try{Recovery.enableUsb(MainActivity.this);}catch(Exception e){Recovery.log(MainActivity.this,"USB_ENABLE_ERROR "+e);}refresh();}});
  wifi=new Button(this);wifi.setText("Тест отключения Wi-Fi ADB заблокирован");root.addView(wifi);
  both=new Button(this);both.setText("Тест обоих каналов заблокирован до исправления возврата USB");root.addView(both);
  status=new TextView(this);status.setTextSize(18);status.setTextColor(Color.WHITE);root.addView(status);
  connect.setOnClickListener(new View.OnClickListener(){public void onClick(View v){runConnect();}});
  wifi.setOnClickListener(new View.OnClickListener(){public void onClick(View v){test(false);}});
  both.setOnClickListener(new View.OnClickListener(){public void onClick(View v){
   new AlertDialog.Builder(MainActivity.this).setTitle("Проверка восстановления")
    .setMessage("Оба канала ADB будут выключены на 30 секунд. Возврат выполнит таймер ГУ. Не выключайте автомобиль во время проверки.")
    .setNegativeButton("Отмена",null).setPositiveButton("Начать тест",new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int which){test(true);}}).show();
  }});
  ScrollView scroll=new ScrollView(this);scroll.addView(root);setContentView(scroll);getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
 }
 private void test(boolean all){try{Recovery.test(this,all);}catch(Exception e){Recovery.log(this,"TEST_ERROR "+e);}refresh();}
 private void runConnect(){if(busy)return;busy=true;new Thread(new Runnable(){public void run(){try{
   if(Recovery.state(MainActivity.this).getBoolean("pending",false)&&SystemClock.elapsedRealtime()<Recovery.state(MainActivity.this).getLong("due",0))throw new IllegalStateException("Дождитесь таймера возврата");
   Recovery.restore(MainActivity.this);Recovery.confirm(MainActivity.this);
  }catch(Exception e){Recovery.log(MainActivity.this,"CONNECT_ERROR "+e);}finally{busy=false;h.post(new Runnable(){public void run(){refresh();}});}}},"local-adb").start();}
 private void refresh(){boolean pending=Recovery.state(this).getBoolean("pending",false);String s="Флаг USB ADB (не проверка кабеля): "+Recovery.value(this,"adb_enabled")+" · Wi-Fi ADB: "+Recovery.value(this,"adb_wifi_enabled")+"\n"+Recovery.state(this).getString("last","");if(pending)s+="\nВозврат через "+Math.max(0,(Recovery.state(this).getLong("due",0)-SystemClock.elapsedRealtime())/1000)+" с";if(!s.contentEquals(status.getText()))status.setText(s);
  connect.setEnabled(!busy&&(!pending||SystemClock.elapsedRealtime()>=Recovery.state(this).getLong("due",0)));wifi.setEnabled(false);both.setEnabled(false);usb.setEnabled(!pending);
 }
 protected void onResume(){super.onResume();h.post(tick);}protected void onPause(){h.removeCallbacks(tick);super.onPause();}

}
