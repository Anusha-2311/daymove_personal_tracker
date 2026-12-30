package in.daymove.app;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.IBinder;
import android.os.SystemClock;
import android.provider.Settings;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.text.NumberFormat;
import java.util.Locale;

public final class StepService extends Service implements SensorEventListener {
    private static final String CHANNEL="walking";
    private static final int ID=400;
    private static final String STOP="in.daymove.app.STOP";
    static boolean active;
    private Journal journal;
    private SensorManager manager;
    private NotificationManager notifications;
    private int boot;
    private long lastUpdate;

    static boolean canRead(Context context) {
        return Build.VERSION.SDK_INT<29 ||
                context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION)==PackageManager.PERMISSION_GRANTED;
    }
    static boolean supported(Context context) {
        SensorManager manager=context.getSystemService(SensorManager.class);
        return manager!=null && manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)!=null;
    }

    @Override public void onCreate() {
        super.onCreate();
        journal=new Journal(this);
        manager=getSystemService(SensorManager.class);
        notifications=getSystemService(NotificationManager.class);
        boot=Settings.Global.getInt(getContentResolver(),Settings.Global.BOOT_COUNT,-1);
    }

    private Notification message(int total) {
        PendingIntent show=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,StepService.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.steps)
                .setContentTitle(NumberFormat.getIntegerInstance(Locale.US).format(total)+" / 10,000 steps")
                .setContentText("Daymove · Counting steps on this phone")
                .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setContentIntent(show)
                .addAction(new Notification.Action.Builder(null,"Stop counting",stop).build()).build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId) {
        if ((intent!=null && STOP.equals(intent.getAction())) || !canRead(this) || !supported(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"Step counter",
                    NotificationManager.IMPORTANCE_LOW));
            startForeground(ID,message(journal.steps(LocalDate.now())));
            if (!active)
                active=manager.registerListener(this, manager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER),
                        SensorManager.SENSOR_DELAY_NORMAL);
        } catch (RuntimeException unavailable) { active=false; }
        journal.prefs.edit().putBoolean("counting",active).apply();
        if (!active) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override public void onSensorChanged(SensorEvent event) {
        long age = Math.max(0,(SystemClock.elapsedRealtimeNanos()-event.timestamp)/1_000_000L);
        LocalDate date=Instant.ofEpochMilli(System.currentTimeMillis()-age)
                .atZone(ZoneId.systemDefault()).toLocalDate();
        int before=journal.steps(date);
        journal.sensor(date,(int)event.values[0],boot);
        int total=journal.steps(date);
        long now=SystemClock.elapsedRealtime();
        if (now-lastUpdate>10000 || (before<Plan.GOAL && total>=Plan.GOAL)) {
            notifications.notify(ID,message(journal.steps(LocalDate.now())));
            lastUpdate=now;
        }
    }
    @Override public void onAccuracyChanged(Sensor sensor,int accuracy) {}
    @Override public IBinder onBind(Intent intent) { return null; }
    @Override public void onDestroy() {
        if (manager!=null) manager.unregisterListener(this);
        active=false;
        journal.prefs.edit().putBoolean("counting",false).remove("step.last").apply();
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
