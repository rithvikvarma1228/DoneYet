package app.doneyet;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.DisplayMetrics;
import android.util.Log;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;

public class Goals extends AppWidgetProvider {
    private static final String TOGGLE = "app.doneyet.TOGGLE";
    private static final String COMPLETE = "app.doneyet.COMPLETE";

    private static SharedPreferences preferences(Context c) {
        return c.getSharedPreferences("widget", Context.MODE_PRIVATE);
    }

    private static PendingIntent tap(Context c, int widget, String goal, String date) {
        Intent intent = new Intent(c, Goals.class)
            .setAction(goal.isEmpty() ? TOGGLE : COMPLETE)
            .setData(Uri.parse("doneyet://widget/" + widget + "/" + goal))
            .putExtra("widget", widget).putExtra("id", goal).putExtra("date", date);
        return PendingIntent.getBroadcast(c, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    @Override public void onReceive(Context c, Intent intent) {
        String action = intent.getAction();
        if (!TOGGLE.equals(action) && !COMPLETE.equals(action)) {
            super.onReceive(c, intent);
            return;
        }
        try {
            JSONObject request = new JSONObject();
            if (TOGGLE.equals(action)) {
                String key = "list" + intent.getIntExtra("widget", -1);
                SharedPreferences prefs = preferences(c);
                prefs.edit().putBoolean(key, !prefs.getBoolean(key, false)).apply();
            } else {
                request.put("action", "progress").put("n", Integer.MAX_VALUE)
                    .put("date", intent.getStringExtra("date")).put("id", intent.getStringExtra("id"));
            }
            JSONObject result = new JSONObject(Store.change(c, request));
            if (result.optBoolean("changed")) Store.change(c, new JSONObject());
        } catch (Exception e) {
            Log.e("DoneYet", "Widget action failed", e);
        }
    }

    @Override public void onUpdate(Context c, AppWidgetManager manager, int[] ids) {
        try {
            Store.change(c, new JSONObject());
        } catch (Exception e) {
            Log.e("DoneYet", "Could not refresh widget", e);
        }
    }

    @Override public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor editor = preferences(c).edit();
        for (int id : ids) editor.remove("list" + id);
        editor.apply();
    }

    static void update(Context c, JSONObject data) {
        try {
            AppWidgetManager manager = AppWidgetManager.getInstance(c);
            int[] ids = manager.getAppWidgetIds(new ComponentName(c, Goals.class));
            Bitmap picture = null;
            String description = null;
            for (int id : ids) {
                String date = data.getString("date");
                PendingIntent toggle = tap(c, id, "", date);
                RemoteViews view;
                if (preferences(c).getBoolean("list" + id, false)) {
                    view = new RemoteViews(c.getPackageName(), R.layout.goals);
                    view.setOnClickPendingIntent(R.id.status, toggle);
                    JSONArray goals = Store.rows(data);
                    view.removeAllViews(R.id.list);
                    for (int j = 0; j < Math.min(5, goals.length()); j++) {
                        JSONObject g = goals.getJSONObject(j);
                        boolean complete = g.getInt("n") >= g.getInt("target");
                        RemoteViews row = new RemoteViews(c.getPackageName(), R.layout.goal);
                        row.setTextViewText(R.id.item, (complete ? "✓  " : "○  ") + g.getString("title")
                            + "   " + g.getInt("n") + "/" + g.getInt("target"));
                        if (!complete && !Store.linked(data, g)) {
                            row.setOnClickPendingIntent(R.id.item, tap(c, id, g.getString("id"), date));
                        }
                        view.addView(R.id.list, row);
                    }
                } else {
                    if (picture == null) {
                        History.Day[] days = History.read(data);
                        int missed = 0, complete = 0;
                        for (History.Day d : days) {
                            if (d == History.Day.MISSED) missed++;
                            if (d == History.Day.COMPLETE) complete++;
                        }
                        description = "Last 140 days. " + complete + " complete, " + missed
                            + " missed. Tap for today’s checklist.";
                        DisplayMetrics screen = c.getResources().getDisplayMetrics();
                        int width = Math.min(1024, Math.min(screen.widthPixels, screen.heightPixels));
                        picture = History.render(days, width);
                    }
                    view = new RemoteViews(c.getPackageName(), R.layout.history);
                    view.setImageViewBitmap(R.id.history, picture);
                    view.setContentDescription(R.id.history, description);
                    view.setOnClickPendingIntent(R.id.history, toggle);
                }
                manager.updateAppWidget(id, view);
            }
        } catch (Exception e) {
            // A launcher failure must not block the app from saving progress.
            Log.e("DoneYet", "Unable to render widget", e);
        }
    }
}
