package local.aito.localadb;
import android.content.*;
public final class RecoveryReceiver extends BroadcastReceiver {
 public void onReceive(final Context context,Intent intent){final PendingResult pending=goAsync();
  try{Recovery.restore(context);}catch(Exception e){Recovery.log(context,"RECOVERY_ERROR "+e);pending.finish();return;}
  // The alarm restores settings immediately; Activity verifies the connection on next launch.
  Recovery.log(context,"ALARM_RESTORED");
  android.app.job.JobInfo job=new android.app.job.JobInfo.Builder(1,new ComponentName(context,RecoveryJob.class)).setMinimumLatency(2000).setOverrideDeadline(8000).build();
  int scheduled=context.getSystemService(android.app.job.JobScheduler.class).schedule(job);
  Recovery.log(context,"VERIFY_JOB_SCHEDULED result="+scheduled);pending.finish();
 }
}
