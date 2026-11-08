package local.aito.localadb;
import android.content.*;import android.provider.Settings;import android.net.nsd.*;import java.io.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
final class AdbControl {
 static android.content.SharedPreferences state(Context c){return c.getSharedPreferences("state",0);}
 static synchronized void log(Context c,String s){try(FileOutputStream f=c.openFileOutput("audit.log",Context.MODE_APPEND)){f.write((System.currentTimeMillis()+" "+s+"\n").getBytes("UTF-8"));f.getFD().sync();}catch(Exception ignored){}state(c).edit().putString("last",s).commit();}
 static synchronized void enableUsb(Context c){
  String oldCharging=Settings.Global.getString(c.getContentResolver(),"allow_charging_adb");
  log(c,"USB_ENABLE_BEGIN old_usb="+value(c,"adb_enabled")+" old_allow_charging_adb="+oldCharging);
  if(!state(c).contains("usb_repair_original_saved"))state(c).edit().putBoolean("usb_repair_original_saved",true).putString("usb_repair_original_charging",oldCharging).commit();
  enable(c,"allow_charging_adb");
  enable(c,"adb_enabled");
  log(c,"USB_ENABLE_REQUESTED usb="+value(c,"adb_enabled")+" wifi="+value(c,"adb_wifi_enabled")+"; physical USB not yet verified");
 }
 static int value(Context c,String key){return Settings.Global.getInt(c.getContentResolver(),key,-1);}
 private static void enable(Context c,String key){if(!Settings.Global.putInt(c.getContentResolver(),key,1))throw new IllegalStateException("Write rejected: "+key);}
 private static boolean isLocalHost(java.net.InetAddress address){
  if(address==null)return false;
  try{return address.isLoopbackAddress()||java.net.NetworkInterface.getByInetAddress(address)!=null;}
  catch(java.net.SocketException error){return false;}
 }
 static int discover(final Context c)throws Exception{
  final NsdManager nsd=c.getSystemService(NsdManager.class);final CountDownLatch latch=new CountDownLatch(1);final AtomicInteger port=new AtomicInteger(-1);final AtomicBoolean resolving=new AtomicBoolean();
  NsdManager.DiscoveryListener dl=new NsdManager.DiscoveryListener(){
   public void onDiscoveryStarted(String t){} public void onDiscoveryStopped(String t){}
   public void onStartDiscoveryFailed(String t,int e){latch.countDown();}public void onStopDiscoveryFailed(String t,int e){}
   public void onServiceLost(NsdServiceInfo s){}
   public void onServiceFound(NsdServiceInfo s){if(!resolving.compareAndSet(false,true))return;
    nsd.resolveService(s,new NsdManager.ResolveListener(){public void onResolveFailed(NsdServiceInfo s,int e){resolving.set(false);}public void onServiceResolved(NsdServiceInfo s){
     if(!isLocalHost(s.getHost())){resolving.set(false);return;}
     port.set(s.getPort());latch.countDown();
    }});
   }
  };
  nsd.discoverServices("_adb-tls-connect._tcp.",NsdManager.PROTOCOL_DNS_SD,dl);
  try{latch.await(18,TimeUnit.SECONDS);}finally{try{nsd.stopServiceDiscovery(dl);}catch(Exception ignored){}}
  if(port.get()<1)throw new IOException("Порт ADB не обнаружен. Нужна доверенная Wi-Fi-сеть.");return port.get();
 }
 static String connect(Context c)throws Exception{
  enable(c,"adb_wifi_enabled");
  log(c,"WIFI_ENABLE_REQUESTED wifi="+value(c,"adb_wifi_enabled")+"; connection not yet verified");
  if(!new File(c.getFilesDir(),"client-key.der").isFile())throw new IOException("Включение сетевого ADB запрошено. Для проверки связи нужен сопряжённый ключ приложения");
  int port=state(c).getInt("port",-1);String output=null;
  if(port>0){try(LocalClient client=new LocalClient(c,port)){output=client.check();}catch(Exception ignored){}}
  if(output==null){port=discover(c);try(LocalClient client=new LocalClient(c,port)){output=client.check();}}
  if(!output.contains("uid=2000(shell)"))throw new IOException("Неожиданный ответ устройства: "+output);
  state(c).edit().putInt("port",port).commit();log(c,"LOCAL_ADB_OK port="+port+" "+output.trim().replace('\n',' '));return output;
 }
}
