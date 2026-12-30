package in.daymove.app;
import android.hardware.*;
import android.app.*;
import android.content.*;
import android.os.SystemClock;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import java.time.LocalDate;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class StepTest {
 @Test public void hardwareCounter() {
   Application app=RuntimeEnvironment.getApplication();
   shadowOf(app).grantPermissions(android.Manifest.permission.ACTIVITY_RECOGNITION,
      android.Manifest.permission.FOREGROUND_SERVICE,android.Manifest.permission.FOREGROUND_SERVICE_HEALTH,
      android.Manifest.permission.POST_NOTIFICATIONS);
   SensorManager manager=app.getSystemService(SensorManager.class);
   Sensor steps=ShadowSensor.newInstance(Sensor.TYPE_STEP_COUNTER);
   shadowOf(manager).addSensor(steps);
   Journal journal=new Journal(app);
   journal.prefs.edit().clear().commit();
   assertTrue(StepService.supported(app));
   var service=Robolectric.buildService(StepService.class).create();
   try {
     StepService running=service.get();
     running.onStartCommand(new Intent(app,StepService.class),0,1);
     assertTrue(StepService.active);
     SensorEvent e=ShadowSensorManager.createSensorEvent(1);
     e.sensor=steps;
     e.timestamp=SystemClock.elapsedRealtimeNanos();
     e.values[0]=42005;
     running.onSensorChanged(e);
     assertEquals(0,journal.steps(LocalDate.now()));
     e.values[0]=42018;
     running.onSensorChanged(e);
     assertEquals(13,journal.steps(LocalDate.now()));
     journal.enterTotal(LocalDate.now(),9999);
     e.values[0]=42019;
     running.onSensorChanged(e);
     assertEquals(10000,journal.steps(LocalDate.now()));
     running.onStartCommand(new Intent(app,StepService.class).setAction("in.daymove.app.STOP"),0,2);
   } finally { service.destroy(); }
   assertFalse(StepService.active);
 }
}
