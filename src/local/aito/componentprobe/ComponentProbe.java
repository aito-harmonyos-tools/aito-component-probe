package local.aito.componentprobe;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
public class ComponentProbe extends Instrumentation {
 private Bundle args;
 @Override public void onCreate(Bundle b){super.onCreate(b);args=b;start();}
 @Override public void onStart(){
  Bundle result=new Bundle(); UiAutomation automation=null;
  try {
   int user=android.os.Process.myUid()/100000;
   if(user!=10) throw new IllegalStateException("Only Android user 10 supported; actual="+user);
   String mode=args==null?"status":args.getString("mode","status");
   if(!mode.equals("status")&&!mode.equals("disable")&&!mode.equals("restore"))throw new IllegalArgumentException("Invalid mode");
   ComponentName component=new ComponentName("com.huawei.ivi.usercenter","com.huawei.ivi.usercenter.SplashActivity");
   PackageManager pm=getTargetContext().getPackageManager();
   int before=pm.getComponentEnabledSetting(component);
   result.putInt("before",before);result.putInt("user",user);
   automation=getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
   automation.adoptShellPermissionIdentity("android.permission.CHANGE_COMPONENT_ENABLED_STATE");
   result.putInt("delegatedPermission",getTargetContext().checkSelfPermission("android.permission.CHANGE_COMPONENT_ENABLED_STATE"));
   if(!mode.equals("status")) {
    int target=mode.equals("disable")?PackageManager.COMPONENT_ENABLED_STATE_DISABLED:PackageManager.COMPONENT_ENABLED_STATE_DEFAULT;
    pm.setComponentEnabledSetting(component,target,PackageManager.DONT_KILL_APP);
    int after=pm.getComponentEnabledSetting(component);
    result.putInt("after",after);
    if(after!=target)throw new IllegalStateException("Requested state="+target+" actual="+after);
   }
   result.putString("mode",mode); result.putString("result","OK");
  }catch(Throwable e){result.putString("result","ERROR");result.putString("error",e.toString());}
  finally{if(automation!=null)automation.dropShellPermissionIdentity();}
  finish(-1,result);
 }
}
