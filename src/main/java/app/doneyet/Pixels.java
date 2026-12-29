package app.doneyet;

import android.graphics.*;
import java.time.*;
import java.util.*;
import org.json.*;

final class Pixels {
  static final int[] COLORS = {0xff2a2c3b, 0xff535369, 0xfff37768, 0xffbca6ff, 0xffbbfa76};

  static int state(JSONObject s, LocalDate date, String filter) throws JSONException {
    if (date.isAfter(LocalDate.parse(s.getString("date")))) return 0;
    JSONArray rows = s.getJSONObject("days").optJSONArray(date.toString());
    int n = 0, completed = 0;
    if (rows != null)
      for (int i = 0; i < rows.length(); i++) {
        JSONObject g = rows.getJSONObject(i);
        if (!filter.isEmpty() && !filter.equals(g.optString("cat"))) continue;
        n++;
        if (Patterns.done(g)) completed++;
      }
    if (n == 0) return 1;
    if (completed == n) return 4;
    if (completed > 0) return 3;
    return date.toString().equals(s.getString("date")) ? 1 : 2;
  }

  static Bitmap render(JSONObject s, int year, String filter, int width) throws JSONException {
    Bitmap b = Bitmap.createBitmap(width, width * 266 / 512, Bitmap.Config.ARGB_8888);
    Canvas c = new Canvas(b);
    c.drawColor(0xff10101b);
    c.scale(width / 512f, width / 512f);
    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    p.setTextSize(11);
    p.setTypeface(Typeface.DEFAULT_BOLD);

    for (int m = 1; m <= 12; m++) {
      LocalDate start = LocalDate.of(year, m, 1);
      int y = 18 + (m - 1) * 21;
      p.setColor(0xffc6bfdc);
      c.drawText(start.getMonth().name().substring(0, 3), 10, y + 4, p);
      for (int d = 0; d < start.lengthOfMonth(); d++) {
        LocalDate date = start.plusDays(d);
        int type = state(s, date, filter);
        int x = 47 + d * 15;
        p.setColor(COLORS[type]);
        c.drawRoundRect(x - 5, y - 5, x + 5, y + 5, 2.5f, 2.5f, p);
        if (s.getString("date").equals(date.toString())) {
          p.setStyle(Paint.Style.STROKE);
          p.setStrokeWidth(1.4f);
          p.setColor(Color.WHITE);
          c.drawRoundRect(x - 6.4f, y - 6.4f, x + 6.4f, y + 6.4f, 3, 3, p);
          p.setStyle(Paint.Style.FILL);
        }
      }
    }
    return b;
  }
}
