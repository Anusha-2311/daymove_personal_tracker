package in.daymove.app;

import android.app.Application;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.time.LocalDate;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk=34,qualifiers="w390dp-h850dp-xxhdpi")
public class AndroidFlowTest {
    private Journal journal;
    @Before public void configure() {
        Application app=RuntimeEnvironment.getApplication();
        journal=new Journal(app);
        journal.prefs.edit().clear().putBoolean("voice",false).putBoolean("camera",false).commit();
    }
    @Test public void homeUsesTodaysRoutineAndIncludesSteps() {
        try (var controller=Robolectric.buildActivity(MainActivity.class).setup()) {
            View root=controller.get().getWindow().getDecorView();
            assertNotNull(find(root,"Start workout"));
            assertNotNull(find(root,Plan.FOCUS[Plan.day(LocalDate.now())]));
            assertNotNull(find(root,"0 / 10,000"));
            for (Plan.Move move:Plan.DAYS[Plan.day(LocalDate.now())]) assertNotNull(find(root,move.name));
        }
    }
    @Test public void olderNavigationStateReturnsToTodayAndKeepsFourDestinations() {
        journal.enterTotal(LocalDate.now(),6314);
        android.os.Bundle old=new android.os.Bundle();
        old.putInt("tab",4);
        old.putString("viewed",LocalDate.now().minusDays(2).toString());
        try (var controller=Robolectric.buildActivity(MainActivity.class).create(old).start().resume().visible()) {
            View root=controller.get().getWindow().getDecorView();
            assertNotNull(find(root,"6,314 / 10,000"));
            assertNotNull(find(root,"Start workout"));
            String[] pages={"Today","Food","Journal","Settings"};
            ViewGroup screen=controller.get().findViewById(android.R.id.content);
            for (int i=0;i<pages.length;i++) {
                ViewGroup bar=navigation(screen);
                assertEquals(pages.length,bar.getChildCount());
                View tab=bar.getChildAt(i);
                assertNotNull(find(tab,pages[i]));
                assertTrue(tab.performClick());
                assertTrue(navigation(screen).getChildAt(i).isSelected());
            }
        }
    }
    private static ViewGroup navigation(ViewGroup screen) {
        ViewGroup layout=(ViewGroup)screen.getChildAt(0);
        return (ViewGroup)layout.getChildAt(layout.getChildCount()-1);
    }
    @Test public void sessionSnapshotRestoresProgressAndExcludesOtherDates() {
        LocalDate day=LocalDate.of(2027,1,5);
        Session s=journal.create(day);
        s.begin();s.tick(1540);s.adjust(1,true);
        journal.save(s);
        Session loaded=journal.load(day);
        assertEquals(1,loaded.count);
        assertEquals(1,loaded.cameraReps);
        assertEquals(1540,loaded.activeMillis());
        assertNull(journal.load(day.plusDays(7)));
        journal.sensor(day,900,1);
        journal.sensor(day,927,1);
        journal.enterTotal(day,8100);
        journal.sensor(day,958,1);
        journal.sensor(day.plusDays(1),1000,1);
        assertEquals(8131,journal.steps(day));
        assertEquals(0,journal.steps(day.plusDays(1)));
    }
    @Test public void workoutCanPauseResumeAndRelaunch() {
        try (var controller=Robolectric.buildActivity(WorkoutActivity.class).setup()) {
            View root=controller.get().getWindow().getDecorView();
            find(root,"Start now").performClick();
            find(root,"Pause").performClick();
            assertNotNull(find(root,"PAUSED"));
            find(root,"Resume").performClick();
            assertNotNull(find(root,"EXERCISE 1 / 8"));
        }
        try (var controller=Robolectric.buildActivity(WorkoutActivity.class).setup()) {
            assertNotNull(find(controller.get().getWindow().getDecorView(),"EXERCISE 1 / 8"));
        }
    }
    @Test public void illustrationsAndDaySwitcherUseOriginalPlan() {
        try (var controller=Robolectric.buildActivity(MainActivity.class).setup()) {
            View root=controller.get().getWindow().getDecorView();
            String[] tabs={"Mon","Tue","Wed","Thu","Fri","Sat","Sun"};
            for (int day=0;day<7;day++) {
                ((View)find(root,tabs[day]).getParent()).performClick();
                for (Plan.Move move:Plan.DAYS[day]) {
                    assertNotNull(find(root,move.name));
                    assertNotNull(find(root,move.description(day)));
                }
            }
        }
    }
    @Test public void dailyTotalUpdatesTheVisibleGoal() {
        journal.enterTotal(LocalDate.now(),10025);
        try (var controller=Robolectric.buildActivity(MainActivity.class).setup()) {
            View root=controller.get().getWindow().getDecorView();
            assertNotNull(find(root,"10,025 / 10,000"));
            assertNotNull(find(root,"Goal reached"));
            ((View)find(root,"Journal").getParent()).performClick();
            assertNotNull(find(root,"10,025 / 10,000 steps"));
        }
    }
    static View find(View view,String title) {
        if (view instanceof TextView && title.contentEquals(((TextView)view).getText())) return view;
        if (view instanceof ViewGroup group)
            for (int i=0;i<group.getChildCount();i++) {
                View found=find(group.getChildAt(i),title);
                if (found!=null) return found;
            }
        return null;
    }
}
