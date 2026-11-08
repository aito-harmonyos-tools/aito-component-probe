package local.aito.localadb;
import android.app.*;import android.content.*;import android.os.*;import android.provider.Settings;import android.net.nsd.*;import java.io.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
final class Recovery {
 static android.content.SharedPreferences state(Context c){return c.getSharedPreferences("state",0);}
 static synchronized void log(Context c,String s){try(FileOutputStream f=c.openFileOutput("audit.log",Context.MODE_APPEND)){f.write((System.currentTimeMillis()+" "+s+"\n").getBytes("UTF-8"));f.getFD().sync();}catch(Exception ignored){}state(c).edit().putString("last",s).commit();}
 static synchronized void enableUsb(Context c){
  if(state(c).getBoolean("pending",false))throw new IllegalStateException("Сначала дождитесь текущего таймера");
  String oldCharging=Settings.Global.getString(c.getContentResolver(),"allow_charging_adb");
  log(c,"USB_ENABLE_BEGIN old_usb="+value(c,"adb_enabled")+" old_allow_charging_adb="+oldCharging);
  if(!state(c).contains("usb_repair_original_saved"))state(c).edit().putBoolean("usb_repair_original_saved",true).putString("usb_repair_original_charging",oldCharging).commit();
  put(c,"allow_charging_adb",1);
  put(c,"adb_enabled",1);
  log(c,"USB_ENABLE_REQUESTED usb="+value(c,"adb_enabled")+" wifi="+value(c,"adb_wifi_enabled")+"; physical USB not yet verified");
 }
 static int value(Context c,String key){return Settings.Global.getInt(c.getContentResolver(),key,-1);}
 static void put(Context c,String key,int n){if(!Settings.Global.putInt(c.getContentResolver(),key,n))throw new IllegalStateException("Write rejected: "+key);}
 static int discover(final Context c)throws Exception{
  final NsdManager nsd=c.getSystemService(NsdManager.class);final CountDownLatch latch=new CountDownLatch(1);final AtomicInteger port=new AtomicInteger(-1);final AtomicBoolean resolving=new AtomicBoolean();
  NsdManager.DiscoveryListener dl=new NsdManager.DiscoveryListener(){
   public void onDiscoveryStarted(String t){} public void onDiscoveryStopped(String t){}
   public void onStartDiscoveryFailed(String t,int e){latch.countDown();}public void onStopDiscoveryFailed(String t,int e){}
   public void onServiceLost(NsdServiceInfo s){}
   public void onServiceFound(NsdServiceInfo s){if(!s.getServiceName().startsWith("adb-")||!resolving.compareAndSet(false,true))return;
    nsd.resolveService(s,new NsdManager.ResolveListener(){public void onResolveFailed(NsdServiceInfo s,int e){resolving.set(false);}public void onServiceResolved(NsdServiceInfo s){port.set(s.getPort());latch.countDown();}});
   }
  };
  nsd.discoverServices("_adb-tls-connect._tcp.",NsdManager.PROTOCOL_DNS_SD,dl);
  try{latch.await(18,TimeUnit.SECONDS);}finally{try{nsd.stopServiceDiscovery(dl);}catch(Exception ignored){}}
  if(port.get()<1)throw new IOException("Порт ADB не обнаружен. Нужна доверенная Wi-Fi-сеть.");return port.get();
 }
 static String connect(Context c)throws Exception{
  if(!new File(c.getFilesDir(),"client-key.der").isFile())throw new IOException("Ключ приложения ещё не подготовлен");
  if(value(c,"adb_wifi_enabled")!=1)put(c,"adb_wifi_enabled",1);
  int port=state(c).getInt("port",-1);String output=null;
  if(port>0){try(LocalClient client=new LocalClient(c,port)){output=client.check();}catch(Exception ignored){}}
  if(output==null){port=discover(c);try(LocalClient client=new LocalClient(c,port)){output=client.check();}}
  if(!output.contains("uid=2000(shell)"))throw new IOException("Неожиданный ответ устройства: "+output);
  state(c).edit().putInt("port",port).commit();log(c,"LOCAL_ADB_OK port="+port+" "+output.trim().replace('\n',' '));return output;
 }
 private static PendingIntent alarm(Context c){return PendingIntent.getBroadcast(c,1,new Intent(c,RecoveryReceiver.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 private static boolean disconnectTestsBlocked(){return true;}
 static synchronized void test(Context c,boolean both){
  if(disconnectTestsBlocked())throw new IllegalStateException("Отключение ADB заблокировано: физический USB может не восстановиться.");
  if(both)throw new IllegalStateException("Повторный тест USB заблокирован: в предыдущем тесте флаг вернулся, а USB-функция ADB — нет.");
  if(state(c).getBoolean("pending",false))throw new IllegalStateException("Возврат уже ожидается");
  if(value(c,"adb_wifi_enabled")!=1||value(c,"adb_enabled")!=1)throw new IllegalStateException("Для теста нужны оба включённых канала");
  if(both&&!state(c).getBoolean("wireless_restore_proven",false))throw new IllegalStateException("Сначала проверьте возврат Wi-Fi ADB");
  AlarmManager am=c.getSystemService(AlarmManager.class);if(!am.canScheduleExactAlarms())throw new IllegalStateException("Точный таймер недоступен");
  // Verify permission on the actual USB ADB key without changing its value.
  if(both){put(c,"adb_enabled",1);if(value(c,"adb_enabled")!=1)throw new IllegalStateException("Не подтверждено право восстановления USB ADB");}
  if(!state(c).edit().putBoolean("pending",true).putBoolean("both",both).putLong("due",SystemClock.elapsedRealtime()+30000).commit())throw new IllegalStateException("Не удалось сохранить возврат");
  try{
   am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,SystemClock.elapsedRealtime()+30000,alarm(c));
   log(c,"TEST_ARMED both="+both+" restore=30s");
   if(both)put(c,"adb_enabled",0);
   put(c,"adb_wifi_enabled",0);
   log(c,"TEST_OFF both="+both+" usb="+value(c,"adb_enabled")+" wifi="+value(c,"adb_wifi_enabled"));
  }catch(RuntimeException e){restore(c);throw e;}
 }
 static synchronized void restore(Context c){
  if(!state(c).getBoolean("pending",false))return;
  boolean both=state(c).getBoolean("both",false);
  if(both)put(c,"adb_enabled",1);
  put(c,"adb_wifi_enabled",1);
  log(c,"RESTORE_WRITE both="+both+" uid="+android.os.Process.myUid());
  // Pending remains until authenticated ADB connection proves recovery.
 }
 static void confirm(Context c)throws Exception{
  String response=connect(c);
  if(state(c).getBoolean("pending",false)){
   boolean both=state(c).getBoolean("both",false);
   if(both&&value(c,"adb_enabled")!=1)throw new IOException("USB ADB не восстановлен");
   state(c).edit().putBoolean("pending",false).putBoolean("wireless_restore_proven",true).commit();
   c.getSystemService(AlarmManager.class).cancel(alarm(c));log(c,"NETWORK_RECOVERY_PROVEN both="+both);
   if(both&&!response.contains("USB_CONFIG\nmanufacture,adb"))log(c,"USB_RESTORE_NOT_CONFIRMED: network recovered; inspect USB_CONFIG and host enumeration");
  }
 }
}
