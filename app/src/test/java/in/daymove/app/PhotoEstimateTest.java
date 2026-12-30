package in.daymove.app;

import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import static in.daymove.app.AndroidFlowTest.find;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=34,qualifiers="w360dp-h750dp-xhdpi")
public class PhotoEstimateTest {
    private Context app;
    private Foods catalog;
    private IntakeLog log;
    private final LocalDate day=LocalDate.now();
    @Before public void setup() throws Exception {
        app=RuntimeEnvironment.getApplication();
        catalog=Foods.catalog(app.getAssets());
        log=IntakeLog.get(app);
        log.getWritableDatabase().delete("intake",null,null);
    }
    private MealPhoto.Result dish(String label,int first,int second) {
        return MealPhoto.combine(new MealPhoto.Scores(Arrays.asList("background",label,"Idli"),
                new byte[]{0,(byte)first,(byte)second}),null,catalog);
    }
    @Test public void matchesUseCatalogWeightsAndNeverAddRunnerUp() {
        MealPhoto.Result rice=dish("White rice",153,45);
        assertEquals(2,rice.names.size());
        assertEquals("168878",rice.portion.food.id);
        assertEquals(205.4,rice.portion.kcal(),.0001);
        assertEquals(4.2502,rice.portion.protein(),.0001);
        assertEquals("ASC376",dish("Neapolitan pizza",170,15).portion.food.id);
        assertEquals("BFP039",dish("Upma",160,0).portion.food.id);
        assertEquals("ASC215",dish("Palak paneer",136,0).portion.food.id);
        assertEquals(100,dish("Hummus",155,6).portion.grams,0);
    }
    @Test public void ambiguousAndUnsupportedPredictionsNeverMakeUpNutrition() {
        assertNull(dish("Sambar",37,19).portion);
        assertNull(dish("Sambar",102,99).portion);
        assertNull(dish("unlisted plate",190,40).portion);
        assertNull(dish("/g/xyz",234,10).portion);
        assertNull(catalog.estimate("potato"));
    }
    private List<String> lines(String file) throws IOException {
        List<String> rows=new ArrayList<>();
        try (BufferedReader r=new BufferedReader(new InputStreamReader(app.getAssets().open(file),"UTF-8"))) {
            for (String s;(s=r.readLine())!=null;) rows.add(s);
        }
        return rows;
    }
    @Test public void allAliasesAndSecondaryModelTensorLabelsAreAligned() throws Exception {
        Set<String> unique=new HashSet<>();
        for (String row:lines("photo-matches.txt")) {
            String[] fields=row.split("\\|");
            for (int i=1;i<fields.length;i++) {
                assertTrue(unique.add(Foods.normalize(fields[i])));
                assertEquals(fields[0],catalog.estimate(fields[i]).food.id);
            }
        }
        List<String> labels=lines("produce-labels.txt");
        assertEquals(1000,labels.size());
        byte[] a=new byte[1000];
        a[labels.indexOf("banana")]=(byte)247;
        MealPhoto.Result banana=MealPhoto.combine(null,new MealPhoto.Scores(labels,a),catalog);
        assertEquals(118,banana.portion.grams,0);
        assertEquals("173944",banana.portion.food.id);
        Arrays.fill(a,(byte)0);
        a[0]=(byte)240;
        MealPhoto.Scores meal=new MealPhoto.Scores(Arrays.asList("background","Idli"),new byte[]{0,(byte)160});
        assertNull(MealPhoto.combine(meal,new MealPhoto.Scores(labels,a),catalog).portion);
    }
    @Test public void swappingPhotoReplacesOnlyUnconfirmedPortion() {
        try (var screen=Robolectric.buildActivity(MealActivity.class,MealActivity.open(app,day,null)).setup()) {
            MealActivity m=screen.get();
            View root=m.getWindow().getDecorView();
            m.applyAnalysis(dish("Upma",167,10),"");
            m.applyAnalysis(dish("White rice",147,10),"");
            assertNotNull(find(root,"205 kcal  ·  4.3 g protein"));
            assertNull(find(root,"Semolina upma (Suji/Rava upma)"));
            assertEquals(0,log.total(day).meals);
            find(root,"Save meal").performClick();
            assertEquals(1,log.total(day).meals);
            assertEquals(205.4,log.total(day).kcal,.001);
        }
        String id=log.entries(day).get(0).id;
        try (var screen=Robolectric.buildActivity(MealActivity.class,MealActivity.open(app,day,id)).setup()) {
            screen.get().applyAnalysis(dish("Upma",170,0),"");
            View root=screen.get().getWindow().getDecorView();
            find(root,"Save changes").performClick();
            assertEquals(1,log.total(day).meals);
            assertEquals(205.4,log.total(day).kcal,.001);
        }
    }
    private static EditText field(View v) {
        if (v instanceof EditText editor) return editor;
        if (v instanceof ViewGroup group) for (int i=0;i<group.getChildCount();i++) {
            EditText item=field(group.getChildAt(i));
            if (item!=null) return item;
        }
        return null;
    }
    @Test public void correctionRecalculatesBothValuesAndPersistsAcrossPhotoChange() {
        try (var screen=Robolectric.buildActivity(MealActivity.class,MealActivity.open(app,day,null)).setup()) {
            MealActivity m=screen.get();
            View root=m.getWindow().getDecorView();
            m.applyAnalysis(dish("Idli",195,0),"");
            find(root,"Edit portion").performClick();
            AlertDialog amount=ShadowAlertDialog.getLatestAlertDialog();
            EditText input=field(amount.getWindow().getDecorView());
            assertEquals("1",input.getText().toString());
            input.setText("2");
            amount.getButton(-1).performClick();
            m.applyAnalysis(dish("White rice",206,0),"");
            find(root,"Save meal").performClick();
            assertEquals(68.94,log.total(day).kcal,.01);
            assertEquals(2.324,log.total(day).protein,.002);
        }
    }
    @Test public void samePhotoReusesLastConfirmedPortionButNeverBorrowsMixedPlate() {
        byte[] photo={1,4,6,2};
        Foods.Portion changed=new Foods.Portion(catalog.estimate("Idli").food,90);
        log.saveMeal("prior",day,"Idli",Collections.singletonList(changed),photo,false);
        assertNull(log.previousPortion(photo,"prior"));
        assertNull(log.previousPortion(new byte[]{1,4,5,2},"fresh"));
        assertEquals(90,log.previousPortion(photo,"fresh").grams,.001);
        log.saveMeal("prior",day,"Mixed",Arrays.asList(changed,catalog.estimate("Sambar")),photo,true);
        assertNull(log.previousPortion(photo,"fresh"));
        log.delete("prior");
        assertNull(log.previousPortion(photo,"fresh"));
    }
    @Test public void commonFoodButtonsHaveUsableReferencePortions() {
        String[] names={"Rice","Idli","Dosa","Chapati","Sambar","Curd","Boiled egg","Banana"};
        for (String name:names) {
            Foods.Portion p=catalog.estimate(name);
            assertTrue(name,p.kcal()>0 && p.protein()>0 && p.food.grams>0);
        }
    }
    @Test public void unknownPhotoClearsStaleEstimateAndCannotSaveEmptyMeal() {
        try (var screen=Robolectric.buildActivity(MealActivity.class,MealActivity.open(app,day,null)).setup()) {
            MealActivity m=screen.get();
            View root=m.getWindow().getDecorView();
            m.applyAnalysis(dish("Chicken curry",195,0),"");
            assertTrue(find(root,"Save meal").isEnabled());
            m.applyAnalysis(new MealPhoto.Result(),"");
            assertFalse(find(root,"Save meal").isEnabled());
            assertNull(find(root,"Edit portion"));
            assertEquals(0,log.total(day).meals);
        }
    }
}
