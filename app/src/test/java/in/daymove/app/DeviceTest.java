package in.daymove.app;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.time.LocalDate;
import android.app.Activity;
import android.view.View;
import android.content.Intent;
import android.Manifest;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk={26,35},qualifiers="w360dp-h750dp-xhdpi")
public class DeviceTest {
 @Test public void testDeniedAndResume() {
  Journal data=new Journal(RuntimeEnvironment.getApplication());
  data.prefs.edit().clear().putBoolean("voice",false).commit();
  try (var main=Robolectric.buildActivity(MainActivity.class).setup()){
   View root=main.get().getWindow().getDecorView();
   assertNotNull(AndroidFlowTest.find(root,"Start workout"));
   assertNotNull(AndroidFlowTest.find(root,"0 / 10,000"));
   main.get().onRequestPermissionsResult(10,new String[]{Manifest.permission.CAMERA},new int[]{-1});
   Intent intent=Shadows.shadowOf(main.get()).getNextStartedActivity();
   assertEquals(WorkoutActivity.class.getName(),intent.getComponent().getClassName());
  }
  try (var controller=Robolectric.buildActivity(WorkoutActivity.class).setup()){
   View root=controller.get().getWindow().getDecorView();
   AndroidFlowTest.find(root,"Start now").performClick();
   assertNotNull(AndroidFlowTest.find(root,"EXERCISE 1 / 8"));
   controller.pause().resume();
   assertNotNull(AndroidFlowTest.find(root,"PAUSED"));
   AndroidFlowTest.find(root,"Resume").performClick();
   assertNotNull(AndroidFlowTest.find(root,"EXERCISE 1 / 8"));
  }
  try (var main=Robolectric.buildActivity(MainActivity.class).setup()){
   assertNotNull(AndroidFlowTest.find(main.get().getWindow().getDecorView(),"Resume workout"));
  }
 }
}
