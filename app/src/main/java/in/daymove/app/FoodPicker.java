package in.daymove.app;

import static in.daymove.app.Ui.*;
import android.app.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.List;

/** Manual lookup and corrections to the photo estimate. */
final class FoodPicker {
    interface Result { void choose(Foods.Portion portion); }
    private final Ui ui;
    private final Activity owner;
    private final Result result;
    FoodPicker(Ui ui,Result result) {
        this.ui=ui;
        this.owner=ui.owner;
        this.result=result;
    }
    private EditText field(String hint,boolean number) {
        EditText input=new EditText(owner);
        input.setSingleLine();
        input.setTextSize(16);
        input.setTextColor(INK);
        input.setHint(hint);
        input.setContentDescription(hint);
        input.setTypeface(ui.regular);
        if (number) input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return input;
    }
    private static void watch(EditText editor,Runnable action) {
        editor.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {}
            @Override public void afterTextChanged(Editable s) { action.run(); }
        });
    }
    private static double read(EditText editor) {
        try { return Double.parseDouble(editor.getText().toString().trim().replace(',','.')); }
        catch (NumberFormatException invalid) { return Double.NaN; }
    }
    void search(Foods foods,String suggestion) {
        LinearLayout panel=ui.sheet();
        EditText input=field("Search food or dish",false);
        ui.add(panel,input);
        TextView helper=ui.text("",13,MUTED,false);
        ui.pad(helper,0,6,0,6);
        ui.add(panel,helper);
        ListView list=new ListView(owner);
        int maxHeight=owner.getResources().getConfiguration().screenHeightDp;
        ui.put(panel,list,FILL,Math.min(345,Math.max(160,maxHeight-370)),0);
        AlertDialog dialog=new AlertDialog.Builder(owner).setTitle("Choose a food").setView(panel)
                .setNegativeButton("Cancel",null).setPositiveButton("Custom food",(d,b)->custom(input.getText().toString())).create();
        Runnable update=()->{
            List<Foods.Food> results=foods.search(input.getText().toString());
            helper.setText(results.isEmpty()?"Try a shorter name or enter a custom food.":"Estimates per 100 g · Choose a match");
            list.setAdapter(new BaseAdapter() {
                @Override public int getCount() { return results.size(); }
                @Override public Foods.Food getItem(int pos) { return results.get(pos); }
                @Override public long getItemId(int pos) { return pos; }
                @Override public View getView(int pos,View recycled,ViewGroup parent) {
                    Foods.Food food=getItem(pos);
                    LinearLayout row=ui.column();
                    ui.pad(row,0,10,0,10);
                    ui.add(row,ui.text(food.name,15,INK,true));
                    ui.gap(row,3);
                    ui.add(row,ui.text(Foods.metrics(food.energy,food.protein),13,MUTED,false));
                    return row;
                }
            });
        };
        list.setOnItemClickListener((parent,v,pos,id)->{
            Foods.Food food=(Foods.Food)parent.getItemAtPosition(pos);
            dialog.dismiss();
            portion(food,null);
        });
        watch(input,update);
        input.setText(suggestion);
        input.selectAll();
        dialog.show();
    }
    void custom(String suggestion) {
        LinearLayout panel=ui.sheet();
        ui.add(panel,ui.text("Enter the values per 100 g from the package.",14,MUTED,false));
        EditText name=field("Food name",false);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        name.setText(suggestion);
        EditText energy=field("Calories per 100 g",true);
        EditText protein=field("Protein in g per 100 g",true);
        ui.add(panel,name);
        ui.add(panel,energy);
        ui.add(panel,protein);
        AlertDialog dialog=new AlertDialog.Builder(owner).setTitle("Custom food").setView(panel)
                .setPositiveButton("Next",null).setNegativeButton("Cancel",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String title=name.getText().toString().trim();
            double kcal=read(energy), grams=read(protein);
            if (title.isEmpty()) { name.setError("Enter a food name"); return; }
            if (!(kcal>=0 && kcal<=1000)) { energy.setError("Check calories per 100 g"); return; }
            if (!(grams>=0 && grams<=100)) { protein.setError("Check protein per 100 g"); return; }
            dialog.dismiss();
            portion(new Foods.Food("",title,kcal,grams,"",0),null);
        });
    }
    void portion(Foods.Food food,Foods.Portion previous) {
        LinearLayout panel=ui.sheet();
        ui.add(panel,ui.text(food.base(),14,MUTED,false));
        ui.gap(panel,10);
        boolean hasUnit=food.grams>0 && !food.serving.isEmpty();
        Switch unit=new Switch(owner);
        unit.setTextSize(14);
        unit.setTextColor(INK);
        unit.setTypeface(ui.bold);
        unit.setText("Use servings · 1 "+food.serving+" ≈ "+Foods.amount(food.grams)+" g");
        unit.setChecked(hasUnit && (previous==null || previous.grams==food.grams));
        if (hasUnit) ui.add(panel,unit);
        ui.gap(panel,10);
        TextView measure=ui.text("",14,INK,true);
        ui.add(panel,measure);
        EditText quantity=field("Portion amount",true);
        ui.add(panel,quantity);
        TextView values=ui.text("",16,PURPLE,true);
        ui.gap(panel,10);
        ui.add(panel,values);
        ui.gap(panel,4);
        ui.add(panel,ui.text(food.source(),12,MUTED,false));
        AlertDialog dialog=new AlertDialog.Builder(owner).setTitle(food.name).setView(panel)
                .setNegativeButton("Cancel",null).setPositiveButton(previous==null?"Add to meal":"Update portion",null).show();
        Button confirm=dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        Runnable calculate=()->{
            double grams=read(quantity)*(unit.isChecked()?food.grams:1);
            measure.setText(unit.isChecked()?"Number of servings":"Weight in grams");
            boolean valid=grams>=.1 && grams<=10000;
            confirm.setEnabled(valid);
            if (valid) {
                Foods.Portion portion=new Foods.Portion(food,grams);
                values.setText(Foods.metrics(portion.kcal(),portion.protein()));
            } else values.setText("Enter a portion from 0.1 to 10,000 g.");
        };
        watch(quantity,calculate);
        unit.setOnCheckedChangeListener((view,enabled)->{
            double old=read(quantity);
            if (Double.isFinite(old)) {
                double converted=enabled?old/food.grams:old*food.grams;
                quantity.setText(String.format(java.util.Locale.US,"%.3f",converted));
            }
            quantity.selectAll();
            calculate.run();
        });
        String initial=unit.isChecked()?"1":previous==null?"100":Double.toString(previous.grams);
        quantity.setText(initial);
        quantity.selectAll();
        confirm.setOnClickListener(v->{
            double grams=read(quantity)*(unit.isChecked()?food.grams:1);
            dialog.dismiss();
            result.choose(new Foods.Portion(food,grams));
        });
    }
}
