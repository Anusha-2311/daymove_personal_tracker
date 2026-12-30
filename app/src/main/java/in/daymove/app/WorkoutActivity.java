package in.daymove.app;

import static in.daymove.app.Ui.*;
import android.Manifest;
import android.app.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import java.time.LocalDate;
import java.util.Locale;

public final class WorkoutActivity extends Activity implements WorkoutCamera.Events {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Ui ui;
    private PlanArt art;
    private Journal journal;
    private Session state;
    private TextView phase,exercise,cue,number,goal,feedback,stats,next,primary,pause,skip;
    private LinearLayout corrections;
    private FrameLayout preview, illustration;
    private ProgressBar progress;
    private WorkoutCamera camera;
    private TextureView texture;
    private TextToSpeech speech;
    private boolean speaking,visible;
    private String cameraError;
    private long lastTick,lastSave;
    private int lastDisplayed=-1;
    private int token;
    private boolean canUseCamera;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ui=new Ui(this);
        art=new PlanArt(this);
        journal=new Journal(this);
        LocalDate date=saved==null ? LocalDate.now() : LocalDate.parse(saved.getString("date"));
        state=journal.load(date);
        if (state==null) {
            state=journal.create(date);
            journal.save(state);
        }
        if (state.ended()) { finish(); return; }
        state.paused=saved!=null;
        canUseCamera=journal.prefs.getBoolean("camera",true)
                && checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;
        layout();
        if (journal.prefs.getBoolean("voice",true)) {
            speech=new TextToSpeech(this,status->{
                if (speech!=null && status==TextToSpeech.SUCCESS) {
                    speaking=speech.setLanguage(Locale.US)>=0;
                    if (speaking && visible && state.phase==Session.READY) announce();
                }
            });
        }
    }

    @Override protected void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putString("date",state.date.toString());
    }

    private TextView center(int size,int tint,boolean bold) {
        TextView label=ui.text("",size,tint,bold);
        label.setGravity(Gravity.CENTER);
        return label;
    }
    private void layout() {
        LinearLayout root=ui.root();
        ScrollView scroller=new ScrollView(this);
        scroller.setVerticalScrollBarEnabled(false);
        LinearLayout body=ui.column();
        ui.pad(body,18,10,18,12);
        scroller.addView(body);
        ui.put(root,scroller,FILL,0,1);
        LinearLayout header=ui.row();
        TextView leave=ui.text("‹  Save & exit",15,PURPLE,true);
        ui.pad(leave,0,10,8,10);
        leave.setOnClickListener(v->finish());
        ui.put(header,leave,0,WRAP,1);
        stats=ui.text("",13,MUTED,true);
        ui.put(header,stats,WRAP,WRAP,0);
        ui.add(body,header);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setMax(state.stages.size());
        ui.put(body,progress,FILL,10,0);
        ui.gap(body,9);
        phase=center(13,PURPLE,true);
        phase.setLetterSpacing(.09f);
        ui.add(body,phase);
        exercise=center(26,INK,true);
        cue=center(15,MUTED,false);
        ui.gap(body,3);
        ui.add(body,exercise);
        ui.add(body,cue);
        ui.gap(body,13);

        int screen=getResources().getConfiguration().screenHeightDp;
        int width=getResources().getConfiguration().screenWidthDp;
        int h=Math.min(Math.min(300,Math.max(150,screen-486)),Math.max(140,(width-50)*16/21));
        LinearLayout images=ui.row();
        preview=new FrameLayout(this);
        preview.setBackground(ui.box(INK,20));
        preview.setClipToOutline(true);
        if (canUseCamera) {
            texture=new TextureView(this);
            preview.addView(texture,new FrameLayout.LayoutParams(FILL,FILL));
            ui.put(images,preview,h*3/4,h,0);
            ui.space(images,12);
        }
        illustration=new FrameLayout(this);
        illustration.setBackground(ui.box(art.background(state.day),20));
        illustration.setClipToOutline(true);
        ui.put(images,illustration,0,h,1);
        ui.add(body,images);
        ui.gap(body,8);
        feedback=center(13,MUTED,false);
        ui.add(body,feedback);
        ui.gap(body,6);
        number=center(54,INK,true);
        number.setLetterSpacing(-.045f);
        goal=center(15,PURPLE,true);
        ui.add(body,number);
        ui.add(body,goal);
        ui.gap(body,12);
        next=center(14,MUTED,false);
        ui.add(body,next);

        LinearLayout actions=ui.column();
        ui.pad(actions,18,5,18,8);
        corrections=ui.row();
        ui.put(corrections,ui.button("−1 rep",false,()->adjust(-1,false)),0,WRAP,1);
        ui.space(corrections,10);
        ui.put(corrections,ui.button("+1 rep",false,()->adjust(1,false)),0,WRAP,1);
        ui.add(actions,corrections);
        ui.gap(actions,8);
        LinearLayout controls=ui.row();
        pause=ui.button("Pause",false,this::togglePause);
        ui.put(controls,pause,0,WRAP,1);
        ui.space(controls,10);
        primary=ui.button("",true,this::confirm);
        ui.put(controls,primary,0,WRAP,1.6f);
        ui.add(actions,controls);
        skip=center(14,MUTED,true);
        skip.setText("Skip this set");
        skip.setMinHeight(ui.dp(43));
        skip.setOnClickListener(v->askSkip());
        ui.add(actions,skip);
        ui.add(root,actions);
        setContentView(root);
    }

    private void askSkip() {
        pauseSession();
        new AlertDialog.Builder(this).setTitle("Skip this part?")
                .setMessage(state.current().exercise.name+" · "+state.current().cue(state.day)
                        +" will be logged as skipped.")
                .setPositiveButton("Skip",(dialog,b)->{
                    state.complete(false);
                    state.paused=false;
                    if (!state.ended()) startCamera();
                    transition();
                }).setNegativeButton("Keep paused",null).show();
    }
    private void confirm() {
        if (state.ended() || state.paused) return;
        if (state.phase==Session.ACTIVE) {
            if (state.current().exercise.timed) return;
            state.complete(true);
        } else state.begin();
        transition();
    }
    private void adjust(int count,boolean auto) {
        int before=state.generation();
        state.adjust(count,auto);
        if (before!=state.generation()) transition();
        else {
            if (count!=0) journal.save(state);
            updateNumbers();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (state==null || state.ended()) return;
        visible=true;
        if (!state.paused) startCamera();
        transition();
        handler.post(tick);
    }
    @Override protected void onPause() {
        visible=false;
        handler.removeCallbacks(tick);
        if (state!=null && !state.ended()) pauseSession();
        super.onPause();
    }
    @Override protected void onDestroy() {
        if (speech!=null) { speech.stop(); speech.shutdown(); speech=null; }
        super.onDestroy();
    }
    private void startCamera() {
        if (!canUseCamera || camera!=null) return;
        cameraError=null;
        camera=new WorkoutCamera(this,texture,this);
    }
    private void stopCamera() {
        if (camera!=null) { camera.close(); camera=null; }
        token++;
    }
    private void pauseSession() {
        state.paused=true;
        if (speech!=null) speech.stop();
        stopCamera();
        transition();
    }
    private void togglePause() {
        if (state.paused) {
            state.paused=false;
            startCamera();
            transition();
        } else pauseSession();
    }

    private final Runnable tick=new Runnable() {
        @Override public void run() {
            if (!visible || state.ended()) return;
            long now=SystemClock.elapsedRealtime();
            int generation=state.generation();
            state.tick(now-lastTick);
            lastTick=now;
            if (state.generation()!=generation) transition();
            else if (!state.paused && lastDisplayed!=(int)(state.elapsed/1000)) updateNumbers();
            if (now-lastSave>=2500 && !state.paused) {
                journal.save(state);
                lastSave=now;
            }
            if (!state.ended()) handler.postDelayed(this,125);
        }
    };

    private void transition() {
        lastTick=SystemClock.elapsedRealtime();
        journal.save(state);
        if (state.ended()) { finishSummary(); return; }
        Plan.Stage step=state.current();
        boolean active=state.phase==Session.ACTIVE;
        boolean timed=step.exercise.timed;
        if (state.paused) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        token++;
        if (camera!=null) camera.track(active?step.exercise.motion:Plan.Motion.MANUAL,token);
        phase.setText(state.paused?"PAUSED":active?"EXERCISE "+(step.move+1)+" / 8":
                state.phase==Session.READY?"GET READY":step.side==1?"SWITCH SIDES":"REST · UP NEXT");
        exercise.setText(step.exercise.name);
        cue.setText(step.cue(state.day));
        progress.setProgress(state.index);
        illustration.removeAllViews();
        View picture=art.image(state.day,step.move);
        ui.pad(picture,8,9,8,9);
        illustration.addView(picture,new FrameLayout.LayoutParams(FILL,FILL));
        if (canUseCamera) preview.setVisibility(state.paused?View.INVISIBLE:View.VISIBLE);
        corrections.setVisibility(!state.paused && active && !timed ? View.VISIBLE:View.GONE);
        primary.setVisibility(state.paused || (active && timed)?View.GONE:View.VISIBLE);
        primary.setText(active?"Set done":state.phase==Session.READY?"Start now":"End rest");
        pause.setText(state.paused?"Resume":"Pause");
        skip.setText(step.exercise.unit.split?"Skip this side":state.day==6?"Skip this stretch":"Skip this set");
        skip.setVisibility(active && !state.paused?View.VISIBLE:View.GONE);
        updateFeedback(false);
        updateNumbers();
        if (!state.paused) announce();
    }
    private void updateNumbers() {
        if (state.ended()) return;
        lastDisplayed=(int)(state.elapsed/1000);
        Plan.Stage item=state.current();
        boolean active=state.phase==Session.ACTIVE;
        boolean counting=active && !item.exercise.timed;
        number.setText(counting ? state.count+" / "+item.target : clock(state.remaining()*1000L));
        if (active) {
            if (item.exercise.timed) goal.setText("Time left");
            else goal.setText(item.exercise.unit==Plan.Unit.ALTERNATING?"12 per leg · 24 total":"Repetitions");
        } else goal.setText(item.target+(item.exercise.timed?" seconds":" reps"));
        stats.setText(clock(state.activeMillis())+" active"+energy(state));
        if (state.index+1<state.stages.size()) {
            Plan.Stage upcoming=state.stages.get(state.index+1);
            next.setText("Next · "+upcoming.exercise.name+"  ·  "+upcoming.cue(state.day));
        } else next.setText("Last part of your workout");
    }
    private void updateFeedback(boolean tracking) {
        Plan.Move move=state.current().exercise;
        if (state.paused) feedback.setText("Progress saved");
        else if (cameraError!=null) feedback.setText(cameraError);
        else if (move.timed) feedback.setText("The timer advances automatically");
        else if (move.motion==Plan.Motion.MANUAL || camera==null)
            feedback.setText("Manual count · Tap Set done after your reps");
        else if (tracking) feedback.setText("Pose detected · Auto count on");
        else if (move.motion==Plan.Motion.SIDE_RAISE) feedback.setText("Face the camera · Keep your full body in frame");
        else feedback.setText("Side view · Keep your full body in frame");
    }
    @Override public void onState(String status) {
        if (camera==null || state.ended()) return;
        if (!status.equals("Camera ready")) cameraError=status;
        updateFeedback(false);
    }
    @Override public void onCount(int generation,boolean counted,boolean tracking) {
        if (token!=generation || state.paused || state.ended() || state.phase!=Session.ACTIVE) return;
        updateFeedback(tracking);
        if (counted) adjust(1,true);
    }

    private void announce() {
        if (!speaking || speech==null) return;
        Plan.Stage stage=state.current();
        String side=stage.exercise.unit.split?(stage.side==0?", left side":", right side"):"";
        String target=stage.exercise.unit==Plan.Unit.ALTERNATING?"12 per leg":stage.target+
                (stage.exercise.timed?" seconds":" reps");
        String words=stage.exercise.name+side+", "+target;
        if (state.phase==Session.REST)
            words=(stage.side==1?"Switch sides. ":"Rest for "+state.duration()+" seconds. Next, ")+words;
        else if (state.phase==Session.READY) words="Get ready. "+words;
        speech.speak(words,TextToSpeech.QUEUE_FLUSH,null,"move-"+token);
    }
    private void finishSummary() {
        stopCamera();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (speech!=null && speaking) speech.speak("Session saved",TextToSpeech.QUEUE_FLUSH,null,"finish");
        LinearLayout root=ui.root();
        LinearLayout panel=ui.sheet();
        panel.setGravity(Gravity.CENTER);
        ui.add(panel,ui.text("Session saved",30,INK,true));
        ui.gap(panel,16);
        ui.add(panel,ui.text(state.completedMoves()+" of 8 exercises complete",21,PURPLE,true));
        ui.add(panel,ui.text(state.completed()+" of "+state.stages.size()+" workout parts logged as done",15,MUTED,false));
        ui.gap(panel,18);
        ui.add(panel,ui.text(clock(state.activeMillis())+" active"+energy(state),18,INK,true));
        ui.gap(panel,8);
        ui.add(panel,ui.text(digits(journal.steps(state.date))+" / 10,000 steps",17,INK,true));
        ui.gap(panel,25);
        ui.add(panel,ui.button("Back to today",true,this::finish));
        ui.put(root,panel,FILL,FILL,0);
        setContentView(root);
    }
}
