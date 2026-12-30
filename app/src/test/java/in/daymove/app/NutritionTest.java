package in.daymove.app;

import static org.junit.Assert.*;
import android.app.*;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.widget.EditText;
import android.widget.ListView;
import java.time.LocalDate;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=34,qualifiers="w390dp-h850dp-xxhdpi")
public class NutritionTest {
    private Context app;
    private IntakeLog log;
    private Foods catalog;
    private final LocalDate date=LocalDate.of(2027,1,4);
    @Before public void setup() throws Exception {
        app=RuntimeEnvironment.getApplication();
        log=IntakeLog.get(app);
        log.getWritableDatabase().delete("intake",null,null);
        catalog=Foods.catalog(app.getAssets());
    }
    @Test public void portionsUseConfirmedServingSizes() throws Exception {
        Foods.Food rice=catalog.search("white rice").get(0);
        Foods.Food idli=catalog.search("idly").get(0);
        assertEquals("168878",rice.id);
        assertEquals("168878",catalog.search("rice").get(0).id);
        assertTrue(catalog.search("rice").stream().anyMatch(f->f.id.equals("169704")));
        assertEquals("ASC144",idli.id);
        Foods.Portion bowl=new Foods.Portion(rice,rice.grams);
        assertEquals(205.4,bowl.kcal(),.001);
        assertEquals(4.2502,bowl.protein(),.001);
        Foods.Portion pair=new Foods.Portion(idli,2*idli.grams);
        assertEquals(68.94,pair.kcal(),.01);
        assertEquals(2.324,pair.protein(),.002);
        assertEquals("ASC096",catalog.search("chapathi").get(0).id);
        assertEquals("171284",catalog.search("perugu").get(0).id);
        assertFalse(catalog.search("dosa").isEmpty());
        assertEquals("173424",catalog.search("guddu").get(0).id);
        assertEquals("171265",catalog.search("paalu").get(0).id);
        assertTrue(catalog.search("sandwich").get(0).key.endsWith(" sandwich"));
        assertFalse(catalog.search("chilli paneer").stream().anyMatch(f->f.id.equals("ASC224")));
    }
    @Test public void waterCanBeCorrectedWithoutChangingYesterday() {
        String glass=log.addWater(date,250);
        String bottle=log.addWater(date,500);
        log.addWater(date.minusDays(1),150);
        assertEquals(750,log.total(date).ml);
        log.updateWater(glass,180);
        assertEquals(680,log.total(date).ml);
        log.delete(bottle);
        assertEquals(180,log.total(date).ml);
        assertEquals(150,log.total(date.minusDays(1)).ml);
        assertEquals(0,log.total(date.plusDays(1)).ml);
        assertEquals(2,log.history().size());
    }
    @Test public void mealAndPhotoEditIsAtomicAndKeepsOldJournal() throws Exception {
        Journal old=new Journal(app);
        old.enterTotal(date,7420);
        Session workout=old.create(date);
        workout.begin();
        workout.tick(5700);
        old.save(workout);
        byte[] photo={1,2,3,4};
        Foods.Portion idli=new Foods.Portion(catalog.search("idli").get(0),100);
        Foods.Portion sambar=new Foods.Portion(catalog.search("sambar").get(0),150);
        log.saveMeal("meal",date,"Idli + sambar",Arrays.asList(idli,sambar),photo,false);
        assertEquals(1,log.total(date).meals);
        assertEquals(2,Foods.decode(log.entry("meal").parts).size());
        assertArrayEquals(photo,log.entry("meal").photo);
        assertEquals(idli.kcal()+sambar.kcal(),log.total(date).kcal,.0001);
        log.saveMeal("meal",date,"Idli",Collections.singletonList(idli),null,true);
        assertEquals(1,log.total(date).meals);
        assertNull(log.entry("meal").photo);
        assertEquals(idli.protein(),log.total(date).protein,.0001);
        log.delete("meal");
        assertTrue(log.entries(date).isEmpty());
        assertEquals(7420,old.steps(date));
        assertEquals(5700,old.load(date).activeMillis());
    }
    @Test public void imageInputAndUnsignedOutput() {
        Bitmap sample=Bitmap.createBitmap(200,200,Bitmap.Config.ARGB_8888);
        sample.eraseColor(Color.rgb(220,17,70));
        byte[] pixels=MealPhoto.pixels(sample);
        assertEquals(192*192*3,pixels.length);
        assertEquals(220,pixels[0]&255);
        assertEquals(17,pixels[1]&255);
        assertEquals(70,pixels[2]&255);
        List<String> labels=Arrays.asList("background","Dosa","Idli","Rice");
        assertEquals(Arrays.asList("Idli","Dosa"),MealPhoto.suggestions(labels,new byte[]{0,22,(byte)220,2}));
        assertTrue(MealPhoto.suggestions(labels,new byte[]{(byte)130,25,8,4}).isEmpty());
        assertTrue(MealPhoto.suggestions(labels,new byte[]{2,10,12,9}).isEmpty());
        assertTrue(MealPhoto.suggestions(Arrays.asList("background","/g/unknown"),new byte[]{0,(byte)210}).isEmpty());
    }
    @Test public void singleTapGlassReachesJournal() {
        new Journal(app).prefs.edit().putInt("glassMl",240).commit();
        try (var a=Robolectric.buildActivity(MainActivity.class).setup()) {
            View root=a.get().getWindow().getDecorView();
            AndroidFlowTest.find(root,"＋ 240 ml").performClick();
            assertEquals(240,log.total(LocalDate.now()).ml);
            ((View)AndroidFlowTest.find(root,"Journal").getParent()).performClick();
            assertNotNull(AndroidFlowTest.find(root,"Water · 240 ml"));
        }
    }
    @Test public void quickActionsHaveRoomForATap() {
        new Journal(app).prefs.edit().remove("glassMl").remove("bottleMl").commit();
        try (var a=Robolectric.buildActivity(MainActivity.class).setup()) {
            View content=a.get().findViewById(android.R.id.content);
            verifyButtons(content,"＋ Meal","＋ 250 ml");
            a.get().showIntake(LocalDate.now());
            verifyButtons(content,"Glass\n+250 ml","Bottle\n+500 ml","Custom");
        }
    }
    private static void verifyButtons(View root,String... titles) {
        float scale=root.getResources().getDisplayMetrics().density;
        int width=Math.round(360*scale), height=Math.round(760*scale);
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
        for (String title:titles) {
            View button=AndroidFlowTest.find(root,title);
            assertNotNull(title,button);
            assertTrue(title,button.isEnabled() && button.isClickable());
            assertTrue(title,button.getWidth()>=48*scale && button.getHeight()>=48*scale);
            assertTrue(title,((View)button.getParent()).getHeight()>=button.getHeight());
        }
    }
    @Test public void cameraCancelClearsOnlyItsTemporaryPhoto() throws Exception {
        LocalDate today=LocalDate.now();
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.CAMERA);
        try (var a=Robolectric.buildActivity(MealActivity.class,MealActivity.open(app,today,null)).setup()) {
            View root=a.get().getWindow().getDecorView();
            AndroidFlowTest.find(root,"Take photo").performClick();
            android.content.Intent camera=Shadows.shadowOf(a.get()).getNextStartedActivity();
            assertEquals(android.provider.MediaStore.ACTION_IMAGE_CAPTURE,camera.getAction());
            android.net.Uri uri=camera.getClipData().getItemAt(0).getUri();
            assertEquals("content",uri.getScheme());
            assertEquals(PhotoProvider.AUTHORITY,uri.getAuthority());
            assertTrue(PhotoProvider.file(app,uri).isFile());
            a.get().onActivityResult(41,Activity.RESULT_CANCELED,null);
            assertFalse(PhotoProvider.file(app,uri).exists());
            assertFalse(AndroidFlowTest.find(root,"Save meal").isEnabled());
            assertTrue(log.entries(today).isEmpty());
        }
    }
    @Test(expected=IllegalArgumentException.class) public void photoUriCannotNameAnUnrelatedFile() {
        PhotoProvider.file(app,android.net.Uri.parse("content://in.daymove.app.meals/../intake.db"));
    }
    @Test public void pickerRequiresExplicitConfirmation() {
        try (var a=Robolectric.buildActivity(MainActivity.class).setup()) {
            List<Foods.Portion> chosen=new ArrayList<>();
            new FoodPicker(new Ui(a.get()),chosen::add).search(catalog,"Idli");
            AlertDialog picker=ShadowAlertDialog.getLatestAlertDialog();
            ListView list=findView(picker.getWindow().getDecorView(),ListView.class);
            list.performItemClick(null,0,0);
            AlertDialog portion=ShadowAlertDialog.getLatestAlertDialog();
            EditText amount=findView(portion.getWindow().getDecorView(),EditText.class);
            amount.setText("0");
            assertFalse(portion.getButton(-1).isEnabled());
            amount.setText("2");
            assertTrue(chosen.isEmpty());
            portion.getButton(-1).performClick();
            assertEquals(1,chosen.size());
            assertEquals(68.94,chosen.get(0).kcal(),.01);
        }
    }
    @Test(expected=IllegalArgumentException.class) public void badWeightsAreRejected() {
        new Foods.Portion(catalog.search("idli").get(0),Double.NaN);
    }
    private static <T> T findView(View v,Class<T> cls) {
        if (cls.isInstance(v)) return cls.cast(v);
        if (v instanceof android.view.ViewGroup group) for (int i=0;i<group.getChildCount();i++) {
            T item=findView(group.getChildAt(i),cls);
            if (item!=null) return item;
        }
        return null;
    }
}
