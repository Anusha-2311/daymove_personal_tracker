package in.daymove.app;

import static in.daymove.app.Ui.*;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class NutritionPanel {
    private static final int SKY=0xFFE1F3FB, BLUE=0xFF196181, PEACH=0xFFFFEEE4, BROWN=0xFF914129;
    private final Ui ui;
    private final IntakeLog log;
    private final SharedPreferences settings;
    private final MainActivity owner;
    NutritionPanel(MainActivity owner,Ui ui,Journal journal) {
        this.owner=owner;
        this.ui=ui;
        this.log=IntakeLog.get(owner);
        settings=journal.prefs;
    }

    private int glass() { return settings.getInt("glassMl",250); }
    private int bottle() { return settings.getInt("bottleMl",500); }
    private void meal(LocalDate day,String id) { owner.startActivity(MealActivity.open(owner,day,id)); }
    private void notifyUser(String message) { Toast.makeText(owner,message,Toast.LENGTH_SHORT).show(); }

    void today(LinearLayout content,LocalDate day) {
        IntakeLog.Total total=log.total(day);
        LinearLayout pair=ui.row();
        LinearLayout food=ui.column();
        LinearLayout water=ui.column();
        ui.pad(food,14,13,14,12);
        ui.pad(water,14,13,14,12);
        ui.press(food,PEACH,20,()->owner.showIntake(day));
        ui.press(water,SKY,20,()->owner.showIntake(day));
        ui.add(food,ui.text("Food",14,BROWN,true));
        ui.add(water,ui.text("Water",14,BLUE,true));
        ui.gap(food,3);
        ui.gap(water,3);
        ui.add(food,ui.text(digits((int)Math.round(total.kcal))+" kcal",20,INK,true));
        ui.add(water,ui.text(digits((int)total.ml)+" ml",20,INK,true));
        ui.add(food,ui.text(Foods.amount(total.protein)+" g protein",13,BROWN,false));
        ui.add(water,ui.text("Daily log  ›",13,BLUE,false));
        ui.gap(food,11);
        ui.gap(water,11);
        ui.add(food,action("＋ Meal",BROWN,()->meal(day,null)));
        ui.add(water,action("＋ "+glass()+" ml",BLUE,()->addWater(day,glass())));
        ui.put(pair,food,0,WRAP,1);
        ui.space(pair,10);
        ui.put(pair,water,0,WRAP,1);
        ui.add(content,pair);
    }
    private TextView action(String name,int color,Runnable onClick) {
        TextView item=ui.text(name,14,color,true);
        item.setGravity(Gravity.CENTER);
        ui.pad(item,5,10,5,10);
        item.setMinHeight(ui.dp(48));
        ui.press(item,WHITE,13,onClick);
        return item;
    }
    private void addWater(LocalDate day,int amount) {
        try {
            log.addWater(day,amount);
            owner.refreshIntake();
            notifyUser(amount+" ml logged");
        } catch (RuntimeException failure) { notifyUser("Could not save water. Check storage."); }
    }
    private void waterEntry(LocalDate day,IntakeLog.Entry entry) {
        LinearLayout form=ui.sheet();
        EditText input=new EditText(owner);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Amount in ml");
        input.setContentDescription("Water in millilitres");
        if (entry!=null) {
            input.setText(Integer.toString(entry.ml));
            input.selectAll();
        }
        ui.add(form,input);
        AlertDialog.Builder builder=new AlertDialog.Builder(owner)
                .setTitle(entry==null?"Add water":"Edit water · "+entry.time).setView(form)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",null);
        if (entry!=null) builder.setNeutralButton("Delete",(d,w)->{
            log.delete(entry.id);
            owner.refreshIntake();
        });
        AlertDialog dialog=builder.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            try {
                int ml=Integer.parseInt(input.getText().toString());
                if (ml<1 || ml>10000) throw new NumberFormatException();
                if (entry==null) addWater(day,ml);
                else { log.updateWater(entry.id,ml); owner.refreshIntake(); }
                dialog.dismiss();
            } catch (NumberFormatException invalid) { input.setError("Enter 1–10,000 ml"); }
            catch (RuntimeException missing) { notifyUser("Could not update. Reopen the entry."); }
        });
    }
    void page(LinearLayout content,LocalDate date) {
        boolean today=date.equals(LocalDate.now());
        LinearLayout heading=ui.row();
        ui.put(heading,ui.text("Food & water",27,INK,true),0,WRAP,1);
        ui.put(heading,ui.text(today?"Today":date.format(DateTimeFormatter.ofPattern("d MMM",Locale.US)),14,MUTED,false),
                WRAP,WRAP,0);
        ui.add(content,heading);
        if (!today) {
            ui.gap(content,8);
            ui.add(content,ui.button("Back to today’s log",false,()->owner.showIntake(LocalDate.now())));
        }
        ui.gap(content,18);
        IntakeLog.Total total=log.total(date);
        LinearLayout mealCard=ui.column();
        mealCard.setBackground(ui.box(PEACH,22));
        ui.pad(mealCard,17,15,17,16);
        ui.add(mealCard,ui.text("Meal estimates",14,BROWN,true));
        ui.gap(mealCard,5);
        LinearLayout measures=ui.row();
        ui.put(measures,stat(digits((int)Math.round(total.kcal)),"Calories · kcal"),0,WRAP,1);
        ui.put(measures,stat(Foods.amount(total.protein)+" g","Protein"),0,WRAP,1);
        ui.add(mealCard,measures);
        if (today) {
            ui.gap(mealCard,14);
            ui.add(mealCard,ui.button("Log a meal",true,()->meal(date,null)));
        }
        ui.add(content,mealCard);
        ui.gap(content,13);
        LinearLayout water=ui.column();
        ui.pad(water,16,15,16,15);
        water.setBackground(ui.box(SKY,22));
        ui.add(water,ui.text("Water",14,BLUE,true));
        ui.gap(water,3);
        ui.add(water,ui.text(digits((int)total.ml)+" ml",26,INK,true));
        if (today) {
            ui.gap(water,12);
            LinearLayout buttons=ui.row();
            ui.put(buttons,action("Glass\n+"+glass()+" ml",BLUE,()->addWater(date,glass())),0,WRAP,1);
            ui.space(buttons,7);
            ui.put(buttons,action("Bottle\n+"+bottle()+" ml",BLUE,()->addWater(date,bottle())),0,WRAP,1);
            ui.space(buttons,7);
            ui.put(buttons,action("Custom",BLUE,()->waterEntry(date,null)),0,FILL,1);
            ui.add(water,buttons);
        }
        ui.add(content,water);
        ui.gap(content,22);
        ui.add(content,ui.text("Daily log",20,INK,true));
        ui.gap(content,10);
        List<IntakeLog.Entry> entries=log.entries(date);
        if (entries.isEmpty()) {
            ui.add(content,ui.text("Your meals and water entries will appear here.",15,MUTED,false));
        }
        for (IntakeLog.Entry item:entries) {
            LinearLayout row=ui.row();
            ui.pad(row,14,13,14,13);
            boolean drink=item.ml>0;
            TextView time=ui.text(item.time,13,drink?BLUE:BROWN,true);
            ui.put(row,time,WRAP,WRAP,0);
            ui.space(row,13);
            LinearLayout text=ui.column();
            ui.add(text,ui.text(drink?"Water · "+digits(item.ml)+" ml":item.name,15,INK,true));
            if (!drink) {
                ui.gap(text,3);
                ui.add(text,ui.text(Foods.metrics(item.kcal,item.protein),13,MUTED,false));
            }
            ui.put(row,text,0,WRAP,1);
            ui.put(row,ui.text("›",21,PURPLE,true),WRAP,WRAP,0);
            ui.press(row,WHITE,15,()->{
                if (drink) waterEntry(date,item);
                else meal(date,item.id);
            });
            ui.add(content,row);
            ui.gap(content,6);
        }
    }
    private LinearLayout stat(String value,String name) {
        LinearLayout column=ui.column();
        ui.add(column,ui.text(value,26,INK,true));
        ui.add(column,ui.text(name,14,BROWN,false));
        return column;
    }
    void summary(LinearLayout parent,IntakeLog.Total data) {
        if (data==null || (data.meals==0 && data.ml==0)) return;
        ui.gap(parent,6);
        if (data.meals>0) ui.add(parent,ui.text("Food · "+data.foodText(),14,BROWN,true));
        if (data.ml>0) ui.add(parent,ui.text("Water · "+digits((int)data.ml)+" ml",14,BLUE,true));
    }
}
