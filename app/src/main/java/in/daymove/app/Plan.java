package in.daymove.app;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

final class Plan {
    static final int GOAL = 10_000;
    static final String[] FOCUS = {"Full body + abs", "Legs, glutes + abs", "Arms, chest & core",
            "Cardio + full body", "Legs, glutes + abs", "HIIT circuit", "Stretching & recovery"};

    enum Unit {
        REPS("", false), LEG(" per leg", true), SIDE(" per side", true),
        ALTERNATING(" per leg", false), TOTAL("", false);
        final String label;
        final boolean split;
        Unit(String label, boolean split) { this.label = label; this.split = split; }
    }
    enum Motion {
        MANUAL, SQUAT, LUNGE, PRESS, DIP, HINGE, SIDE_RAISE, BRIDGE, LEG_RAISE, CRUNCH, BURPEE, BICYCLE
    }
    static final class Move {
        final String name;
        final int low, high;
        final boolean timed;
        final Unit unit;
        final Motion motion;
        final double met;
        Move(String name, int low, int high, boolean timed, Unit unit, Motion motion, double met) {
            this.name = name;
            this.low = low;
            this.high = high;
            this.timed = timed;
            this.unit = unit;
            this.motion = motion;
            this.met = met;
        }
        String description(int day) {
            String sets = day == 6 ? "" : "3 × ";
            String value = low == high ? Integer.toString(low) : low + "–" + high;
            if (timed && low == high && low % 60 == 0)
                return sets + (low/60) + " min" + unit.label;
            String suffix = timed ? " sec" : " reps";
            return sets + value + suffix + unit.label;
        }
    }

    private static Move reps(String name, int n, Motion motion, double met) {
        return new Move(name,n,n,false,Unit.REPS,motion,met);
    }
    private static Move leg(String name,int n,Motion motion) {
        return new Move(name,n,n,false,Unit.LEG,motion,3.8);
    }
    private static Move time(String name,int n,Unit unit,double met) {
        return new Move(name,n,n,true,unit,Motion.MANUAL,met);
    }
    private static Move stretch(String name,Unit unit) { return time(name,30,unit,2.3); }

    private static final Move PUSH = new Move("Push-up",10,15,false,Unit.REPS,Motion.PRESS,3.8);
    private static final Move LUNGE = new Move("Alternating lunge",12,12,false,Unit.ALTERNATING,Motion.LUNGE,3.8);
    private static final Move PLANK = new Move("Plank",30,45,true,Unit.TOTAL,Motion.MANUAL,2.8);
    private static final Move BRIDGE = reps("Glute bridge",20,Motion.BRIDGE,3.0);
    private static final Move BIKE = reps("Bicycle crunch",20,Motion.BICYCLE,3.8);
    private static final Move SIDE_PLANK = time("Side plank",30,Unit.SIDE,2.8);
    private static final Move BURPEE = reps("Burpee",10,Motion.BURPEE,7.5);
    private static final Move JACKS = time("Jumping jacks",45,Unit.TOTAL,7.5);
    private static final Move RUN = time("Running in place",60,Unit.TOTAL,7.5);
    private static final Move TEN_PUSH = reps("Push-up",10,Motion.PRESS,3.8);

    // Monday first. Each row follows the corresponding reference image, top to bottom.
    static final Move[][] DAYS = {
        {
            reps("Squat",15,Motion.SQUAT,3.8), PUSH, LUNGE, time("Jumping jacks",40,Unit.TOTAL,7.5),
            BRIDGE, PLANK, reps("Standard crunch",20,Motion.CRUNCH,2.8), BIKE
        }, {
            reps("Sumo squat",15,Motion.SQUAT,3.8), leg("Single-leg deadlift",12,Motion.HINGE),
            leg("Side leg raise",15,Motion.SIDE_RAISE), leg("Single-leg glute bridge",12,Motion.BRIDGE),
            reps("Calf raise",20,Motion.MANUAL,3.0), SIDE_PLANK, BIKE, reps("Leg raise",15,Motion.LEG_RAISE,2.8)
        }, {
            PUSH, reps("Bench tricep dip",15,Motion.DIP,3.8), reps("Superman",15,Motion.MANUAL,2.8),
            reps("Plank shoulder tap",20,Motion.MANUAL,3.8), time("Mountain climber",30,Unit.TOTAL,7.5),
            BURPEE, reps("Rowing crunch",15,Motion.CRUNCH,3.8), time("Front plank",45,Unit.TOTAL,2.8)
        }, {
            RUN, JACKS, reps("Squat",20,Motion.SQUAT,3.8), LUNGE, TEN_PUSH, BURPEE, BIKE, PLANK
        }, {
            reps("Sumo squat",20,Motion.SQUAT,3.8), leg("Reverse lunge",12,Motion.LUNGE),
            BRIDGE, reps("Calf raise",25,Motion.MANUAL,3.0), time("Wall sit",40,Unit.TOTAL,3.8),
            reps("Lower ab raise",20,Motion.LEG_RAISE,2.8), reps("Oblique crunch",20,Motion.CRUNCH,2.8), SIDE_PLANK
        }, {
            BURPEE, JACKS, RUN, time("High knees",60,Unit.TOTAL,7.5),
            reps("Jump squat",12,Motion.SQUAT,7.5), TEN_PUSH, BIKE, time("Plank",60,Unit.TOTAL,2.8)
        }, {
            stretch("Neck stretch",Unit.TOTAL), stretch("Shoulder stretch",Unit.TOTAL),
            stretch("Back stretch",Unit.TOTAL), stretch("Quad stretch",Unit.LEG),
            stretch("Hamstring stretch",Unit.LEG), stretch("Glute stretch",Unit.SIDE),
            time("Child’s pose",60,Unit.TOTAL,2.3), time("Deep breathing",300,Unit.TOTAL,1.3)
        }
    };
    static int day(LocalDate date) { return date.getDayOfWeek().getValue()-1; }

    static final class Stage {
        final int move, set, side, target;
        final Move exercise;
        Stage(int day, int move, int set, int side, int pushTarget, int plankTarget) {
            this.move = move;
            this.set = set;
            this.side = side;
            exercise = DAYS[day][move];
            int count = exercise.low;
            if (exercise == PUSH) count = Math.max(10, Math.min(15,pushTarget));
            if (exercise == PLANK) count = Math.max(30, Math.min(45,plankTarget));
            target = exercise.unit == Unit.ALTERNATING ? 2*count : count;
        }
        String cue(int day) {
            String part = day == 5 ? "Round " : "Set ";
            String cue = day == 6 ? "Stretch " + (move+1) + " of 8" : part + set + " of 3";
            if (exercise.unit.split) cue += side == 0 ? " · Left" : " · Right";
            if (exercise.unit == Unit.ALTERNATING) cue += " · Alternate legs";
            return cue;
        }
    }

    static List<Stage> stages(int day, int pushTarget, int plankTarget) {
        List<Stage> result = new ArrayList<>();
        int rounds = day == 5 ? 3 : 1;
        int sets = day < 5 ? 3 : 1;
        for (int round=1; round<=rounds; round++) {
            for (int index=0; index<DAYS[day].length; index++) {
                Move move = DAYS[day][index];
                for (int set=1; set<=sets; set++) {
                    int sides = move.unit.split ? 2 : 1;
                    for (int side=0; side<sides; side++)
                        result.add(new Stage(day,index,day==5?round:set,side,pushTarget,plankTarget));
                }
            }
        }
        return result;
    }
}
