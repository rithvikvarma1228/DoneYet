package app.doneyet;

import android.app.*;
import android.content.*;
import java.io.*;
import java.net.*;
import java.time.*;
import java.util.*;
import org.json.*;

class Store {
  static String day() {
    return LocalDate.now().toString();
  }

  static JSONObject load(Context c) throws Exception {
    String raw = c.getSharedPreferences("local", 0).getString("data", null);
    JSONObject s;
    if (raw == null) {
      s =
          new JSONObject(
              "{days:{},templates:[],solved:{},ideas:[],user:'',review:'22:00',delay:15}");
      // IDs 1 and 2 belonged to the retired starter goals.
      String[] items = {
        "Solve LeetCode problems|Coding|19:00",
        "Evening workout|Fitness|18:00",
        "Read 10 pages|Learning|21:00"
      };
      for (int j = 0; j < items.length; j++) {
        String[] v = items[j].split("[|]");
        s.getJSONArray("templates")
            .put(
                new JSONObject()
                    .put("title", v[0])
                    .put("cat", v[1])
                    .put("time", v[2])
                    .put("id", j == 0 ? "0" : String.valueOf(j + 2))
                    .put("target", j == 0 ? 3 : 1)
                    .put("daily", true)
                    .put("auto", j == 0)
                    .put("n", 0));
      }
    } else s = new JSONObject(raw);
    String d = day();
    if (!d.equals(s.optString("date"))) {
      s.put("date", d).put("events", new JSONObject());
      if (!s.getJSONObject("days").has(d))
        s.getJSONObject("days").put(d, new JSONArray(s.getJSONArray("templates").toString()));
    }
    if (!s.optBoolean("starterCleanup")) {
      removeRetired(c, s.getJSONArray("templates"));
      removeRetired(c, rows(s));
      s.put("starterCleanup", true);
    }
    return s.put("now", LocalTime.now().toString().substring(0, 5))
        .put("alerts", c.getSystemService(NotificationManager.class).areNotificationsEnabled())
        .put("ready", true);
  }

  // Leave history, user-created goals and renamed starters alone.
  static void removeRetired(Context c, JSONArray list) throws Exception {
    for (int i = list.length() - 1; i >= 0; i--) {
      JSONObject g = list.getJSONObject(i);
      String id = g.optString("id"), title = g.optString("title");
      if (("1".equals(id) && "Shoot a motovlog".equals(title))
          || ("2".equals(id) && "Edit ride footage".equals(title))) {
        c.getSystemService(NotificationManager.class).cancel((id + g.optString("time")).hashCode());
        list.remove(i);
      }
    }
  }

  static JSONArray rows(JSONObject s) throws Exception {
    return s.getJSONObject("days").getJSONArray(s.getString("date"));
  }

  static boolean linked(JSONObject s, JSONObject g) {
    return (g.optBoolean("auto") || Developer.git(g))
        && !s.optString(Developer.provider(g)).isEmpty();
  }

  static void save(Context c, JSONObject s) throws Exception {
    JSONArray a = rows(s);
    for (int j = 0; j < a.length(); j++) {
      JSONObject g = a.getJSONObject(j);
      if (linked(s, g)) g.put("n", Developer.count(s, Developer.provider(g), s.getString("date")));
      if (g.getInt("n") < g.getInt("target")) g.remove("finished");
      else if (!g.has("finished") && !linked(s, g) && g.optBoolean("logged"))
        g.put("finished", LocalTime.now().toSecondOfDay() / 60);
      g.remove("logged");
    }
    Alarm.schedule(c, s);
    c.getSharedPreferences("local", 0).edit().putString("data", s.toString()).apply();
    Goals.update(c, s);
    YearWidget.update(c, s);
  }

  static synchronized String change(Context c, JSONObject b) throws Exception {
    JSONObject s = load(c);
    if (b.has("date") && !day().equals(b.getString("date")))
      return s.put("changed", true).toString();
    String act = b.optString("action"), id = b.optString("id");
    JSONArray a = rows(s), templates = s.getJSONArray("templates");
    JSONObject g = null;
    int index = -1;
    for (int j = 0; j < a.length(); j++)
      if (id.equals(a.getJSONObject(j).getString("id"))) {
        g = a.getJSONObject(j);
        index = j;
      }
    if (b.has("ideas")) s.put("ideas", b.getJSONArray("ideas"));
    if (act.equals("settings")) {
      for (String key :
          new String[] {"ride", "review", "calls", "delay", "light", "speak", "fullScreen"})
        if (b.has(key)) s.put(key, b.get(key));
    }
    if (act.equals("accounts")) {
      Developer.account(s, Developer.LC, b.getString("user"));
      Developer.account(s, Developer.GH, b.getString("github"));
    }
    // A notification is keyed by the old time. Cancel it before changing the schedule.
    if (g != null
        && (act.equals("edit")
            || act.equals("delete")
            || act.equals("schedule")
            || act.equals("skip")))
      c.getSystemService(NotificationManager.class).cancel((id + g.getString("time")).hashCode());
    if (act.equals("schedule") && g != null) {
      g.put("time", b.getString("time"));
      for (int i = 0; i < templates.length(); i++) {
        JSONObject t = templates.getJSONObject(i);
        if (id.equals(t.optString("id"))) t.put("time", b.getString("time"));
      }
    }
    if (act.equals("edit") || act.equals("delete")) {
      for (int j = templates.length() - 1; j >= 0; j--)
        if (id.equals(templates.getJSONObject(j).optString("id"))) templates.remove(j);
      if (act.equals("delete")) {
        if (index >= 0) a.remove(index);
      } else {
        JSONObject t =
            new JSONObject()
                .put("n", 0)
                .put("id", g == null ? UUID.randomUUID().toString() : id)
                .put("target", Math.max(1, b.getInt("target")));
        for (String key : new String[] {"title", "time", "cat", "auto", "daily"})
          t.put(key, b.get(key));
        t.put("github", b.optBoolean("github"));
        if (t.getBoolean("daily")) templates.put(t);
        JSONObject row = new JSONObject(t.toString());
        if (g == null) a.put(row);
        else {
          row.put("n", Math.min(g.getInt("n"), t.getInt("target"))).put("checks", g.opt("checks"));
          if (g.has("finished")) row.put("finished", g.get("finished"));
          a.put(index, row);
        }
      }
    }
    if (g != null) {
      if (act.equals("progress") && !linked(s, g)) {
        g.put("logged", true).put("n", Math.min(g.getInt("target"), Math.max(0, b.getInt("n"))));
        g.remove("skip");
      }
      if (b.has("checks")) g.put("checks", b.get("checks"));
      if (act.equals("skip")) {
        if (b.optString("time").isEmpty()) g.put("skip", b.get("reason"));
        else {
          g.remove("skip");
          g.put("time", b.getString("time")).put("reason", b.get("reason"));
        }
      }
    }
    save(c, s);
    return s.toString();
  }
}
