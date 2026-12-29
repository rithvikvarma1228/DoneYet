package app.doneyet;

import java.time.*;
import java.util.*;
import org.json.*;

/** Uses only prior days. A small prior keeps short runs from implying certainty. */
final class Patterns {
  static final int WINDOW = 56;

  static final class Sample {
    int hits, tries;

    void add(boolean ok) {
      tries++;
      if (ok) hits++;
    }

    int percent() {
      return tries == 0 ? -1 : Math.round(100f * hits / tries);
    }

    double estimate() {
      return (hits + 1.0) / (tries + 2);
    }

    String ratio() {
      return tries == 0 ? "No records" : hits + " of " + tries;
    }
  }

  static final class Habit {
    final Sample[] slots = new Sample[24];
    final ArrayList<Integer> completions = new ArrayList<>();
    final Sample all = new Sample();
    String suggestion, why;

    Habit() {
      for (int i = 0; i < 24; i++) slots[i] = new Sample();
    }

    void observe(JSONObject g) {
      boolean ok = done(g);
      all.add(ok);
      slots[LocalTime.parse(g.optString("time")).getHour()].add(ok);
      if (ok && g.has("finished")) completions.add(g.optInt("finished"));
    }

    void fit(JSONObject g) {
      if (all.tries < 5) {
        why = "Learning your routine · " + all.tries + " of 5 days";
        return;
      }
      LocalTime t = LocalTime.parse(g.optString("time"));
      int current = t.getHour(), best = current;
      for (int h = 0; h < 24; h++)
        if (slots[h].tries >= 4 && slots[h].estimate() > slots[best].estimate()) best = h;
      Sample now = slots[current], alt = slots[best];
      if (now.tries >= 3 && alt.estimate() - now.estimate() >= .12) {
        suggestion = LocalTime.of(best, t.getMinute()).toString();
        why =
            "You finished "
                + alt.ratio()
                + " days in that hour, versus "
                + now.ratio()
                + " in your current hour.";
      } else if (completions.size() >= 5) {
        Collections.sort(completions);
        int median = completions.get(completions.size() / 2);
        int proposed = Math.max(0, median / 15 * 15 - 15);
        if (Math.abs(t.toSecondOfDay() / 60 - proposed) >= 30) {
          suggestion = LocalTime.ofSecondOfDay(proposed * 60).toString();
          why =
              "Based on "
                  + completions.size()
                  + " logged finishes. Your median finish is "
                  + LocalTime.ofSecondOfDay(median * 60)
                  + ".";
        }
      }
      if (suggestion == null) why = "No clear reason to change this time yet.";
    }
  }

  final Sample consistency = new Sample(),
      perfect = new Sample(),
      recovery = new Sample(),
      punctual = new Sample();
  final Map<String, Habit> habits = new LinkedHashMap<>();
  int recent, previous, streak, best;

  static boolean done(JSONObject g) {
    return g.optInt("n") >= g.optInt("target", 1);
  }

  Patterns(JSONObject s) throws JSONException {
    LocalDate today = LocalDate.parse(s.getString("date"));
    JSONArray rows = s.getJSONObject("days").getJSONArray(today.toString());
    for (int i = 0; i < rows.length(); i++) {
      JSONObject g = rows.getJSONObject(i);
      if (g.optBoolean("daily")) habits.put(g.getString("id"), new Habit());
    }
    boolean missed = false;
    for (int d = WINDOW; d >= 0; d--) {
      JSONArray day = s.getJSONObject("days").optJSONArray(today.minusDays(d).toString());
      if (day == null || day.length() == 0) {
        missed = false;
        if (d > 0) streak = 0;
        continue;
      }
      boolean full = true;
      for (int i = 0; i < day.length(); i++) {
        JSONObject g = day.getJSONObject(i);
        boolean ok = done(g);
        full &= ok;
        if (ok && d < 7) recent++;
        else if (ok && d < 14) previous++;
        if (d == 0) continue;
        consistency.add(ok);
        if (ok && g.has("finished"))
          punctual.add(
              g.optInt("finished") <= LocalTime.parse(g.getString("time")).toSecondOfDay() / 60);
        Habit h = habits.get(g.getString("id"));
        if (h != null) h.observe(g);
      }
      if (full) streak++;
      else if (d > 0) streak = 0;
      best = Math.max(best, streak);
      if (d > 0) {
        perfect.add(full);
        if (missed) recovery.add(full);
        missed = !full;
      }
    }
    // A streak continues through older history, even though forecasts use eight weeks.
    if (streak >= WINDOW) {
      for (int offset = WINDOW + 1; ; offset++) {
        JSONArray old = s.getJSONObject("days").optJSONArray(today.minusDays(offset).toString());
        if (History.status(old, false) != History.Day.COMPLETE) break;
        streak++;
      }
    }
    for (int i = 0; i < rows.length(); i++) {
      JSONObject g = rows.getJSONObject(i);
      Habit h = habits.get(g.getString("id"));
      if (h != null) h.fit(g);
    }
  }
}
