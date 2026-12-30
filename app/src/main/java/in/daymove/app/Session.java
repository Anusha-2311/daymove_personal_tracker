package in.daymove.app;

import java.time.LocalDate;
import java.util.List;

final class Session {
    static final int READY = 0, ACTIVE = 1, REST = 2, FINISHED = 3;
    final LocalDate date;
    final int day, pushTarget, plankTarget, restSeconds;
    final List<Plan.Stage> stages;
    final int[] done;
    final int[] reps;
    final long[] time;
    final float weight;
    int index, phase = READY, count, cameraReps;
    long elapsed;
    boolean paused;
    private int generation;

    Session(LocalDate date, int pushTarget, int plankTarget, int restSeconds, float weight) {
        this.date = date;
        day = Plan.day(date);
        this.pushTarget = pushTarget;
        this.plankTarget = plankTarget;
        this.restSeconds = restSeconds;
        this.weight = weight;
        stages = Plan.stages(day, pushTarget, plankTarget);
        done = new int[stages.size()];
        reps = new int[stages.size()];
        time = new long[stages.size()];
    }

    int generation() { return generation; }
    boolean ended() { return phase == FINISHED; }
    Plan.Stage current() { return stages.get(index); }
    int duration() {
        if (phase == READY) return 5;
        if (phase == REST) {
            if (current().side == 1 || day == 6) return 5;
            return restSeconds;
        }
        return current().exercise.timed ? current().target : 0;
    }
    int remaining() { return Math.max(0, duration() - (int)(elapsed / 1000)); }
    void tick(long delta) {
        if (paused || ended() || delta <= 0) return;
        int seconds = duration();
        if (seconds > 0) delta = Math.min(delta, seconds*1000L-elapsed);
        elapsed += delta;
        if (phase == ACTIVE) time[index] += delta;
        if (seconds > 0 && remaining() == 0) {
            if (phase == ACTIVE) complete(true);
            else begin();
        }
    }
    void begin() {
        if (ended() || phase == ACTIVE) return;
        phase = ACTIVE;
        elapsed = 0;
        generation++;
    }
    void adjust(int amount, boolean fromCamera) {
        if (ended() || phase != ACTIVE || paused || current().exercise.timed) return;
        int before = count;
        count = Math.min(current().target,Math.max(0,count+amount));
        if (fromCamera) cameraReps += count - before;
        if (count==current().target) complete(true);
    }
    void complete(boolean hit) {
        if (ended()) return;
        done[index] = hit ? 1 : -1;
        if (!current().exercise.timed) reps[index] = hit ? current().target : count;
        index++;
        count = 0;
        elapsed = 0;
        phase = index == stages.size() ? FINISHED : REST;
        generation++;
    }
    long activeMillis() {
        long total=0;
        for (long value:time) total+=value;
        return total;
    }
    // Estimate active energy above resting expenditure. Timers exclude pauses and breaks.
    double activeKcal() {
        double kcal = 0;
        for (int i=0; i<time.length; i++)
            kcal += (stages.get(i).exercise.met-1) * weight * time[i] / 3600000.0;
        return kcal;
    }
    int completed() {
        int total=0;
        for (int value:done) if (value == 1) total++;
        return total;
    }
    int moveParts(int move,boolean completedOnly) {
        int total=0;
        for (int i=0;i<stages.size();i++)
            if (stages.get(i).move == move && (!completedOnly || done[i] == 1)) total++;
        return total;
    }
    int completedMoves() {
        int total=0;
        for (int i=0;i<8;i++) if (moveParts(i,true)==moveParts(i,false)) total++;
        return total;
    }
    int totalReps() {
        int total=count;
        for (int value:reps) total+=value;
        return total;
    }
}
