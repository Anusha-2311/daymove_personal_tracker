package in.daymove.app;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import java.io.*;
import java.time.LocalDate;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static in.daymove.app.AndroidFlowTest.find;
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk={26,35},qualifiers="w360dp-h750dp-xhdpi")
public class CaptureTest {
 @Test public void contentUriHandlesCameraResponse() throws Exception {
   var app=RuntimeEnvironment.getApplication();
   Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.CAMERA);
   PhotoProvider provider=Robolectric.setupContentProvider(PhotoProvider.class,PhotoProvider.AUTHORITY);
   try (var controller=Robolectric.buildActivity(MealActivity.class,MealActivity.open(app,LocalDate.now(),null)).setup()) {
    var owner=controller.get();
    View root=owner.getWindow().getDecorView();
    find(root,"Take photo").performClick();
    Intent capture=Shadows.shadowOf(owner).getNextStartedActivity();
    Uri temp=capture.getClipData().getItemAt(0).getUri();
    File f=PhotoProvider.file(owner,temp);
    try (var output=new ParcelFileDescriptor.AutoCloseOutputStream(provider.openFile(temp,"w"))){
        Bitmap bitmap=Bitmap.createBitmap(360,480,Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(0xFFcc5588);
        assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG,85,output));
    }
    assertTrue(f.length()>0);
    assertEquals(360,MealPhoto.read(owner,temp).getWidth());
    owner.onActivityResult(41,android.app.Activity.RESULT_OK,null);
    for (int i=0;i<240 && find(root,"Checking photo on this phone…")!=null;i++){
      Thread.sleep(30); Shadows.shadowOf(Looper.getMainLooper()).idle();
    }
    assertNull(find(root,"Could not read that photo. Choose another or add a food."));
    assertNotNull(find(root,"Remove photo"));
    assertFalse(f.exists());
   }
 }
}
