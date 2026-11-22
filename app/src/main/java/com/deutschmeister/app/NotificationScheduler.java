package com.deutschmeister.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import java.util.Calendar;

/** Offline, local daily reminders; inexact alarms avoid special exact-alarm permission. */
public class NotificationScheduler extends BroadcastReceiver {
    private static final String CHANNEL="deutschmeister_daily_tests_";
    public static void scheduleAll(Context context){
        SharedPreferences p=context.getSharedPreferences("deutschmeister_settings",Context.MODE_PRIVATE);
        AlarmManager am=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
        if(am==null)return;
        for(int i=0;i<8;i++){
            Intent intent=new Intent(context,NotificationScheduler.class).setAction("dm_reminder_"+i).putExtra("test",i);
            PendingIntent pi=PendingIntent.getBroadcast(context,3100+i,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            am.cancel(pi);
            if(!p.getBoolean("notifications",false)||i>=p.getInt("daily_tests",4))continue;
            String[] time=p.getString("notification_time_"+i,defaultTime(i)).split(":");
            try{
                Calendar cal=Calendar.getInstance();cal.set(Calendar.HOUR_OF_DAY,Integer.parseInt(time[0]));cal.set(Calendar.MINUTE,Integer.parseInt(time[1]));cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);
                if(cal.getTimeInMillis()<=System.currentTimeMillis())cal.add(Calendar.DATE,1);
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cal.getTimeInMillis(),pi);
            }catch(Exception ignored){}
        }
    }
    private static String defaultTime(int i){String[] d={"09:00","12:00","16:00","20:00","21:00","21:30","22:00","22:30"};return d[Math.min(i,7)];}
    @Override public void onReceive(Context context,Intent intent){
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())){scheduleAll(context);return;}
        int i=intent.getIntExtra("test",0);
        SharedPreferences prefs=context.getSharedPreferences("deutschmeister_settings",Context.MODE_PRIVATE);
        if(!prefs.getBoolean("notifications",false))return;
        // Re-arm all notifications for the following day; Android may delay inexact alarms.
        scheduleAll(context);
        if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
        NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
        if(manager==null)return;
        String channel=CHANNEL+Math.min(i,4);
        if(Build.VERSION.SDK_INT>=26){
            NotificationChannel c=new NotificationChannel(channel,"DeutschMeister · Teststufe "+(Math.min(i,4)+1),NotificationManager.IMPORTANCE_DEFAULT);
            c.setDescription("Offline-Erinnerung für den Deutschtest");
            // Four bundled, progressively more pronounced local notification tones.
            int toneId=i>=4?4:i+1;
            Uri sound=Uri.parse("android.resource://"+context.getPackageName()+"/raw/test_"+toneId);
            c.setSound(sound,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build());
            manager.createNotificationChannel(c);
        }
        Intent open=new Intent(context,QuickTrainingActivity.class);
        PendingIntent tap=PendingIntent.getActivity(context,700+i,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        String[] levels={"Aufwärmen · A1–B1","A2–B1","B1–B2","B2–C1"};
        String level=i<4?levels[i]:"Gemischte Wiederholung";
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,channel):new Notification.Builder(context);
        if(Build.VERSION.SDK_INT<26){
            int toneId=i>=4?4:i+1;
            b.setSound(Uri.parse("android.resource://"+context.getPackageName()+"/raw/test_"+toneId));
        }
        b.setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("DeutschMeister · Test "+(i+1))
            .setContentText(level+" · Zeit für dein Training!").setContentIntent(tap).setAutoCancel(true);
        // Subtle difficulty-specific vibration (no bundled audio dependencies).
        if(i==0)b.setVibrate(new long[]{0,80});
        else if(i==1)b.setVibrate(new long[]{0,90,120,90});
        else if(i==2)b.setVibrate(new long[]{0,100,110,100,110,100});
        else b.setVibrate(new long[]{0,120,100,120,100,120});
        manager.notify(800+i,b.build());
    }
}
