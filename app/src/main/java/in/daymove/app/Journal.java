package in.daymove.app;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.time.LocalDate;
import java.util.TreeSet;

final class Journal {
    final SharedPreferences prefs;
    Journal(Context context) {
        prefs=context.getSharedPreferences("daymove.v1", Context.MODE_PRIVATE);
    }

    int steps(LocalDate date) { return prefs.getInt("steps/"+date,0); }
    void enterTotal(LocalDate date,int total) {
        prefs.edit().putInt("steps/"+date,total).apply();
    }

    void sensor(LocalDate date,int raw,int boot) {
        boolean continuous = boot == prefs.getInt("step.boot",-1)
                && date.toString().equals(prefs.getString("step.day",""));
        int total=StepLedger.advance(steps(date),prefs.getInt("step.last",-1),raw,continuous);
        prefs.edit().putString("step.day",date.toString()).putInt("step.last",raw)
                .putInt("step.boot",boot).putInt("steps/"+date,total).apply();
    }

    Session create(LocalDate day) {
        return new Session(day,prefs.getInt("push",10),prefs.getInt("plank",30),
                prefs.getInt("rest",30),prefs.getFloat("weight",0));
    }

    void save(Session s) {
        try {
            JSONObject item=new JSONObject();
            item.put("push",s.pushTarget).put("plank",s.plankTarget).put("rest",s.restSeconds)
                    .put("kg",s.weight).put("index",s.index).put("phase",s.phase)
                    .put("count",s.count).put("elapsed",s.elapsed).put("camera",s.cameraReps)
                    .put("done",new JSONArray(s.done)).put("time",new JSONArray(s.time))
                    .put("reps",new JSONArray(s.reps));
            prefs.edit().putString("workout/"+s.date,item.toString()).apply();
        } catch (JSONException invalid) { throw new IllegalStateException(invalid); }
    }

    Session load(LocalDate day) {
        String json=prefs.getString("workout/"+day,null);
        if (json==null) return null;
        try {
            JSONObject item=new JSONObject(json);
            Session s=new Session(day,item.getInt("push"),item.getInt("plank"),
                    item.getInt("rest"),(float)item.getDouble("kg"));
            s.index=item.getInt("index");
            s.phase=item.getInt("phase");
            s.count=item.getInt("count");
            s.elapsed=item.getLong("elapsed");
            s.cameraReps=item.optInt("camera");
            if (s.index<0 || s.index>s.stages.size() || s.ended() != (s.index==s.stages.size()))
                return null;
            for (int i=0;i<s.done.length;i++) {
                s.done[i]=item.getJSONArray("done").getInt(i);
                s.time[i]=item.getJSONArray("time").getLong(i);
                s.reps[i]=item.getJSONArray("reps").getInt(i);
            }
            return s;
        } catch (JSONException invalid) { return null; }
    }

    TreeSet<LocalDate> days() {
        TreeSet<LocalDate> days=new TreeSet<>();
        for (String key:prefs.getAll().keySet()) {
            if (key.startsWith("workout/") || key.startsWith("steps/"))
                days.add(LocalDate.parse(key.substring(key.indexOf('/')+1)));
        }
        return days;
    }
}
