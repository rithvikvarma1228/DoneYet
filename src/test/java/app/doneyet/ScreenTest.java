package app.doneyet;

import android.content.*;
import android.graphics.*;
import android.view.*;
import java.io.*;
import java.time.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 35, qualifiers = "w384dp-h820dp-xhdpi")
public class ScreenTest {
  void shot(View v, String name) throws Exception {
    int w = 768, h = 1640;
    v.measure(
        View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
        View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
    v.layout(0, 0, w, h);
    Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    v.draw(new Canvas(b));
    save(b, name);
  }

  void save(Bitmap b, String name) throws Exception {
    File dir = new File("build/reports/screens");
    dir.mkdirs();
    try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
      b.compress(Bitmap.CompressFormat.PNG, 100, out);
    }
  }

  @Test
  public void dashboard() throws Exception {
    Setup a = Robolectric.buildActivity(Setup.class).setup().get();
    Assert.assertNotNull(a.data);
    shot(a.frame, "start");
    for (int n = 1; n < 4; n++) {
      a.tab = n;
      a.draw(false);
      shot(a.frame, "screen" + n);
    }
    a.tab = 0;
    a.progress(a.goals.getJSONObject(1), 1);
    a.draw(false);
    shot(a.frame, "progress");
    for (int day = 1; day < 235; day++) {
      JSONArray rows = new JSONArray(a.goals.toString());
      for (int j = 0; j < 3; j++) {
        JSONObject g = rows.getJSONObject(j);
        g.put("n", (day * day + 3 * day + j * 7) % 23 < 18 ? g.optInt("target") : 0);
        if (j == 1) g.put("finished", day % 4 == 0 ? 1070 : 975);
      }
      a.data.getJSONObject("days").put(LocalDate.now().minusDays(day).toString(), rows);
    }
    a.data
        .put("user", "demo-user")
        .put("github", "sample-dev")
        .put("synced", System.currentTimeMillis())
        .put("gitSynced", System.currentTimeMillis());
    a.data.put(
        "solved",
        new JSONObject().put(Store.day(), new JSONArray().put("two-sum").put("valid-palindrome")));
    a.data.put("commits", new JSONObject().put(Store.day(), new JSONArray().put("a8bc124df00699")));
    a.goals.getJSONObject(0).put("n", 2);
    for (int n = 0; n < 4; n++) {
      a.tab = n;
      a.draw(false);
      shot(a.frame, "demo" + n);
    }
    save(Pixels.render(a.data, a.year, "", 1024), "year");
    a.data.put("light", true);
    a.tab = 0;
    a.draw(false);
    shot(a.frame, "light");
    a.settings();
    Assert.assertTrue(a.sheet.isShowing());
    a.close();
    a.month(2);
    Assert.assertTrue(a.sheet.isShowing());
    a.close();
    a.edit(null, "solve three LeetCode problems every day at 7 PM", 1);
    Assert.assertTrue(a.sheet.isShowing());
    a.close();
    Intent i = new Intent(a, Reminder.class).putExtra("demo", true);
    Reminder r = Robolectric.buildActivity(Reminder.class, i).setup().get();
    shot(r.frame, "call");
    r.stopSound();
  }
}
