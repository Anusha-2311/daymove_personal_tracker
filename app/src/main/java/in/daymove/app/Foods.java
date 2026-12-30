package in.daymove.app;

import android.content.res.AssetManager;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/** Nutrient values always come from the local catalog or a user's own entry. */
final class Foods {
    static final class Food {
        final String id, name, serving, key;
        final double energy, protein, grams;
        Food(String id,String name,double energy,double protein,String serving,double grams) {
            this.id=id;
            this.name=name;
            this.energy=energy;
            this.protein=protein;
            this.serving=serving;
            this.grams=grams;
            this.key=normalize(name);
        }
        String source() {
            if (id.isEmpty()) return "Custom";
            return (Character.isDigit(id.charAt(0))?"USDA ":"INDB ")+id;
        }
        String base() { return metrics(energy,protein)+" per 100 g"; }
    }

    static final class Portion {
        final Food food;
        final double grams;
        Portion(Food food,double grams) {
            if (food.name.trim().isEmpty() || !(grams>0 && grams<=10000)
                    || !(food.energy>=0 && food.energy<=1000) || !(food.protein>=0 && food.protein<=100))
                throw new IllegalArgumentException("Check food and portion");
            this.food=food;
            this.grams=grams;
        }
        double kcal() { return food.energy*grams/100; }
        double protein() { return food.protein*grams/100; }
        String details() { return amount(grams)+" g  ·  "+metrics(kcal(),protein()); }
    }

    static String amount(double value) {
        String rounded=String.format(Locale.US,"%.1f",value);
        return rounded.endsWith(".0")?rounded.substring(0,rounded.length()-2):rounded;
    }
    static String metrics(double kcal,double protein) {
        return Math.round(kcal)+" kcal  ·  "+amount(protein)+" g protein";
    }
    static double kcal(List<Portion> items) {
        double sum=0;
        for (Portion p:items) sum+=p.kcal();
        return sum;
    }
    static double protein(List<Portion> items) {
        double sum=0;
        for (Portion p:items) sum+=p.protein();
        return sum;
    }
    static String encode(List<Portion> items) {
        JSONArray data=new JSONArray();
        try {
            for (Portion p:items) {
                Food f=p.food;
                data.put(new JSONObject().put("id",f.id).put("name",f.name).put("kcal100",f.energy)
                        .put("protein100",f.protein).put("unit",f.serving).put("unitG",f.grams).put("g",p.grams));
            }
        } catch (JSONException invalid) { throw new IllegalArgumentException(invalid); }
        return data.toString();
    }
    static List<Portion> decode(String saved) throws JSONException {
        JSONArray data=new JSONArray(saved);
        List<Portion> items=new ArrayList<>();
        for (int i=0;i<data.length();i++) {
            JSONObject row=data.getJSONObject(i);
            Food food=new Food(row.getString("id"),row.getString("name"),row.getDouble("kcal100"),
                    row.getDouble("protein100"),row.getString("unit"),row.getDouble("unitG"));
            items.add(new Portion(food,row.getDouble("g")));
        }
        return items;
    }

    private static final Pattern SEPARATORS=Pattern.compile("[^\\p{L}\\p{N}]+");
    static String normalize(String s) {
        return SEPARATORS.matcher(s.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }
    static String lookup(String name) {
        String key=normalize(name);
        switch (key) {
            case "annam": case "steamed rice": return "white rice";
            case "pappu": case "dhal": case "daal": return "dal";
            case "paalu": case "palu": return "milk";
            case "guddu": case "eggs": return "egg";
            case "veg biryani": case "veg biriyani": return "vegetable biryani";
            case "perugu": case "curd": return "plain yogurt";
            case "idly": return "idli";
            case "dosai": case "dosa": return "dosa";
            case "chappathi": case "chapathi": case "chapatti": case "roti": return "chapati";
            case "hyderabadi biryani": case "biriyani": return "biryani";
            case "masala chai": return "chai";
            case "neapolitan pizza": case "new york style pizza": return "pizza";
            default: return key;
        }
    }

    // Only exact names and reviewed aliases can auto-fill. Free-text search also returns
    // ingredients, dry mixes and unrelated dishes, so its first hit isn't a safe default.
    private final Map<String,Food> photoIndex=new HashMap<>();
    Portion estimate(String label) {
        Food f=photoIndex.get(normalize(label));
        if (f==null) return null;
        return new Portion(f,f.grams>0 && !f.serving.isEmpty()?f.grams:100);
    }
    private final List<Food> all=new ArrayList<>();
    private final List<Food> common=new ArrayList<>();
    private static volatile Foods loaded;
    static synchronized Foods catalog(AssetManager assets) throws IOException {
        if (loaded==null) loaded=new Foods(assets);
        return loaded;
    }
    private Foods(AssetManager assets) throws IOException {
        List<String> first=Arrays.asList("168878","ASC144","ASC096","ASC167","173424","171284","173944",
                "BFP148","ASC146","BFP039","171477","171265","BFP044","ASC123","171688","173757");
        try (BufferedReader in=new BufferedReader(new InputStreamReader(assets.open("foods.tsv"),StandardCharsets.UTF_8))) {
            String line;
            while ((line=in.readLine())!=null) {
                String[] f=line.split("\t",-1);
                Food food=new Food(f[0],f[1],Double.parseDouble(f[2]),Double.parseDouble(f[3]),f[4],Double.parseDouble(f[5]));
                all.add(food);
                if (first.contains(food.id)) common.add(food);
            }
        }
        common.sort(Comparator.comparingInt(f->first.indexOf(f.id)));
        Map<String,Food> ids=new HashMap<>();
        for (Food f:all) {
            photoIndex.putIfAbsent(f.key,f);
            ids.put(f.id,f);
        }
        try (BufferedReader in=new BufferedReader(new InputStreamReader(assets.open("photo-matches.txt"),StandardCharsets.UTF_8))) {
            for (String line;(line=in.readLine())!=null;) {
                String[] fields=line.split("\\|");
                Food f=ids.get(fields[0]);
                if (f!=null) for (int i=1;i<fields.length;i++) photoIndex.put(normalize(fields[i]),f);
            }
        }
    }
    List<Food> search(String text) {
        String key=lookup(text);
        if (key.isEmpty()) return common;
        String[] tokens=key.split(" ");
        List<Food> hits=new ArrayList<>();
        for (Food food:all) {
            boolean matches=true;
            for (String token:tokens) if (!food.key.contains(token)) { matches=false; break; }
            if (matches) hits.add(food);
        }
        hits.sort(Comparator.comparingInt((Food f)->{
            if (key.equals("rice")) {
                if (f.id.equals("168878")) return -2;
                if (f.id.equals("169704")) return -1;
            }
            if (key.equals("egg") && f.id.equals("173424")) return -1;
            if (key.equals("milk") && f.id.equals("171265")) return -1;
            if (key.equals("sandwich") && f.key.endsWith(" sandwich")) return -1;
            if (key.equals("chicken") && (f.id.equals("171477") || f.id.equals("ASC240"))) return -1;
            if (f.key.equals(key)) return 0;
            if (f.key.startsWith(key+" ")) return 1;
            if (f.key.startsWith(key)) return 2;
            if (f.key.contains(key)) return 3;
            return 4;
        }).thenComparingInt(f->f.name.length()));
        return hits.subList(0,Math.min(50,hits.size()));
    }
}
