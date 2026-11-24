package com.deutschmeister.app;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;

/** Periodic work: Android chooses a suitable time, not an exact alarm. */
public final class KnowledgeSyncScheduler extends JobService {
    private static final int ID=36061;
    public static void schedule(Context c){
        JobScheduler scheduler=(JobScheduler)c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(scheduler==null)return;
        if(!KnowledgeSyncEngine.options(c).getBoolean("enabled",true)){
            scheduler.cancel(ID);return;
        }
        int type=KnowledgeSyncEngine.options(c).getBoolean("wifi_only",true)?
             JobInfo.NETWORK_TYPE_UNMETERED:JobInfo.NETWORK_TYPE_ANY;
        JobInfo job=new JobInfo.Builder(ID,new ComponentName(c,KnowledgeSyncScheduler.class))
             .setRequiredNetworkType(type).setPersisted(true)
             .setPeriodic(24*60*60*1000L).build();
        scheduler.schedule(job);
    }
    @Override public boolean onStartJob(JobParameters params){
        KnowledgeSyncEngine.run(this,false,msg->jobFinished(params,false));return true;
    }
    @Override public boolean onStopJob(JobParameters params){return true;}
}
