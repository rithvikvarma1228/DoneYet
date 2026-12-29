package app.doneyet;

import static org.junit.Assert.*;

import android.app.*;
import android.content.Context;
import java.time.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ReleaseTest {
  private Context context;
  private JSONObject state;

  @Before
  public void open() throws Exception {
    context = RuntimeEnvironment.getApplication();
    context.getSharedPreferences("local", 0).edit().clear().commit();
    state = Store.load(context);
  }

  @Test
  public void recordsSurviveUpgrade() throws Exception {
    assertEquals(3, Store.rows(state).length());
    state.put("user", "sample").put("ideas", new JSONArray().put("idea"));
    Store.rows(state).getJSONObject(2).put("n", 1);
    context.getSharedPreferences("local", 0).edit().putString("data", state.toString()).commit();
    JSONObject next = new JSONObject(Store.change(context, new JSONObject()));
    assertEquals("sample", next.getString("user"));
    assertEquals(1, Store.rows(next).getJSONObject(2).getInt("n"));
    assertEquals("idea", next.getJSONArray("ideas").get(0));
  }

  @Test
  public void manualTimeUndoAndDateGuard() throws Exception {
    Store.change(context, Setup.obj("action", "progress", "id", "3", "n", 1));
    assertTrue(Store.rows(Store.load(context)).getJSONObject(1).has("finished"));
    Store.change(context, Setup.obj("action", "progress", "id", "3", "n", 0, "date", "1999-01-01"));
    assertEquals(1, Store.rows(Store.load(context)).getJSONObject(1).getInt("n"));
    Store.change(context, Setup.obj("action", "progress", "id", "3", "n", 0));
    assertFalse(Store.rows(Store.load(context)).getJSONObject(1).has("finished"));
  }

  @Test
  public void distinctCommitsAndProblems() throws Exception {
    long now = Instant.now().getEpochSecond();
    JSONObject lc = Setup.obj("titleSlug", "one", "timestamp", now);
    JSONObject gh =
        Setup.obj(
            "sha",
            "abc",
            "commit",
            Setup.obj("author", Setup.obj("date", Instant.now().toString())));
    Developer.merge(state, "user", new JSONArray().put(lc).put(lc));
    Developer.merge(state, "github", new JSONArray().put(gh).put(gh));
    Developer.merge(state, "github", new JSONArray().put(gh));
    assertEquals(1, Developer.count(state, "github", Store.day()));
    assertEquals(1, Developer.count(state, "user", Store.day()));
    Developer.account(state, "github", "new");
    assertEquals(0, Developer.count(state, "github", Store.day()));
    assertEquals(1, Developer.count(state, "user", Store.day()));
  }

  @Test
  public void localDayBoundaries() throws Exception {
    ZoneId z = ZoneId.systemDefault();
    LocalDate now = LocalDate.now();
    long midnight = now.atStartOfDay(z).toEpochSecond();
    for (long t : new long[] {midnight - 1, midnight, midnight + 1})
      Developer.merge(
          state, "user", new JSONArray().put(Setup.obj("timestamp", t, "titleSlug", "two-sum")));
    assertEquals(1, Developer.count(state, "user", now.toString()));
    assertEquals(1, Developer.count(state, "user", now.minusDays(1).toString()));
  }

  @Test
  public void noSuggestionsUntilEnoughHistory() throws Exception {
    assertNull(new Patterns(state).habits.get("3").suggestion);
    for (int i = 1; i <= 8; i++) {
      JSONObject sample =
          Setup.obj(
              "time", i <= 4 ? "18:00" : "09:00", "target", 1, "n", i <= 4 ? 0 : 1, "id", "3");
      state
          .getJSONObject("days")
          .put(LocalDate.now().minusDays(i).toString(), new JSONArray().put(sample));
    }
    Patterns p = new Patterns(state);
    assertEquals(50, p.consistency.percent());
    assertEquals("09:00", p.habits.get("3").suggestion);
    assertEquals("18:00", Store.rows(state).getJSONObject(1).getString("time"));
  }

  @Test
  public void medianFinishAndSchedule() throws Exception {
    for (int i = 1; i <= 6; i++) {
      JSONObject sample =
          Setup.obj("time", "18:00", "target", 1, "n", 1, "id", "3", "finished", 600 + i);
      state
          .getJSONObject("days")
          .put(LocalDate.now().minusDays(i).toString(), new JSONArray().put(sample));
    }
    String suggested = new Patterns(state).habits.get("3").suggestion;
    assertEquals("09:45", suggested);
    JSONObject changed =
        new JSONObject(
            Store.change(context, Setup.obj("action", "schedule", "id", "3", "time", suggested)));
    assertEquals(suggested, Store.rows(changed).getJSONObject(1).getString("time"));
    assertEquals(suggested, changed.getJSONArray("templates").getJSONObject(1).getString("time"));
  }

  @Test
  public void leapDayAndCategory() throws Exception {
    LocalDate leap = LocalDate.of(2024, 2, 29);
    state.put("date", "2024-03-01");
    state
        .getJSONObject("days")
        .put(
            leap.toString(),
            new JSONArray()
                .put(Setup.obj("cat", "Coding", "n", 1, "target", 1))
                .put(Setup.obj("cat", "Fitness", "n", 0, "target", 1)));
    assertEquals(3, Pixels.state(state, leap, ""));
    assertEquals(4, Pixels.state(state, leap, "Coding"));
    assertEquals(2, Pixels.state(state, leap, "Fitness"));
    assertEquals(0, Pixels.state(state, leap.plusDays(2), ""));
  }

  @Test
  public void widgetNavigation() throws Exception {
    android.appwidget.AppWidgetManager manager =
        android.appwidget.AppWidgetManager.getInstance(context);
    org.robolectric.shadows.ShadowAppWidgetManager widgets = Shadows.shadowOf(manager);
    int id = widgets.createWidget(YearWidget.class, R.layout.year_grid);
    YearWidget widget = new YearWidget();
    widget.onReceive(
        context,
        new android.content.Intent(YearWidget.ACTION)
            .putExtra("id", id)
            .putExtra("button", R.id.filter));
    assertEquals("Coding", YearWidget.prefs(context).getString("cat" + id, ""));
    widget.onReceive(
        context,
        new android.content.Intent(YearWidget.ACTION)
            .putExtra("id", id)
            .putExtra("button", R.id.prev));
    android.widget.TextView title = widgets.getViewFor(id).findViewById(R.id.year);
    assertEquals(String.valueOf(LocalDate.now().getYear() - 1), title.getText().toString());
    widget.onReceive(
        context,
        new android.content.Intent(YearWidget.ACTION)
            .putExtra("id", id)
            .putExtra("button", R.id.year));
    assertEquals(
        LocalDate.now().getYear(),
        YearWidget.prefs(context).getInt("year" + id, LocalDate.now().getYear()));
  }

  @Test
  public void simulatedCallRespectsRidingModeAndCompletes() throws Exception {
    Store.change(context, Setup.obj("action", "settings", "calls", true, "ride", true));
    android.content.Intent intent =
        new android.content.Intent(context, Reminder.class)
            .putExtra("id", "3")
            .putExtra("time", "18:00")
            .putExtra("date", Store.day());
    Reminder suppressed = Robolectric.buildActivity(Reminder.class, intent).create().get();
    assertTrue(suppressed.isFinishing());
    Store.change(context, Setup.obj("action", "settings", "ride", false));
    Reminder live = Robolectric.buildActivity(Reminder.class, intent).setup().get();
    assertFalse(live.isFinishing());
    live.respond(true);
    assertTrue(Patterns.done(Store.rows(Store.load(context)).getJSONObject(1)));
  }

  @Test
  public void linkedGoalsAreReadOnly() throws Exception {
    state.put("github", "demo").put("user", "demo");
    state.put("solved", new JSONObject().put(Store.day(), new JSONArray().put("abc")));
    state.put("commits", new JSONObject().put(Store.day(), new JSONArray().put("abc").put("xyz")));
    context.getSharedPreferences("local", 0).edit().putString("data", state.toString()).commit();
    Store.change(
        context,
        Setup.obj(
            "action", "edit", "title", "Git", "time", "13:00", "cat", "Coding", "daily", true,
            "github", true, "auto", false, "target", 3));
    Store.change(context, Setup.obj("action", "progress", "id", "0", "n", 3));
    JSONArray rows = Store.rows(Store.load(context));
    assertEquals(1, rows.getJSONObject(0).getInt("n"));
    assertEquals(2, rows.getJSONObject(3).getInt("n"));
    assertTrue(Developer.stale(state, "github"));
  }

  @Test
  public void changingReminderTimeCancelsPreviousNotification() throws Exception {
    NotificationManager notifications = context.getSystemService(NotificationManager.class);
    int previous = ("3" + "18:00").hashCode();
    Alarm.show(context, previous, "Workout", "Pending");
    assertNotNull(Shadows.shadowOf(notifications).getNotification(previous));
    Store.change(context, Setup.obj("action", "schedule", "id", "3", "time", "10:30"));
    assertNull(Shadows.shadowOf(notifications).getNotification(previous));
  }
}
