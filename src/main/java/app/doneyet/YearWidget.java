package app.doneyet;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.net.Uri;
import android.util.*;
import android.widget.RemoteViews;
import java.time.*;
import java.util.*;
import org.json.*;

public class YearWidget extends AppWidgetProvider {
  static final String ACTION = "app.doneyet.YEAR";

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("pixels", 0);
  }

  static List<String> filters(JSONObject s, int year) throws Exception {
    TreeSet<String> categories = new TreeSet<>();
    JSONObject dates = s.getJSONObject("days");
    for (Iterator<String> it = dates.keys(); it.hasNext(); ) {
      String date = it.next();
      if (!date.startsWith(year + "-")) continue;
      JSONArray rows = dates.getJSONArray(date);
      for (int j = 0; j < rows.length(); j++)
        categories.add(rows.getJSONObject(j).getString("cat"));
    }
    categories.add("");
    return new ArrayList<>(categories);
  }

  static int current() {
    return LocalDate.now().getYear();
  }

  static void update(Context c, JSONObject s) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    for (int id : m.getAppWidgetIds(new ComponentName(c, YearWidget.class))) render(c, id, s);
  }

  static void render(Context c, int id, JSONObject s) {
    try {
      int year = prefs(c).getInt("year" + id, current());
      String cat = prefs(c).getString("cat" + id, "");
      if (!cat.isEmpty() && !filters(s, year).contains(cat)) cat = "";
      RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.year_grid);
      v.setTextViewText(R.id.year, "" + year);
      v.setTextViewText(R.id.filter, (cat.isEmpty() ? "All goals" : cat) + "  ↻");
      for (int button : new int[] {R.id.prev, R.id.next, R.id.filter, R.id.year}) {
        Intent i =
            new Intent(c, YearWidget.class)
                .setAction(ACTION)
                .setData(Uri.parse("doneyet://year/" + id + "/" + button))
                .putExtra("id", id)
                .putExtra("button", button);
        v.setOnClickPendingIntent(
            button,
            PendingIntent.getBroadcast(
                c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
      }
      Intent open =
          new Intent(c, Setup.class)
              .setAction(ACTION)
              .putExtra("year", year)
              .putExtra("filter", cat)
              .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
      v.setOnClickPendingIntent(
          R.id.grid,
          PendingIntent.getActivity(
              c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
      DisplayMetrics metrics = c.getResources().getDisplayMetrics();
      v.setImageViewBitmap(
          R.id.grid,
          Pixels.render(
              s, year, cat, Math.min(1024, Math.min(metrics.widthPixels, metrics.heightPixels))));
      AppWidgetManager.getInstance(c).updateAppWidget(id, v);
    } catch (Exception e) {
      Log.e("DoneYet", "Widget refresh failed", e);
    }
  }

  @Override
  public void onReceive(Context c, Intent i) {
    if (!ACTION.equals(i.getAction())) {
      super.onReceive(c, i);
      return;
    }
    try {
      int id = i.getIntExtra("id", -1), button = i.getIntExtra("button", 0);
      JSONObject s = Store.load(c);
      SharedPreferences p = prefs(c);
      int y = p.getInt("year" + id, current());
      if (button == R.id.filter) {
        List<String> options = filters(s, y);
        int next = (options.indexOf(p.getString("cat" + id, "")) + 1) % options.size();
        p.edit().putString("cat" + id, options.get(next)).apply();
      } else {
        int year =
            button == R.id.year
                ? current()
                : Math.max(1970, Math.min(current(), y + (button == R.id.prev ? -1 : 1)));
        SharedPreferences.Editor edit = p.edit().remove("cat" + id);
        if (year == current()) edit.remove("year" + id);
        else edit.putInt("year" + id, year);
        edit.apply();
      }
      render(c, id, s);
    } catch (Exception e) {
      Log.e("DoneYet", "Widget action", e);
    }
  }

  @Override
  public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
    try {
      Store.change(c, new JSONObject());
    } catch (Exception e) {
      Log.e("DoneYet", "Widget", e);
    }
  }

  @Override
  public void onDeleted(Context c, int[] ids) {
    for (int id : ids) prefs(c).edit().remove("cat" + id).remove("year" + id).apply();
  }
}
