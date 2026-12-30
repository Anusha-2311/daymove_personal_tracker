package in.daymove.app;

import static org.junit.Assert.*;
import java.time.LocalDate;
import java.util.List;
import org.junit.Test;

public class PlanTest {
    private final LocalDate monday=LocalDate.of(2027,1,4);

    @Test public void weeklyTargetsMatchThePosters() {
        String[] targets={
            "15,10–15,12 per leg,40s,20,30–45s,20,20",
            "15,12 per leg,15 per leg,12 per leg,20,30s per side,20,15",
            "10–15,15,15,20,30s,10,15,45s",
            "60s,45s,20,12 per leg,10,10,20,30–45s",
            "20,12 per leg,20,25,40s,20,20,30s per side",
            "10,45s,60s,60s,12,10,20,60s",
            "30s,30s,30s,30s per leg,30s per leg,30s per side,60s,300s"
        };
        for (int day=0;day<7;day++) {
            StringBuilder result=new StringBuilder();
            assertEquals(8,Plan.DAYS[day].length);
            for (Plan.Move e:Plan.DAYS[day]) {
                if (result.length()>0) result.append(",");
                result.append(e.low);
                if (e.low!=e.high) result.append("–").append(e.high);
                if (e.timed) result.append("s");
                result.append(e.unit.label);
            }
            assertEquals(targets[day],result.toString());
            assertEquals(day,Plan.day(monday.plusDays(7+day)));
        }
    }
    @Test public void sevenWholeSessionsCanFinish() {
        int[] total={24,36,24,24,30,24,11};
        for (int day=0;day<7;day++) {
            Session session=new Session(monday.plusDays(day),10,30,30,60);
            assertEquals(total[day],session.stages.size());
            while (!session.ended()) {
                session.tick(31000);
                assertEquals(Session.ACTIVE,session.phase);
                Plan.Stage step=session.current();
                if (step.exercise.timed) session.tick(step.target*1000L);
                else for (int n=0;n<step.target;n++) { session.tick(900);session.adjust(1,false); }
            }
            assertEquals(8,session.completedMoves());
            assertEquals(total[day],session.completed());
            assertTrue(session.activeKcal()>0);
            if (day==6) assertEquals(630000,session.activeMillis());
        }
    }
    @Test public void leftRightAndAlternating() {
        List<Plan.Stage> tuesday=Plan.stages(1,10,30);
        assertEquals(12,tuesday.get(3).target);
        assertEquals(0,tuesday.get(3).side);
        assertEquals(1,tuesday.get(4).side);
        assertEquals(2,tuesday.get(5).set);
        List<Plan.Stage> monday=Plan.stages(0,15,45);
        assertEquals(24,monday.get(6).target);
        assertEquals(15,monday.get(3).target);
        assertEquals(45,monday.get(15).target);
        assertEquals(10,Plan.stages(3,15,45).get(12).target);
    }
    @Test public void saturdayPlaysThreeRounds() {
        List<Plan.Stage> stages=Plan.stages(5,10,30);
        for (int i=0;i<24;i++) {
            assertEquals(i%8,stages.get(i).move);
            assertEquals(1+i/8,stages.get(i).set);
        }
    }
    @Test public void trackingCoverage() {
        int timers=0, camera=0, manual=0;
        for (Plan.Move[] day:Plan.DAYS) for (Plan.Move move:day) {
            if (move.timed) timers++;
            else if (move.motion==Plan.Motion.MANUAL) manual++;
            else camera++;
        }
        assertEquals(22,timers);
        assertEquals(30,camera);
        assertEquals(4,manual);
    }
    @Test public void pauseRestAndSkipDoNotFabricateWork() {
        Session s=new Session(monday,10,30,30,60);
        s.begin();
        s.tick(3000);
        s.adjust(1,true);
        s.paused=true;
        s.tick(30_000);
        s.adjust(1,true);
        assertEquals(1,s.count);
        s.paused=false;
        s.complete(false);
        assertEquals(0,s.completed());
        s.tick(30_000);
        assertEquals(3000,s.activeMillis());
        assertEquals(1,s.totalReps());
        assertEquals(0.14,s.activeKcal(),.00001);
    }
    @Test public void stepOffsetsHandleResetMidnightAndManualTotals() {
        assertEquals(0,StepLedger.advance(0,-1,50840,false));
        assertEquals(10007,StepLedger.advance(9997,50840,50850,true));
        assertEquals(35,StepLedger.advance(35,45000,88,false));
        assertEquals(0,StepLedger.advance(0,10000,10001,false));
        assertEquals(790,StepLedger.advance(790,99,0,true));
        assertEquals(10000,Plan.GOAL);
    }
    @Test public void cameraNeedsCompleteCyclesAndRejectsWeakFrames() {
        RepCounter counter=new RepCounter(Plan.Motion.SQUAT);
        float[][] pose=new float[17][3];
        pose[11]=new float[]{.2f,.5f,.9f};
        pose[13]=new float[]{.4f,.5f,.9f};
        pose[15]=new float[]{.6f,.5f,.9f};
        assertFalse(counter.accept(pose,1000));
        assertFalse(counter.accept(pose,1100));
        pose[15]=new float[]{.4f,.7f,.9f};
        assertFalse(counter.accept(pose,1400));
        assertFalse(counter.accept(pose,1500));
        pose[15]=new float[]{.6f,.5f,.9f};
        assertFalse(counter.accept(pose,1900));
        assertTrue(counter.accept(pose,2000));
        assertFalse(counter.accept(pose,2300));
        pose[15]=new float[]{.4f,.7f,.05f};
        for (int t=2500;t<4500;t+=80) assertFalse(counter.accept(pose,t));
        pose[15]=new float[]{.6f,.5f,.9f};
        assertFalse(counter.accept(pose,4600));
        assertFalse(counter.accept(pose,4700));
    }
}
