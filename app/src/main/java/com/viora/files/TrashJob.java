package com.viora.files;
import android.app.job.*;
import android.content.*;
public class TrashJob extends JobService {
 private volatile boolean stopped;
 public boolean onStartJob(JobParameters p){stopped=false;new Thread(()->{if(getSharedPreferences("prefs",0).getBoolean("autoTrash",true)&&!stopped)new TrashStore(this).expire();if(!stopped)jobFinished(p,false);}).start();return true;}
 public boolean onStopJob(JobParameters p){stopped=true;return false;}
 static void schedule(Context c){JobScheduler j=c.getSystemService(JobScheduler.class);if(c.getSharedPreferences("prefs",0).getBoolean("autoTrash",true))j.schedule(new JobInfo.Builder(30,new ComponentName(c,TrashJob.class)).setPeriodic(24*60*60*1000L).setPersisted(true).build());else j.cancel(30);}
}
