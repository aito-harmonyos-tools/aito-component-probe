package local.aito.localadb;

import android.net.wifi.WifiInfo;
import android.os.IBinder;

/** Run explicitly through app_process from an already working ADB shell. */
public final class CurrentNetworkSetup {
 public static void main(String[] args)throws Exception {
  if(android.os.Process.myUid()!=2000)
   throw new IllegalStateException("Run from ADB shell; this is not an app permission bypass");
  Class<?> services=Class.forName("android.os.ServiceManager");
  IBinder adbBinder=(IBinder)services.getMethod("getService",String.class).invoke(null,"adb");
  IBinder wifiBinder=(IBinder)services.getMethod("getService",String.class).invoke(null,"wifi");
  if(adbBinder==null||wifiBinder==null)throw new IllegalStateException("ADB or Wi-Fi service unavailable");
  Class<?> adbApi=Class.forName("android.debug.IAdbManager");
  Object adb=Class.forName("android.debug.IAdbManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,adbBinder);
  if(!Boolean.TRUE.equals(adbApi.getMethod("isAdbWifiSupported").invoke(adb)))
   throw new IllegalStateException("Wireless ADB is not supported");
  Class<?> wifiApi=Class.forName("android.net.wifi.IWifiManager");
  Object wifi=Class.forName("android.net.wifi.IWifiManager$Stub").getMethod("asInterface",IBinder.class).invoke(null,wifiBinder);
  WifiInfo info=(WifiInfo)wifiApi.getMethod("getConnectionInfo",String.class,String.class).invoke(wifi,"com.android.shell",null);
  String bssid=info==null?null:info.getBSSID();
  if(bssid==null||!bssid.matches("(?i)([0-9a-f]{2}:){5}[0-9a-f]{2}")||
     bssid.equals("02:00:00:00:00:00")||bssid.equals("00:00:00:00:00:00"))
   throw new IllegalStateException("Connect the HU to Wi-Fi first; no usable current BSSID");
  // Explicit consent applies only to the currently connected access point.
  adbApi.getMethod("allowWirelessDebugging",boolean.class,String.class).invoke(adb,true,bssid);
  System.out.println("Current Wi-Fi network authorized. USB ADB was not changed.");
 }
}
