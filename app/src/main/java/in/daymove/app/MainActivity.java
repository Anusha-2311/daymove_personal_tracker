package in.daymove.app;

import static in.daymove.app.Ui.*;
import android.Manifest;
import android.app.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int CAMERA=10, WALKING=11;
    private static final DateTimeFormatter DAY=DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.US);
    private static final DateTimeFormatter SHORT=DateTimeFormatter.ofPattern("EEE", Locale.US);
    private static final String[] TABS={"Today","Journal","Settings","Food"};
    private static final int FOOD=3;
    private static final int[] NAVIGATION={0,FOOD,1,2};
    private NutritionPanel intake;
    private Ui ui;
    private Journal journal;
    private PlanArt art;
    private LinearLayout content;
    private LocalDate viewed,today;
    private int tab;
    private Ui.Ring ring;
    private TextView steps,progress,stepAction;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable refresh=new Runnable() {
        @Override public void run() {
            if (!LocalDate.now().equals(today)) {
                today=LocalDate.now();
                viewed=today;
                render();
            } else if (tab==0 && viewed.equals(today)) updateSteps();
            handler.postDelayed(this,1500);
        }
    };

    @Override public void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        ui=new Ui(this);
        journal=new Journal(this);
        art=new PlanArt(this);
        intake=new NutritionPanel(this,ui,journal);
        viewed=today=LocalDate.now();
        if (bundle!=null) {
            viewed=LocalDate.parse(bundle.getString("viewed",today.toString()));
            tab=bundle.getInt("tab");
            // An app update can restore the index of a tab from an older version.
            if (tab<0 || tab>=TABS.length) {
                tab=0;
                viewed=today;
            }
        }
    }
    @Override public void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        bundle.putInt("tab",tab);
        bundle.putString("viewed",viewed.toString());
    }
    @Override public void onResume() {
        super.onResume();
        if (!LocalDate.now().equals(today)) viewed=today=LocalDate.now();
        render();
        handler.post(refresh);
    }
    @Override public void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }
    @Override public void onBackPressed() {
        if (tab!=0 || !viewed.equals(today)) { select(0); return; }
        super.onBackPressed();
    }
    private void select(int page) {
        tab=page;
        viewed=today;
        render();
    }
    void showIntake(LocalDate date) {
        tab=FOOD;
        viewed=date;
        render();
    }
    void refreshIntake() { render(); }

    private void render() {
        LinearLayout root=ui.root();
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        content=ui.column();
        ui.pad(content,19,20,19,24);
        scroll.addView(content);
        ui.put(root,scroll,FILL,0,1);
        if (tab==0) home();
        else if (tab==FOOD) intake.page(content,viewed);
        else if (tab==1) history();
        else settings();
        ui.line(root);
        LinearLayout nav=ui.row();
        nav.setBackgroundColor(WHITE);
        ui.pad(nav,8,6,8,5);
        for (int i:NAVIGATION) {
            int page=i;
            int tint=tab==i?PURPLE:MUTED;
            LinearLayout link=ui.column();
            link.setGravity(Gravity.CENTER);
            ui.pad(link,0,6,0,6);
            ui.put(link,ui.icon(i,tint),22,22,0);
            ui.gap(link,4);
            ui.put(link,ui.text(TABS[i],12,tint,true),WRAP,WRAP,0);
            link.setSelected(page==tab);
            ui.press(link,page==tab?0xFFF2EEFF:WHITE,16,()->select(page));
            ui.put(nav,link,0,WRAP,1);
        }
        ui.add(root,nav);
        setContentView(root);
    }

    private void home() {
        boolean current=today.equals(viewed);
        int day=Plan.day(viewed);
        Session saved=journal.load(viewed);
        LinearLayout heading=ui.row();
        ui.put(heading,ui.text(current?"Today":"Weekly plan",28,INK,true),0,WRAP,1);
        String dayTitle = current && getResources().getConfiguration().screenWidthDp>=360
                ? DAY.format(viewed) : DateTimeFormatter.ofPattern("d MMMM",Locale.US).format(viewed);
        ui.put(heading,ui.text(dayTitle,14,MUTED,false),WRAP,WRAP,0);
        ui.add(content,heading);
        ui.gap(content,16);
        LinearLayout week=ui.row();
        for (int i=0;i<7;i++) {
            LocalDate date=today.plusDays(i-Plan.day(today));
            boolean selected=date.equals(viewed);
            LinearLayout chip=ui.column();
            chip.setGravity(Gravity.CENTER);
            ui.pad(chip,0,8,0,8);
            ui.put(chip,ui.text(SHORT.format(date),12,selected?WHITE:MUTED,false),WRAP,WRAP,0);
            ui.gap(chip,3);
            ui.put(chip,ui.text(Integer.toString(date.getDayOfMonth()),17,
                    selected?WHITE:date.equals(today)?PURPLE:INK,true),WRAP,WRAP,0);
            chip.setContentDescription(DAY.format(date));
            chip.setSelected(selected);
            ui.press(chip,selected?PURPLE:PAPER,16,()->{viewed=date;render();});
            ui.put(week,chip,0,WRAP,1);
        }
        ui.add(content,week);
        ui.gap(content,17);
        LinearLayout hero=ui.column();
        hero.setBackground(ui.box(art.background(day),24));
        ui.pad(hero,18,15,18,16);
        LinearLayout top=ui.row();
        LinearLayout titles=ui.column();
        String category=viewed.getDayOfWeek().toString();
        TextView badge=ui.text(category,11,0xFF564D72,true);
        badge.setLetterSpacing(.105f);
        ui.add(titles,badge);
        ui.gap(titles,5);
        ui.add(titles,ui.text(Plan.FOCUS[day],25,INK,true));
        ui.gap(titles,6);
        String detail=day==6?"8 movements":day==5?"8 exercises  ·  3 rounds":"8 exercises  ·  3 sets";
        if (saved!=null) detail=saved.completedMoves()+" of 8 completed";
        ui.add(titles,ui.text(detail,13,0xFF504861,false));
        ui.put(top,titles,0,WRAP,1);
        int[] featured={0,0,1,0,1,1,7};
        View preview=art.image(day,featured[day]);
        preview.setOnClickListener(v->showPlan(day));
        ui.put(top,preview,108,114,0);
        ui.add(hero,top);
        ui.gap(hero,13);
        boolean closed=saved!=null && saved.ended();
        String action=!current?"Back to today":closed?"Workout summary":saved!=null?"Resume workout":"Start workout";
        ui.add(hero,ui.button(action,true,()->{
            if (!current) select(0);
            else if (closed) summary(viewed);
            else start();
        }));
        ui.add(content,hero);
        if (current) {
            ui.gap(content,13);
            stepCard();
            ui.gap(content,12);
            intake.today(content,today);
        }
        ui.gap(content,16);
        LinearLayout title=ui.row();
        ui.put(title,ui.text("Exercises",21,INK,true),0,WRAP,1);
        TextView source=ui.text("View original",14,PURPLE,true);
        ui.pad(source,10,11,2,11);
        source.setOnClickListener(v->showPlan(day));
        ui.put(title,source,WRAP,WRAP,0);
        ui.add(content,title);
        ui.gap(content,5);
        LinearLayout list=ui.column();
        list.setBackground(ui.box(WHITE,20));
        for (int i=0;i<8;i++) {
            int position=i;
            Plan.Move move=Plan.DAYS[day][i];
            LinearLayout row=ui.row();
            ui.pad(row,12,10,14,10);
            View thumbnail=art.image(day,i);
            ui.pad(thumbnail,4,4,4,4);
            thumbnail.setBackground(ui.box(art.background(day),13));
            thumbnail.setClipToOutline(true);
            ui.put(row,thumbnail,60,55,0);
            ui.space(row,13);
            LinearLayout labels=ui.column();
            ui.add(labels,ui.text(move.name,16,INK,true));
            ui.gap(labels,4);
            ui.add(labels,ui.text(move.description(day),14,MUTED,false));
            ui.put(row,labels,0,WRAP,1);
            boolean done=saved!=null && saved.moveParts(i,true)==saved.moveParts(i,false);
            ui.put(row,ui.text(done?"✓":"›",21,done?GREEN:MUTED,true),WRAP,WRAP,0);
            ui.press(row,0x00000000,15,()->showExercise(day,position));
            if (i>0) ui.line(list);
            ui.add(list,row);
        }
        ui.add(content,list);
    }
    private void showPlan(int day) {
        ImageView reference=new ImageView(this);
        reference.setImageBitmap(art.page(day));
        reference.setAdjustViewBounds(true);
        reference.setContentDescription(Plan.FOCUS[day]+" original exercise reference");
        new AlertDialog.Builder(this).setView(reference).setPositiveButton("Close",null).show();
    }
    private void showExercise(int day,int index) {
        Plan.Move move=Plan.DAYS[day][index];
        LinearLayout panel=ui.sheet();
        View pic=art.image(day,index);
        ui.pad(pic,12,12,12,12);
        pic.setBackground(ui.box(art.background(day),18));
        ui.put(panel,pic,FILL,185,0);
        ui.gap(panel,12);
        ui.add(panel,ui.text(move.description(day),17,INK,true));
        ui.gap(panel,6);
        String mode=move.timed?"Automatic timer":move.motion==Plan.Motion.MANUAL?
                "Tap Set done after your reps":"Camera counting available · Manual corrections supported";
        ui.add(panel,ui.text(mode,14,MUTED,false));
        new AlertDialog.Builder(this).setTitle(move.name).setView(panel).setPositiveButton("Close",null).show();
    }
    private void start() {
        if (journal.prefs.getBoolean("camera",true) && checkSelfPermission(Manifest.permission.CAMERA)
                !=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA);
        } else openWorkout();
    }
    private void openWorkout() {
        startActivity(new Intent(this,WorkoutActivity.class));
    }
    private void stepCard() {
        LinearLayout card=ui.row();
        ui.pad(card,14,16,14,16);
        ring=ui.new Ring(0);
        ui.put(card,ring,58,58,0);
        ui.space(card,13);
        LinearLayout caption=ui.column();
        ui.add(caption,ui.text("Daily steps",13,MUTED,true));
        steps=ui.text("",19,INK,true);
        steps.setAutoSizeTextTypeUniformWithConfiguration(14,19,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        steps.setMaxLines(1);
        ui.put(caption,steps,FILL,27,0);
        progress=ui.text("",12,MUTED,false);
        ui.add(caption,progress);
        ui.put(card,caption,0,WRAP,1);
        stepAction=ui.text("",14,PURPLE,true);
        ui.put(card,stepAction,WRAP,WRAP,0);
        ui.press(card,WHITE,20,this::manageSteps);
        updateSteps();
        ui.add(content,card);
    }
    private void updateSteps() {
        int n=journal.steps(today);
        ring.update(n);
        steps.setText(digits(n)+" / 10,000");
        progress.setText(n>=Plan.GOAL?"Goal reached":digits(Plan.GOAL-n)+" to go");
        stepAction.setText(StepService.active?"Counting ›":n>0?"Edit ›":"Set up ›");
    }
    private void manageSteps() {
        LinearLayout options=ui.sheet();
        boolean on=StepService.active;
        boolean sensor=StepService.supported(this);
        String info=on?"Counting while you carry this phone. Tap below to pause tracking.":
                sensor?"Counting starts when enabled. For steps already walked today, enter your total.":
                        "This device has no step counter. You can enter your daily total below.";
        ui.add(options,ui.text(info,15,INK,false));
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Daily steps").setView(options)
                .setNegativeButton("Close",null).create();
        if (sensor) {
            ui.gap(options,14);
            ui.add(options,ui.button(on?"Stop counting":"Enable step counter",true,()->{
                dialog.dismiss();
                if (on) stopService(new Intent(this,StepService.class));
                else if (!StepService.canRead(this)) requestPermissions(new String[]{Manifest.permission.ACTIVITY_RECOGNITION},WALKING);
                else startSteps();
            }));
        }
        ui.gap(options,10);
        ui.add(options,ui.button("Enter today’s total",false,()->{
            dialog.dismiss();
            enterNumber("Steps today","Enter the whole day’s total, including steps already counted.",
                    Integer.toString(journal.steps(today)),0,999999,false,value->{
                        journal.enterTotal(LocalDate.now(),(int)value);
                        updateSteps();
                    });
        }));
        dialog.show();
    }
    private void startSteps() {
        try {
            startForegroundService(new Intent(this,StepService.class));
            if (Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    !=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},12);
            handler.postDelayed(()->{
                if (!StepService.active) toast("Counter unavailable. You can enter today’s total.");
            },1800);
        } catch (RuntimeException unavailable) { toast("Step counter unavailable. Enter today’s total."); }
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(request,permissions,results);
        if (request==CAMERA) {
            if (checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
                toast("Camera off. Timers and manual counts are available.");
            openWorkout();
        }
        if (request==WALKING) {
            if (StepService.canRead(this)) startSteps();
            else toast("Activity permission off. Enter your total in Daily steps.");
        }
    }
    private void toast(String text) { Toast.makeText(this,text,Toast.LENGTH_LONG).show(); }

    private void history() {
        ui.add(content,ui.text("Journal",30,INK,true));
        ui.gap(content,18);
        java.util.Map<LocalDate,IntakeLog.Total> totals=IntakeLog.get(this).history();
        java.util.TreeSet<LocalDate> dates=journal.days();
        dates.addAll(totals.keySet());
        java.util.Set<LocalDate> days=dates.descendingSet();
        if (days.isEmpty()) {
            ui.add(content,ui.text("Your workouts, steps, meals and water will appear here.",16,MUTED,false));
            ui.gap(content,18);
            ui.add(content,ui.button("Go to today",true,()->select(0)));
        }
        for (LocalDate date:days) {
            Session s=journal.load(date);
            LinearLayout row=ui.column();
            ui.pad(row,16,15,16,15);
            ui.add(row,ui.text(DAY.format(date)+" "+date.getYear(),14,PURPLE,true));
            ui.gap(row,4);
            if (s!=null) {
                ui.add(row,ui.text(Plan.FOCUS[s.day],20,INK,true));
                ui.gap(row,3);
                ui.add(row,ui.text(s.completedMoves()+"/8 done  ·  "+clock(s.activeMillis())+energy(s),14,MUTED,false));
            }
            ui.gap(row,5);
            ui.add(row,ui.text(digits(journal.steps(date))+" / 10,000 steps",15,INK,true));
            intake.summary(row,totals.get(date));
            ui.press(row,WHITE,18,()->summary(date));
            ui.add(content,row);
            ui.gap(content,12);
        }
    }
    private void summary(LocalDate date) {
        Session s=journal.load(date);
        LinearLayout panel=ui.sheet();
        ui.add(panel,ui.text(digits(journal.steps(date))+" / 10,000 steps",16,PURPLE,true));
        IntakeLog.Total total=IntakeLog.get(this).total(date);
        intake.summary(panel,total);
        if (s!=null) {
            ui.gap(panel,8);
            ui.add(panel,ui.text(clock(s.activeMillis())+" active"+energy(s),16,INK,true));
            if (s.day!=6) ui.add(panel,ui.text(s.totalReps()+" logged reps  ·  "+s.cameraReps+" camera detections",13,MUTED,false));
            ui.gap(panel,10);
            for (int i=0;i<8;i++) {
                int completed=s.moveParts(i,true),parts=s.moveParts(i,false);
                String metric=Plan.DAYS[s.day][i].unit.split?" sides":" sets";
                if (parts==1) metric="";
                ui.line(panel);
                TextView text=ui.text(Plan.DAYS[s.day][i].name+"   "+completed+"/"+parts+metric,
                        14,completed==parts?GREEN:INK,false);
                ui.pad(text,0,8,0,8);
                ui.add(panel,text);
            }
        }
        ScrollView scroll=new ScrollView(this);
        scroll.addView(panel);
        AlertDialog.Builder details=new AlertDialog.Builder(this).setTitle(DAY.format(date))
                .setView(scroll).setPositiveButton("Close",null);
        if (total.ml>0 || total.meals>0 || date.equals(today))
            details.setNeutralButton("Food & water",(d,w)->showIntake(date));
        details.show();
    }

    private void settings() {
        ui.add(content,ui.text("Settings",30,INK,true));
        ui.gap(content,18);
        toggle("Workout camera","camera",true);
        toggle("Spoken exercise cues","voice",true);
        ui.gap(content,10);
        ui.add(content,ui.text("Camera frames are processed on this phone and discarded.",14,MUTED,false));
        ui.gap(content,21);
        ui.add(content,ui.text("New sessions",19,INK,true));
        ui.gap(content,10);
        numberSetting("Rest between sets","rest",30,5,180," sec");
        numberSetting("Push-up range","push",10,10,15," reps");
        numberSetting("Plank range","plank",30,30,45," sec");
        float weight=journal.prefs.getFloat("weight",0);
        setting("Weight",weight>0?weight+" kg":"Optional",()->enterNumber("Weight in kg",
                "For workout calorie estimates. Clear the field to remove the saved weight.",
                weight>0?Float.toString(weight):"",1,500,true,value->{
                    journal.prefs.edit().putFloat("weight",value).apply();
                    render();
                }));
        ui.gap(content,15);
        ui.add(content,ui.text("Range settings apply to 10–15 push-ups and 30–45 second planks. Timed rests between sides and stretches are 5 seconds.",14,MUTED,false));
        ui.gap(content,12);
        ui.add(content,ui.text("Estimated active kcal use your weight, active time and typical activity intensity from the Adult Compendium. Pauses, rests and daily steps are excluded.",14,MUTED,false));
        ui.gap(content,12);
        ui.add(content,ui.text("Food & water",19,INK,true));
        ui.gap(content,10);
        numberSetting("Glass size","glassMl",250,1,10000," ml");
        numberSetting("Bottle size","bottleMl",500,1,10000," ml");
        ui.gap(content,8);
        ui.add(content,ui.text("Food suggestions run on your phone. A smaller copy of the photo is saved with your meal. Check the suggested portion before saving. Estimates use serving weights and Indian Nutrient Databank or USDA FoodData Central records.",14,MUTED,false));
        ui.gap(content,12);
        ui.add(content,ui.text("Daymove 1.4  ·  On-device recognition",13,PURPLE,true));
    }
    private void numberSetting(String name,String key,int fallback,int min,int max,String unit) {
        int n=journal.prefs.getInt(key,fallback);
        setting(name,n+unit,()->enterNumber(name,"Choose "+min+"–"+max+unit+".",
                Integer.toString(n),min,max,false,v->{
                    journal.prefs.edit().putInt(key,(int)v).apply();
                    render();
                }));
    }
    private void setting(String label,String value,Runnable onClick) {
        LinearLayout row=ui.row();
        ui.pad(row,14,16,14,16);
        ui.put(row,ui.text(label,15,INK,true),0,WRAP,1);
        ui.put(row,ui.text(value+"  ›",15,PURPLE,true),WRAP,WRAP,0);
        ui.press(row,WHITE,16,onClick);
        ui.add(content,row);
        ui.gap(content,6);
    }
    private void toggle(String label,String key,boolean fallback) {
        Switch toggle=new Switch(this);
        toggle.setText(label);
        toggle.setTextColor(INK);
        toggle.setTextSize(15);
        toggle.setTypeface(ui.bold);
        toggle.setChecked(journal.prefs.getBoolean(key,fallback));
        toggle.setOnCheckedChangeListener((v,checked)->journal.prefs.edit().putBoolean(key,checked).apply());
        ui.pad(toggle,14,14,14,14);
        toggle.setBackground(ui.box(WHITE,16));
        ui.add(content,toggle);
        ui.gap(content,6);
    }
    private interface Save { void commit(float value); }
    private void enterNumber(String title,String hint,String initial,int min,int max,boolean decimal,Save save) {
        LinearLayout panel=ui.sheet();
        ui.add(panel,ui.text(hint,14,MUTED,false));
        EditText field=new EditText(this);
        field.setInputType(InputType.TYPE_CLASS_NUMBER | (decimal?InputType.TYPE_NUMBER_FLAG_DECIMAL:0));
        field.setText(initial);
        field.selectAll();
        ui.add(panel,field);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(title).setView(panel)
                .setPositiveButton("Save",null).setNegativeButton("Cancel",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=field.getText().toString().trim().replace(',','.');
            try {
                boolean clear=decimal && value.isEmpty();
                float n=clear?0:Float.parseFloat(value);
                if (!clear && (!Float.isFinite(n) || n<min || n>max || (!decimal && n!=(int)n)))
                    throw new NumberFormatException();
                save.commit(n);
                dialog.dismiss();
            } catch (NumberFormatException ex) { field.setError("Enter a value from "+min+" to "+max); }
        });
    }
}
