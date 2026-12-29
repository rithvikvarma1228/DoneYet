package app.doneyet;

import android.app.*;
import android.content.*;
import android.media.*;
import android.provider.Settings;
import java.time.*;
import org.json.*;

public class Alarm extends BroadcastReceiver {
  public void onReceive(Context c, Intent i) {
    PendingResult pending = goAsync();
    new Thread(
            () -> {
              try {
                Developer.sync(c, false);
                Store.change(c, new JSONObject());
              } catch (Exception e) {
                android.util.Log.e("DoneYet", "Alarm failed", e);
              } finally {
                pending.finish();
              }
            })
        .start();
  }

  static long at(String time) {
    return LocalDate.now()
        .atTime(LocalTime.parse(time))
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli();
  }

  static void schedule(Context c, JSONObject s) throws Exception {
    long now = System.currentTimeMillis();
    long next =
        LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    if (!s.optString("user").isEmpty() || !s.optString("github").isEmpty()) {
      if (now >= s.optLong("poll")) s.put("poll", now + 900000L);
      next = Math.min(next, s.getLong("poll"));
    }
    if (s.optBoolean("alerts")) {
      JSONArray a = Store.rows(s);
      JSONObject sent = s.getJSONObject("events");
      StringBuilder report = new StringBuilder();
      for (int i = 0; i < a.length(); i++) {
        JSONObject g = a.getJSONObject(i);
        String title = g.getString("title"), key = g.getString("id") + g.getString("time");
        boolean done = g.getInt("n") >= g.getInt("target");
        report
            .append(done ? "✓ " : g.has("skip") ? "Skipped · " : "Incomplete · ")
            .append(title)
            .append("\n");
        if (done || g.has("skip")) {
          c.getSystemService(NotificationManager.class).cancel(key.hashCode());
          continue;
        }
        long due = at(g.getString("time"));
        if (due > now) {
          next = Math.min(next, due);
          continue;
        }
        if (now - due > 5400000L) continue;
        if (Store.linked(s, g) && Developer.waiting(s, Developer.provider(g))) {
          next = Math.min(next, now + 60000L);
          continue;
        }
        boolean stale = Store.linked(s, g) && Developer.stale(s, Developer.provider(g));
        if (!sent.has(key)) {
          show(
              c,
              key.hashCode(),
              title,
              stale
                  ? "Check progress · Sync unavailable"
                  : g.getInt("n") + " / " + g.getInt("target") + " completed");
          sent.put(key, now);
        }
        if (s.optBoolean("calls") && !s.optBoolean("ride") && !sent.has(key + "ring")) {
          long follow = sent.getLong(key) + s.optInt("delay", 15) * 60000L;
          if (follow > now) next = Math.min(next, follow);
          else if (!stale && now >= at("08:00") && now < at("22:00")) {
            ring(c, s, g, key.hashCode());
            sent.put(key + "ring", true);
          }
        }
      }
      long night = at(s.getString("review"));
      if (night > now) next = Math.min(next, night);
      else if (Developer.waiting(s, "github") || Developer.waiting(s, "user"))
        next = Math.min(next, now + 60000L);
      else if (!sent.has("night")) {
        show(c, 121, "Daily review", report.toString());
        sent.put("night", true);
      }
    }
    PendingIntent pi =
        PendingIntent.getBroadcast(c, 1, new Intent(c, Alarm.class), PendingIntent.FLAG_IMMUTABLE);
    c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi);
  }

  static void show(Context c, int id, String title, String text) {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("daily", "Goals and reviews", 3));
    Notification.Builder b =
        new Notification.Builder(c, "daily")
            .setSmallIcon(R.drawable.tick)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(new Notification.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    c, 0, new Intent(c, Setup.class), PendingIntent.FLAG_IMMUTABLE));
    nm.notify(id, b.build());
  }

  static void ring(Context c, JSONObject s, JSONObject goal, int id) throws Exception {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    NotificationChannel channel =
        new NotificationChannel(
            "simulated", "Simulated reminders", NotificationManager.IMPORTANCE_HIGH);
    channel.setSound(
        Settings.System.DEFAULT_RINGTONE_URI,
        new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .build());
    channel.enableVibration(true);
    nm.createNotificationChannel(channel);
    nm.cancel(id);
    boolean full =
        s.optBoolean("fullScreen")
            && (android.os.Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent());
    Intent open =
        new Intent(c, Reminder.class)
            .putExtra("id", goal.getString("id"))
            .putExtra("date", s.getString("date"))
            .putExtra("time", goal.getString("time"))
            .putExtra("notification", id)
            .putExtra("lock", full)
            .setData(
                android.net.Uri.parse(
                    "doneyet://reminder/"
                        + goal.getString("id")
                        + "/"
                        + s.getString("date")
                        + "/"
                        + id));
    PendingIntent screen =
        PendingIntent.getActivity(
            c, id, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder b =
        new Notification.Builder(c, "simulated")
            .setSmallIcon(R.drawable.tick)
            .setContentTitle("DoneYet · Simulated call")
            .setContentText(goal.getString("title") + " · Tap to respond")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setTimeoutAfter(30000)
            .setContentIntent(screen);
    if (full) b.setFullScreenIntent(screen, true);
    try {
      nm.notify(id, b.build());
    } catch (SecurityException e) {
      b.setFullScreenIntent(null, false);
      nm.notify(id, b.build());
    }
  }
}
