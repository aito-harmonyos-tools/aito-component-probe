package local.aito.localadb;
import android.app.job.*;
public final class RecoveryJob extends JobService {
 public boolean onStartJob(final JobParameters p){new Thread(new Runnable(){public void run(){boolean retry=false;
  try{Recovery.confirm(RecoveryJob.this);}catch(Exception e){Recovery.log(RecoveryJob.this,"VERIFY_JOB_ERROR "+e);retry=true;}
  jobFinished(p,retry);
 }},"adb-recovery-check").start();return true;}
 public boolean onStopJob(JobParameters p){return true;}
}