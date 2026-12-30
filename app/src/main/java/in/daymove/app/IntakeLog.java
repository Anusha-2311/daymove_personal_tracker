package in.daymove.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Meal edits replace a single row, including its private photo, in one SQLite transaction. */
final class IntakeLog extends SQLiteOpenHelper {
    static final class Total {
        final double kcal, protein;
        final long ml;
        final int meals;
        Total(double kcal,double protein,long ml,int meals) {
            this.kcal=kcal;
            this.protein=protein;
            this.ml=ml;
            this.meals=meals;
        }
        String foodText() { return Foods.metrics(kcal,protein); }
    }
    static final class Entry {
        final String id, time, name, parts;
        final LocalDate date;
        final int ml;
        final double kcal,protein;
        final byte[] photo;
        Entry(Cursor cursor,boolean image) {
            id=cursor.getString(0);
            date=LocalDate.parse(cursor.getString(1));
            time=cursor.getString(2);
            name=cursor.getString(3);
            parts=cursor.getString(4);
            kcal=cursor.getDouble(5);
            protein=cursor.getDouble(6);
            ml=cursor.getInt(7);
            photo=image?cursor.getBlob(8):null;
        }
    }

    private static final String COLUMNS="id,day,at_time,name,parts,kcal,protein,ml";
    private static final String SUM="SUM(kcal), SUM(protein), SUM(ml), SUM(CASE WHEN ml=0 THEN 1 ELSE 0 END)";
    private static final DateTimeFormatter TIME=DateTimeFormatter.ofPattern("HH:mm",Locale.US);
    private static IntakeLog instance;
    static synchronized IntakeLog get(Context context) {
        if (instance==null) instance=new IntakeLog(context.getApplicationContext());
        return instance;
    }
    private IntakeLog(Context context) { super(context,"intake.db",null,1); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE intake (id TEXT PRIMARY KEY, day TEXT NOT NULL, at_time TEXT NOT NULL, "
                +"name TEXT NOT NULL, parts TEXT NOT NULL, kcal REAL NOT NULL, protein REAL NOT NULL, "
                +"ml INTEGER NOT NULL CHECK(ml>=0), photo BLOB)");
        db.execSQL("CREATE INDEX intake_day ON intake(day)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {
        throw new IllegalStateException("Unsupported intake schema "+oldVersion);
    }
    private static ContentValues create(String id,LocalDate date,String time,String name) {
        ContentValues v=new ContentValues();
        v.put("id",id);
        v.put("day",date.toString());
        v.put("at_time",time);
        v.put("name",name);
        return v;
    }
    String addWater(LocalDate day,int ml) {
        if (ml<1 || ml>10000) throw new IllegalArgumentException("Invalid amount");
        String id=UUID.randomUUID().toString();
        ContentValues v=create(id,day,TIME.format(LocalTime.now()),"Water");
        v.put("parts","[]");
        v.put("kcal",0);
        v.put("protein",0);
        v.put("ml",ml);
        getWritableDatabase().insertOrThrow("intake",null,v);
        return id;
    }
    void updateWater(String id,int amount) {
        if (amount<1 || amount>10000) throw new IllegalArgumentException("Invalid amount");
        ContentValues v=new ContentValues();
        v.put("ml",amount);
        if (getWritableDatabase().update("intake",v,"id=? AND ml>0",new String[]{id})!=1)
            throw new IllegalStateException("Water entry missing");
    }
    void saveMeal(String id,LocalDate date,String name,List<Foods.Portion> portions,byte[] jpeg,boolean editing) {
        if (portions.isEmpty()) throw new IllegalArgumentException("Add at least one food");
        ContentValues v=create(id,date,TIME.format(LocalTime.now()),name);
        v.put("parts",Foods.encode(portions));
        v.put("kcal",Foods.kcal(portions));
        v.put("protein",Foods.protein(portions));
        v.put("ml",0);
        v.put("photo",jpeg);
        SQLiteDatabase db=getWritableDatabase();
        if (editing) {
            v.remove("at_time");
            if (db.update("intake",v,"id=? AND ml=0",new String[]{id})!=1)
                throw new IllegalStateException("Meal removed");
        } else {
            db.insertOrThrow("intake",null,v);
        }
    }
    // Reuse the last saved quantity only for the identical reduced photo and a single item.
    // No extra image copy or database migration is needed.
    Foods.Portion previousPortion(byte[] jpeg,String exceptId) {
        if (jpeg==null || jpeg.length==0) return null;
        String query="SELECT parts FROM intake WHERE ml=0 AND id<>? AND length(photo)=? "
                +"AND photo=? ORDER BY rowid DESC LIMIT 1";
        try (android.database.sqlite.SQLiteStatement sql=getReadableDatabase().compileStatement(query)) {
            sql.bindString(1,exceptId);
            sql.bindLong(2,jpeg.length);
            sql.bindBlob(3,jpeg);
            List<Foods.Portion> foods=Foods.decode(sql.simpleQueryForString());
            return foods.size()==1?foods.get(0):null;
        } catch (android.database.sqlite.SQLiteException | org.json.JSONException | IllegalArgumentException unavailable) {
            return null;
        }
    }
    void delete(String id) { getWritableDatabase().delete("intake","id=?",new String[]{id}); }
    Entry entry(String id) {
        try (Cursor c=getReadableDatabase().rawQuery("SELECT "+COLUMNS+",photo FROM intake WHERE id=?",new String[]{id})) {
            return c.moveToFirst()?new Entry(c,true):null;
        }
    }
    List<Entry> entries(LocalDate day) {
        List<Entry> rows=new ArrayList<>();
        try (Cursor c=getReadableDatabase().rawQuery("SELECT "+COLUMNS+" FROM intake WHERE day=? ORDER BY at_time DESC,rowid DESC",
                new String[]{day.toString()})) {
            while (c.moveToNext()) rows.add(new Entry(c,false));
        }
        return rows;
    }
    private static Total read(Cursor c) {
        return new Total(c.getDouble(0),c.getDouble(1),c.getLong(2),c.getInt(3));
    }
    Total total(LocalDate day) {
        try (Cursor c=getReadableDatabase().rawQuery("SELECT "+SUM+" FROM intake WHERE day=?",new String[]{day.toString()})) {
            c.moveToFirst();
            return read(c);
        }
    }
    Map<LocalDate,Total> history() {
        Map<LocalDate,Total> result=new HashMap<>();
        try (Cursor c=getReadableDatabase().rawQuery("SELECT "+SUM+",day FROM intake GROUP BY day",null)) {
            while (c.moveToNext()) result.put(LocalDate.parse(c.getString(4)),read(c));
        }
        return result;
    }
}
