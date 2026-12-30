package in.daymove.app;

import static in.daymove.app.Ui.*;
import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONException;

public final class MealActivity extends Activity {
    private static final int CAPTURE=41, PICK=42, CAMERA=43;
    private static final int GRANT=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ArrayList<Foods.Portion> portions=new ArrayList<>();
    private final ArrayList<String> predictions=new ArrayList<>();
    private Ui ui;
    private IntakeLog log;
    private volatile Foods catalog;
    private String autoLabel="";
    private String id;
    private LocalDate day;
    private boolean editing,busy,saved,dirty,catalogError;
    private String note="";
    private Uri pending;
    private byte[] photo;
    private Bitmap preview;
    private TextView add;
    private File draft;

    static Intent open(Context context,LocalDate day,String editId) {
        return new Intent(context,MealActivity.class).putExtra("day",day.toString()).putExtra("entry",editId);
    }
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ui=new Ui(this);
        log=IntakeLog.get(this);
        day=LocalDate.parse(getIntent().getStringExtra("day"));
        String editId=getIntent().getStringExtra("entry");
        editing=editId!=null;
        id=editing?editId:UUID.randomUUID().toString();
        if (state!=null) id=state.getString("id",id);
        draft=new File(getCacheDir(),"draft-"+id+".jpg");
        try {
            if (state!=null) {
                portions.addAll(Foods.decode(state.getString("foods","[]")));
                dirty=state.getBoolean("dirty");
                autoLabel=state.getString("autoLabel","");
                note=state.getString("note","");
                if (state.containsKey("pending")) pending=Uri.parse(state.getString("pending"));
                if (state.getBoolean("photo") && draft.isFile()) photo=java.nio.file.Files.readAllBytes(draft.toPath());
                else if (state.getBoolean("photo")) note="Select the photo again to attach it.";
                predictions.addAll(state.getStringArrayList("predictions"));
            } else if (editing) {
                IntakeLog.Entry entry=log.entry(id);
                if (entry==null) { finish(); return; }
                portions.addAll(Foods.decode(entry.parts));
                photo=entry.photo;
            }
            if (photo!=null) preview=BitmapFactory.decodeByteArray(photo,0,photo.length);
        } catch (IOException | JSONException | IllegalArgumentException unreadable) {
            Toast.makeText(this,"Could not restore this meal.",Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        render();
        worker.execute(()->{
            try {
                catalog=Foods.catalog(getAssets());
                runOnUiThread(()->{
                    if (isDestroyed() || isFinishing()) return;
                    if (preview!=null && !busy) render(); else enableSearch();
                });
            } catch (IOException | RuntimeException problem) {
                runOnUiThread(()->{ catalogError=true; enableSearch(); });
            }
        });
        if (state!=null && state.getBoolean("analyzing") && pending==null && preview!=null)
            process(null,preview,false);
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("id",id);
        out.putString("foods",Foods.encode(portions));
        out.putStringArrayList("predictions",predictions);
        out.putBoolean("dirty",dirty);
        out.putString("autoLabel",autoLabel);
        out.putString("note",note);
        out.putBoolean("photo",photo!=null);
        out.putBoolean("analyzing",busy);
        if (pending!=null) out.putString("pending",pending.toString());
        if (photo!=null) {
            try (FileOutputStream stream=new FileOutputStream(draft)) { stream.write(photo); }
            catch (IOException failure) { draft.delete(); }
        }
    }
    @Override protected void onDestroy() {
        worker.shutdownNow();
        if (isFinishing()) {
            draft.delete();
            if (pending!=null) removeCapture(pending);
        }
        super.onDestroy();
    }

    private void enableSearch() {
        add.setEnabled(catalog!=null || catalogError);
        add.setText(catalogError?"Enter custom food":catalog==null?"Loading food list…":"＋ Add food");
    }
    private void render() {
        LinearLayout root=ui.root();
        LinearLayout header=ui.row();
        ui.pad(header,19,12,19,10);
        TextView back=ui.text("‹  "+(editing?"Edit meal":"Log meal"),24,INK,true);
        back.setOnClickListener(v->onBackPressed());
        ui.pad(back,0,6,6,8);
        ui.put(header,back,0,WRAP,1);
        if (editing) {
            TextView delete=ui.text("Delete",15,0xFFA63346,true);
            ui.pad(delete,12,12,0,12);
            delete.setOnClickListener(v->delete());
            ui.put(header,delete,WRAP,WRAP,0);
        }
        ui.add(root,header);
        ScrollView scroll=new ScrollView(this);
        LinearLayout panel=ui.column();
        ui.pad(panel,19,4,19,18);
        scroll.addView(panel);
        ui.put(root,scroll,FILL,0,1);
        LinearLayout visual=ui.column();
        visual.setBackground(ui.box(0xFFF2ECFF,20));
        ui.pad(visual,14,14,14,14);
        if (preview==null) {
            ui.add(visual,ui.text("What’s on your plate?",21,INK,true));
            ui.gap(visual,5);
            ui.add(visual,ui.text("Take or choose a photo for an instant calorie and protein estimate when a dish matches.",14,MUTED,false));
        } else {
            ImageView image=new ImageView(this);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setImageBitmap(preview);
            image.setContentDescription("Meal photo");
            ui.put(visual,image,FILL,165,0);
        }
        ui.gap(visual,12);
        LinearLayout buttons=ui.row();
        TextView camera=ui.button("Take photo",true,this::takePhoto);
        TextView gallery=ui.button("Choose photo",false,this::choosePhoto);
        ui.press(gallery,WHITE,16,this::choosePhoto);
        camera.setEnabled(!busy);
        gallery.setEnabled(!busy);
        ui.put(buttons,camera,0,WRAP,1);
        ui.space(buttons,8);
        ui.put(buttons,gallery,0,WRAP,1);
        ui.add(visual,buttons);
        if (preview!=null && !busy) {
            TextView remove=ui.text("Remove photo",13,PURPLE,true);
            remove.setGravity(Gravity.CENTER);
            ui.pad(remove,0,12,0,2);
            remove.setOnClickListener(v->{ clearAutomatic(); photo=null; preview=null; predictions.clear(); note=""; dirty=true; render(); });
            ui.add(visual,remove);
        }
        ui.add(panel,visual);
        if (busy || !note.isEmpty()) {
            ui.gap(panel,12);
            ui.add(panel,ui.text(busy?"Checking photo on this phone…":note,14,MUTED,false));
        }
        if (!busy && !autoLabel.isEmpty()) photoEstimate(panel);
        if (preview!=null && !busy && portions.isEmpty() && catalog!=null) quickFoods(panel);
        if (!predictions.isEmpty() && !busy) {
            boolean heading=false;
            Set<String> shown=new HashSet<>();
            if (!autoLabel.isEmpty()) shown.add(portions.get(0).food.id);
            for (String dish:predictions) {
                Foods.Portion candidate=catalog==null?null:catalog.estimate(dish);
                if (candidate!=null && !shown.add(candidate.food.id)) continue;
                if (!heading) {
                    ui.gap(panel,14);
                    ui.add(panel,ui.text(autoLabel.isEmpty()?"Possible matches":"Other matches",16,INK,true));
                    ui.gap(panel,5);
                    heading=true;
                }
                String label=candidate==null?"Search for "+dish+"   ›":
                        (autoLabel.isEmpty()?"Use ":"Switch to ")+candidate.food.name+"   ›\n"+candidate.details();
                TextView suggestion=ui.text(label,14,PURPLE,true);
                ui.pad(suggestion,12,11,12,11);
                ui.press(suggestion,WHITE,12,()->{
                    if (candidate==null) chooseInstead(dish);
                    else { clearAutomatic(); autoFill(dish,candidate); render(); }
                });
                ui.add(panel,suggestion);
                ui.gap(panel,4);
            }
        }
        ui.gap(panel,15);
        int first=autoLabel.isEmpty()?0:1;
        if (portions.size()>first) {
            ui.add(panel,ui.text(first==0?"Foods in this meal":"Also on your plate",18,INK,true));
            ui.gap(panel,6);
            for (int i=first;i<portions.size();i++) portionRow(panel,i);
        }
        add=ui.button("＋ Add food",false,()->search(""));
        enableSearch();
        ui.add(panel,add);
        ui.gap(panel,13);
        ui.add(panel,ui.text("Check the portion before saving. Add other items on a mixed plate separately.",13,MUTED,false));

        LinearLayout footer=ui.sheet();
        footer.setBackgroundColor(WHITE);
        ui.add(footer,ui.text("Meal estimate",13,MUTED,false));
        ui.add(footer,ui.text(portions.isEmpty()?(busy?"Analyzing…":"No food selected"):
                Foods.metrics(Foods.kcal(portions),Foods.protein(portions)),19,INK,true));
        ui.gap(footer,9);
        TextView save=ui.button(editing?"Save changes":"Save meal",true,this::save);
        save.setEnabled(!busy && !portions.isEmpty());
        save.setAlpha(save.isEnabled()?1f:.45f);
        ui.add(footer,save);
        ui.add(root,footer);
        setContentView(root);
    }

    private void quickFoods(LinearLayout parent) {
        ui.gap(parent,12);
        ui.add(parent,ui.text("Choose a common food",15,INK,true));
        String[] names={"Rice","Idli","Dosa","Chapati","Sambar","Curd","Boiled egg","Banana"};
        LinearLayout row=null;
        int count=0;
        for (String label:names) {
            Foods.Portion portion=catalog.estimate(label);
            if (portion==null) continue;
            if (count++%2==0) {
                ui.gap(parent,6);
                row=ui.row();
                ui.add(parent,row);
            } else ui.space(row,6);
            ui.put(row,ui.button(label,false,()->{
                autoFill(label,portion);
                render();
            }),0,WRAP,1);
        }
    }
    private void clearAutomatic() {
        if (!autoLabel.isEmpty()) portions.remove(0);
        autoLabel="";
    }
    private void autoFill(String label,Foods.Portion portion) {
        autoLabel=label;
        portions.add(0,portion);
        predictions.clear();
        dirty=true;
        note="";
    }
    private void chooseInstead(String seed) {
        FoodPicker picker=new FoodPicker(ui,p->{
            clearAutomatic();
            portions.add(0,p);
            dirty=true;
            note="";
            predictions.clear();
            render();
        });
        if (catalog!=null) picker.search(catalog,seed); else picker.custom(seed);
    }
    private void photoEstimate(LinearLayout parent) {
        Foods.Portion p=portions.get(0);
        Foods.Food f=p.food;
        LinearLayout card=ui.column();
        card.setBackground(ui.box(0xFFE3F6EE,19));
        ui.pad(card,14,13,14,13);
        ui.gap(parent,12);
        ui.add(card,ui.text("PHOTO ESTIMATE  ·  "+autoLabel,12,GREEN,true));
        ui.gap(card,5);
        ui.add(card,ui.text(f.name,19,INK,true));
        ui.gap(card,5);
        boolean unit=f.grams>0 && !f.serving.isEmpty();
        String size=autoLabel.equals("Previous meal")?Foods.amount(p.grams)+" g from your saved photo":
                unit?"1 "+f.serving+" ≈ "+Foods.amount(f.grams)+" g":"100 g reference portion";
        ui.add(card,ui.text("Assumed "+size+". Photo cannot measure weight.",14,MUTED,false));
        ui.gap(card,8);
        ui.add(card,ui.text(Foods.metrics(p.kcal(),p.protein()),17,GREEN,true));
        ui.gap(card,10);
        LinearLayout actions=ui.row();
        ui.put(actions,ui.button("Edit portion",false,()->new FoodPicker(ui,chosen->{
            portions.set(0,chosen);
            autoLabel="";
            predictions.clear();
            dirty=true;
            render();
        }).portion(f,p)),0,WRAP,1);
        ui.space(actions,6);
        ui.put(actions,ui.button("Change food",false,()->chooseInstead("")),0,WRAP,1);
        ui.add(card,actions);
        ui.add(parent,card);
    }
    // A replacement photo replaces only the previous unconfirmed estimate.
    // Saved foods and manually corrected quantities are never silently overwritten.
    void applyAnalysis(MealPhoto.Result result,String status) {
        clearAutomatic();
        predictions.clear();
        predictions.addAll(result.names);
        note=status;
        if (result.portion!=null && portions.isEmpty()) {
            autoLabel=result.label;
            portions.add(result.portion);
            note="";
        } else if (result.portion!=null) {
            note="Existing foods kept. Use Add food for anything else.";
        } else if (note.isEmpty()) {
            note=predictions.isEmpty()?"No clear match. Choose a food or search below.":
                    "Check the dish before adding it. No estimate has been added yet.";
        }
        dirty=true;
        render();
    }
    private void portionRow(LinearLayout panel,int index) {
        Foods.Portion portion=portions.get(index);
        LinearLayout row=ui.row();
        row.setBackground(ui.box(WHITE,15));
        ui.pad(row,12,10,8,10);
        LinearLayout details=ui.column();
        ui.add(details,ui.text(portion.food.name,16,INK,true));
        ui.add(details,ui.text(portion.details(),13,MUTED,false));
        ui.put(row,details,0,WRAP,1);
        TextView edit=ui.text("Edit",14,PURPLE,true);
        ui.pad(edit,12,10,8,10);
        ui.put(row,edit,WRAP,WRAP,0);
        row.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(portion.food.name)
                .setItems(new String[]{"Change portion","Replace food","Remove item"},(d,which)->{
                    FoodPicker picker=new FoodPicker(ui,chosen->{
                        portions.set(index,chosen);
                        dirty=true;
                        render();
                    });
                    if (which==0) picker.portion(portion.food,portion);
                    else if (which==1 && catalog!=null) picker.search(catalog,"");
                    else if (which==1) picker.custom("");
                    else { portions.remove(index); dirty=true; render(); }
                }).show());
        ui.add(panel,row);
        ui.gap(panel,7);
    }
    private void search(String seed) {
        FoodPicker picker=new FoodPicker(ui,item->{
            portions.add(item);
            if (preview!=null && !busy) { note=""; predictions.clear(); }
            dirty=true;
            render();
        });
        if (catalog!=null) picker.search(catalog,seed);
        else if (catalogError) picker.custom(seed);
        else Toast.makeText(this,"Loading food list",Toast.LENGTH_SHORT).show();
    }

    private void choosePhoto() {
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(picker,PICK); }
        catch (ActivityNotFoundException missing) { message("Photo picker unavailable. Try Take photo."); }
    }
    private void takePhoto() {
        if (checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA);
            return;
        }
        pending=PhotoProvider.uri(UUID.randomUUID().toString());
        try {
            if (!PhotoProvider.file(this,pending).createNewFile()) throw new IOException("Camera busy");
            Intent camera=new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT,pending);
            camera.setClipData(ClipData.newRawUri("Meal capture",pending));
            camera.addFlags(GRANT);
            startActivityForResult(camera,CAPTURE);
        } catch (IOException | RuntimeException unavailable) {
            removeCapture(pending);
            pending=null;
            message("Camera unavailable. Choose a photo or add a food.");
        }
    }
    private void message(String text) { note=text; render(); }
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] results) {
        super.onRequestPermissionsResult(code,permissions,results);
        if (code==CAMERA && results.length>0 && results[0]==PackageManager.PERMISSION_GRANTED) takePhoto();
        else message("Camera permission off. Choose a photo or add a food.");
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request==PICK && result==RESULT_OK && data!=null && data.getData()!=null) {
            process(data.getData(),null,false);
        } else if (request==CAPTURE && pending!=null) {
            Uri source=pending;
            pending=null;
            revokeUriPermission(source,GRANT);
            if (result!=RESULT_OK) { removeCapture(source); return; }
            Bitmap thumbnail=data==null?null:data.getParcelableExtra("data");
            process(source,thumbnail,true);
        }
    }
    private void removeCapture(Uri source) {
        revokeUriPermission(source,GRANT);
        PhotoProvider.file(this,source).delete();
    }
    private void process(Uri source,Bitmap fallback,boolean capture) {
        busy=true;
        note="";
        predictions.clear();
        render();
        worker.execute(()->{
            try {
                Bitmap bitmap;
                try { bitmap=source==null?fallback:MealPhoto.read(this,source); }
                catch (IOException | RuntimeException badImage) {
                    if (fallback==null) throw badImage;
                    bitmap=fallback;
                }
                final Bitmap image=bitmap;
                byte[] jpeg=MealPhoto.compress(image);
                MealPhoto.Result matches;
                String status="";
                try {
                    Foods.Portion previous=log.previousPortion(jpeg,id);
                    if (previous!=null) {
                        matches=new MealPhoto.Result();
                        matches.portion=previous;
                        matches.label="Previous meal";
                        matches.names.add(previous.food.name);
                    } else matches=MealPhoto.classify(getAssets(),image,catalog);
                } catch (IOException | RuntimeException | LinkageError unavailable) {
                    matches=new MealPhoto.Result();
                    status="Food recognition unavailable. Use Add food to search.";
                }
                final MealPhoto.Result result=matches;
                final String message=status;
                runOnUiThread(()->{
                    if (isDestroyed() || isFinishing()) return;
                    photo=jpeg;
                    preview=image;
                    busy=false;
                    applyAnalysis(result,message);
                });
            } catch (IOException | RuntimeException problem) {
                runOnUiThread(()->{
                    if (isDestroyed() || isFinishing()) return;
                    busy=false;
                    message("Could not read that photo. Choose another or add a food.");
                });
            } finally { if (capture) removeCapture(source); }
        });
    }
    private void save() {
        if (saved || busy || portions.isEmpty()) return;
        String name=portions.get(0).food.name;
        if (portions.size()==2) name+=" + "+portions.get(1).food.name;
        else if (portions.size()>2) name+=" + "+(portions.size()-1)+" more";
        try {
            log.saveMeal(id,day,name,portions,photo,editing);
            saved=true;
            finish();
        } catch (RuntimeException problem) {
            Toast.makeText(this,"Could not save this meal. Check storage and retry.",Toast.LENGTH_LONG).show();
        }
    }
    private void delete() {
        new AlertDialog.Builder(this).setTitle("Delete meal and photo?")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                    log.delete(id);
                    finish();
                }).show();
    }
    @Override public void onBackPressed() {
        if (!dirty && !busy) { finish(); return; }
        new AlertDialog.Builder(this).setTitle("Discard meal changes?")
                .setNegativeButton("Keep editing",null).setPositiveButton("Discard",(d,w)->finish()).show();
    }
}
