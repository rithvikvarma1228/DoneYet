package app.doneyet;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;
import org.json.*;

public class Setup extends Glass {
  LinearLayout content, root;
  ScrollView scroll;
  JSONObject data;
  JSONArray goals;
  Patterns dna;
  int lastPercent = -1;
  int tab, year = LocalDate.now().getYear();
  String filter = "", yearFilter = "";
  Dialog sheet;
  boolean syncing;
  final Handler clock = new Handler(Looper.getMainLooper());
  final Runnable tick =
      new Runnable() {
        public void run() {
          if (sheet == null || !sheet.isShowing()) {
            runJob(
                () -> {
                  if (!Store.day().equals(data.optString("date"))) reload();
                });
            sync(false);
          }
          clock.postDelayed(this, 60000);
        }
      };

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    if (b != null) {
      tab = b.getInt("page");
      year = b.getInt("year", year);
    }
    route(getIntent());
    root = box(false);
    frame.addView(root);
    if (Build.VERSION.SDK_INT >= 33 && !getPreferences(0).getBoolean("asked", false)) {
      getPreferences(0).edit().putBoolean("asked", true).apply();
      requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 1);
    }
  }

  void route(Intent i) {
    if ("app.doneyet.CODE".equals(i.getAction())) {
      tab = 1;
      i.setAction(null);
    }
    if (YearWidget.ACTION.equals(i.getAction())) {
      tab = 2;
      year = Math.max(1970, Math.min(yearNow(), i.getIntExtra("year", yearNow())));
      yearFilter = i.getStringExtra("filter");
      if (yearFilter == null) yearFilter = "";
      i.setAction(null);
    }
  }

  int yearNow() {
    return LocalDate.now().getYear();
  }

  @Override
  protected void onSaveInstanceState(Bundle s) {
    super.onSaveInstanceState(s);
    s.putInt("page", tab);
    s.putInt("year", year);
  }

  @Override
  protected void onNewIntent(Intent i) {
    super.onNewIntent(i);
    close();
    route(i);
    runJob(this::reload);
  }

  @Override
  protected void onResume() {
    super.onResume();
    runJob(this::reload);
    sync(false);
    clock.postDelayed(tick, 60000);
  }

  @Override
  protected void onPause() {
    super.onPause();
    clock.removeCallbacks(tick);
  }

  @Override
  public void onBackPressed() {
    if (tab != 0) runJob(() -> go(0));
    else super.onBackPressed();
  }

  @Override
  protected void onDestroy() {
    close();
    super.onDestroy();
  }

  void reload() throws Exception {
    data = new JSONObject(Store.change(this, new JSONObject()));
    draw(false);
  }

  boolean needsRefresh(String key) {
    return !data.optString(key).isEmpty()
        && System.currentTimeMillis() - data.optLong(Developer.stamp(key)) >= 300000L;
  }

  void sync(boolean force) {
    if (syncing || data == null) return;
    if (data.optString("user").isEmpty() && data.optString("github").isEmpty()) {
      if (force) accounts();
      return;
    }
    if (!force && !needsRefresh("user") && !needsRefresh("github")) return;
    syncing = true;
    if (force) toast("Refreshing public activity…");
    new Thread(
            () -> {
              Developer.sync(getApplicationContext(), force);
              runOnUiThread(
                  () -> {
                    syncing = false;
                    if (!isDestroyed() && !isFinishing())
                      runJob(
                          () -> {
                            data = Store.load(this);
                            draw(false);
                            if (force)
                              toast(
                                  data.optBoolean("error") || data.optBoolean("gitError")
                                      ? "Some activity is unavailable. See Code."
                                      : "Activity refreshed");
                          });
                  });
            })
        .start();
  }

  static JSONObject obj(Object... pairs) throws JSONException {
    JSONObject b = new JSONObject();
    for (int i = 0; i < pairs.length; i += 2) b.put((String) pairs[i], pairs[i + 1]);
    return b;
  }

  void save(JSONObject b) throws Exception {
    b.put("date", sheet != null && sheet.isShowing() ? sheetDate : data.getString("date"));
    data = new JSONObject(Store.change(this, b));
    close();
    if (data.optBoolean("changed")) toast("New day. Please try again.");
    draw(false);
  }

  void go(int n) throws Exception {
    tab = n;
    draw(true);
  }

  String pretty(String time) {
    return LocalTime.parse(time).format(DateTimeFormatter.ofPattern("h:mm a", Locale.US));
  }

  void draw(boolean fresh) throws Exception {
    int y = scroll == null || fresh ? 0 : scroll.getScrollY();
    palette(data.optBoolean("light"));
    root.removeAllViews();
    goals = Store.rows(data);
    dna = new Patterns(data);
    int margin = Math.max(dp(17), (frame.getWidth() - dp(620)) / 2);
    root.setPadding(margin, dp(10), margin, dp(10));
    LinearLayout top = put(root, box(true), 0);
    ImageView brand = new ImageView(this);
    brand.setImageResource(R.drawable.icon);
    add(top, brand, 33, 33, 0, 1);
    brand.setBackground(solid(LIME, 11));
    brand.setClipToOutline(true);
    add(top, label("DoneYet", 21, fg, true), 0, WRAP, 1, 9);
    tool(top, R.drawable.ic_bell, "Daily review", () -> summary(Store.day()));
    tool(top, R.drawable.ic_settings_2, "Settings", this::settings);
    scroll = add(root, new ScrollView(this), MATCH, 0, 1, 6);
    scroll.setVerticalScrollBarEnabled(false);
    scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
    content = box(false);
    scroll.addView(content);
    content.setPadding(0, dp(4), 0, dp(18));
    if (tab == 0) today();
    else if (tab == 1) code();
    else if (tab == 2) calendar();
    else insights();
    LinearLayout nav = put(root, box(true), 4);
    nav.setBackground(new Pane(36, light ? 0xbaffffff : 0xba17182b));
    pad(nav, 6, 6);
    int[] icons = {
      R.drawable.ic_house, R.drawable.ic_git_branch, R.drawable.ic_calendar_days, R.drawable.ic_dna
    };
    String[] names = {"Today", "Code", "Year", "Habit DNA"};
    for (int i = 0; i < 4; i++) {
      int page = i, col = i == tab ? INK : muted;
      LinearLayout entry = add(nav, box(false), 0, 56, 1, 0);
      entry.setGravity(Gravity.CENTER);
      if (i == tab) entry.setBackground(solid(LIME, 28));
      add(entry, icon(icons[i], col, 21), 21, 21, 0, 0);
      add(entry, label(names[i], 11, col, true), WRAP, WRAP, 0, 3);
      tap(entry, names[i], () -> go(page));
    }
    ScrollView shown = scroll;
    shown.post(() -> shown.scrollTo(0, y));
    if (fresh) {
      shown.setAlpha(.4f);
      shown.setTranslationY(dp(7));
      shown.animate().alpha(1).translationY(0).setDuration(230).start();
    }
  }

  LinearLayout title(String name, String description) {
    LinearLayout row = put(content, box(true), 9);
    LinearLayout b = add(row, box(false), 0, WRAP, 1, 0);
    line(b, name, 32, fg, true, 0);
    if (!description.isEmpty()) line(b, description, 13, muted, false, 2);
    return row;
  }

  int count(JSONArray a) {
    int n = 0;
    if (a != null) for (int i = 0; i < a.length(); i++) if (Patterns.done(a.optJSONObject(i))) n++;
    return n;
  }

  void today() throws Exception {
    LocalDate now = LocalDate.now();
    LinearLayout row =
        title("Today", now.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.US)));
    tool(row, R.drawable.ic_mic, "Voice goal", this::voice);
    tool(row, R.drawable.ic_lightbulb, "Ideas", this::ideas);
    int n = count(goals), total = goals.length();
    LinearLayout hero = card(content, true, 18);
    hero.setBackground(new Pane(30, light ? 0x99ffffff : 0x6a1a1732));
    pad(hero, 18, 22);
    int percent = total == 0 ? 0 : Math.round(n * 100f / total);
    Ring ring = add(hero, new Ring(percent), 100, 100, 0, 0);
    if (lastPercent >= 0) ring.animateFrom(lastPercent);
    lastPercent = percent;
    LinearLayout b = add(hero, box(false), 0, WRAP, 1, 18);
    line(b, "DAILY PROGRESS", 11, muted, true, 0);
    line(b, n + " of " + total + " done", 22, fg, true, 4);
    LinearLayout streak = put(b, box(true), 10);
    add(streak, icon(R.drawable.ic_flame, accent, 17), 17, 17, 0, 0);
    add(streak, label(dna.streak + " day streak", 13, accent, true), WRAP, WRAP, 0, 5);
    tap(hero, n + " of " + total + " done. Daily review", () -> summary(Store.day()));
    LinearLayout head = put(content, box(true), 20);
    add(head, label("Your goals", 19, fg, true), 0, WRAP, 1, 0);
    TextView pick =
        add(
            head,
            button((filter.isEmpty() ? "All goals" : filter) + "  ▾", false, this::filters),
            WRAP,
            WRAP,
            0,
            4);
    pick.setMaxWidth(dp(155));
    pick.setMaxLines(1);
    pick.setEllipsize(TextUtils.TruncateAt.END);
    pick.setMinHeight(dp(36));
    pick.setTextSize(12);
    pad(pick, 13, 7);
    int shown = 0;
    for (int j = 0; j < total; j++) {
      JSONObject g = goals.getJSONObject(j);
      if (!filter.isEmpty()
          && !filter.equals(g.optString("cat"))
          && !filter.equals(Patterns.done(g) ? "Completed" : "Pending")) continue;
      goalRow(g);
      shown++;
    }
    if (shown == 0)
      put(
          content,
          button(
              total == 0 ? "Create your first goal" : "Show all goals",
              false,
              () -> {
                if (total == 0) edit(null, "", 0);
                else {
                  filter = "";
                  draw(false);
                }
              }),
          12);
    LinearLayout extra = put(content, box(true), 17);
    add(extra, button("＋  New goal", true, () -> edit(null, "", 0)), 0, WRAP, 1, 0);
    add(
        extra,
        button(
            "Calendar",
            false,
            () -> {
              year = yearNow();
              yearFilter = "";
              month(LocalDate.now().getMonthValue());
            }),
        WRAP,
        WRAP,
        0,
        10);

    if (!data.optBoolean("alerts"))
      put(content, button("Enable notifications", false, this::notifications), 12);
    if (data.optBoolean("ride")) note(content, "Riding mode is on. Follow-ups are silent.");
  }

  void filters() throws Exception {
    LinkedHashSet<String> types =
        new LinkedHashSet<>(Arrays.asList("All goals", "Pending", "Completed"));
    for (int j = 0; j < goals.length(); j++) {
      String k = goals.getJSONObject(j).getString("cat");
      if (!k.equals("Motovlogging") && !k.equals("Content")) types.add(k);
    }
    String[] list = types.toArray(new String[0]);
    new AlertDialog.Builder(this)
        .setTitle("Filter goals")
        .setItems(
            list,
            (d, i) ->
                runJob(
                    () -> {
                      filter = i == 0 ? "" : list[i];
                      draw(false);
                    }))
        .show();
  }

  void goalRow(JSONObject g) throws Exception {
    LinearLayout r = card(content, true, 11);
    pad(r, 13, 16);
    String cat = g.getString("cat"), name = g.getString("title");
    boolean done = Patterns.done(g), linked = Store.linked(data, g);
    int res =
        Developer.git(g)
            ? R.drawable.ic_git_branch
            : cat.equals("Fitness")
                ? R.drawable.ic_dumbbell
                : cat.equals("Coding")
                    ? R.drawable.ic_code_xml
                    : cat.equals("Learning") ? R.drawable.ic_book_open : R.drawable.ic_star;
    int hue =
        light
            ? lilac
            : cat.equals("Fitness")
                ? LIME
                : cat.equals("Learning") ? 0xffffb9c8 : Developer.git(g) ? 0xff86eafa : lilac;
    ImageView mark = add(r, icon(res, hue, 22), 40, 40, 0, 0);
    pad(mark, 9, 9);
    mark.setBackground(solid(hue & 0xffffff | 0x20_000000, 15));
    LinearLayout b = add(r, box(false), 0, WRAP, 1, 11);
    TextView t = line(b, name, 15, done ? muted : fg, true, 0);
    if (done) t.setPaintFlags(t.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
    String meta = (g.has("skip") ? "Skipped" : cat) + "  ·  " + pretty(g.getString("time"));
    line(b, meta, 12, hue, false, 4);
    int value = g.getInt("n"), target = g.getInt("target");
    if (target > 1 || linked) add(r, label(value + "/" + target, 13, fg, true), WRAP, WRAP, 0, 4);
    ImageView action =
        tool(
            r,
            linked ? R.drawable.ic_refresh_cw : done ? R.drawable.ic_check : R.drawable.ic_plus,
            linked ? "Sync" : done ? "Undo" : "Log progress",
            () -> {
              if (linked) sync(true);
              else progress(g, done ? 0 : value + 1);
            });
    action.setColorFilter(done ? INK : fg);
    if (done) action.setBackground(solid(LIME, 22));
    tap(r, name + ", " + meta, () -> detail(g));
    r.setOnLongClickListener(
        v -> {
          runJob(() -> edit(g, "", 0));
          return true;
        });
    if (!linked)
      r.setOnTouchListener(
          new View.OnTouchListener() {
            float x, y;

            public boolean onTouch(View v, MotionEvent e) {
              if (e.getAction() == 0) {
                x = e.getX();
                y = e.getY();
              }
              if (e.getAction() == 1 && e.getX() - x > dp(65) && Math.abs(e.getY() - y) < dp(35)) {
                v.setPressed(false);
                runJob(() -> progress(g, target));
                return true;
              }
              return false;
            }
          });
  }

  void progress(JSONObject g, int n) throws Exception {
    save(obj("action", "progress", "id", g.getString("id"), "n", n));
    if (n >= g.optInt("target")) {
      toast("Goal complete!");
      View v = scroll;
      v.setScaleX(.97f);
      v.setScaleY(.97f);
      v.animate().scaleX(1).scaleY(1).setDuration(260).start();
    }
  }

  String sheetDate;

  void close() {
    if (sheet != null) {
      sheet.dismiss();
      sheet = null;
    }
  }

  LinearLayout panel(String name) {
    close();
    sheetDate = data.optString("date");
    sheet = new Dialog(this);
    sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
    ScrollView sc = new ScrollView(this);
    LinearLayout b = box(false);
    sc.addView(b);
    pad(b, 19, 20);
    LinearLayout header = put(b, box(true), 0);
    add(header, label(name, 21, fg, true), 0, WRAP, 1, 0);
    tool(header, R.drawable.ic_x, "Close", this::close);
    sheet.setContentView(sc);
    Window w = sheet.getWindow();
    w.setBackgroundDrawable(new Pane(28, light ? 0xfff3f4ff : 0xff191932));
    w.setDimAmount(.60f);
    w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    sheet.show();
    w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - dp(24), dp(515)), WRAP);
    return b;
  }

  EditText field(LinearLayout b, String title, String value) {
    line(b, title, 13, muted, true, 13);
    EditText input = put(b, new EditText(this), 5);
    input.setSingleLine();
    input.setTextSize(16);
    input.setTextColor(fg);
    input.setTypeface(regular);
    input.setText(value);
    input.setBackground(new Pane(15, surface));
    pad(input, 13, 12);
    input.setContentDescription(title);
    input.setFilters(new InputFilter[] {new InputFilter.LengthFilter(90)});
    return input;
  }

  String str(EditText v) {
    return v.getText().toString().trim();
  }

  int number(EditText v, int max) {
    try {
      int n = Integer.parseInt(str(v));
      if (n > 0 && n <= max) return n;
    } catch (Exception ignored) {
    }
    throw new IllegalArgumentException("Enter a number from 1 to " + max);
  }

  CheckBox toggle(LinearLayout b, String label, boolean checked) {
    CheckBox c = put(b, new CheckBox(this), 5);
    c.setText(label);
    c.setTextColor(fg);
    c.setTextSize(14);
    c.setChecked(checked);
    c.setMinHeight(dp(42));
    c.setButtonTintList(android.content.res.ColorStateList.valueOf(accent));
    return c;
  }

  TextView time(LinearLayout b, String label, String initial) {
    line(b, label, 13, muted, true, 14);
    TextView t = put(b, label(pretty(initial), 16, fg, true), 6);
    t.setTag(initial);
    t.setBackground(new Pane(14, surface));
    pad(t, 13, 12);
    tap(
        t,
        label,
        () -> {
          LocalTime v = LocalTime.parse((String) t.getTag());
          new TimePickerDialog(
                  this,
                  (d, h, m) -> {
                    String val = LocalTime.of(h, m).toString();
                    t.setText(pretty(val));
                    t.setTag(val);
                  },
                  v.getHour(),
                  v.getMinute(),
                  false)
              .show();
        });
    return t;
  }

  void edit(JSONObject existing, String seed, int source) throws Exception {
    JSONObject g = existing == null ? new JSONObject() : existing;
    LinearLayout a = panel(existing == null ? "New goal" : "Edit goal");
    String text =
        seed.replaceFirst("(?i)^remind me to ", "").split("(?i) every day| daily| at [0-9]")[0];
    Matcher count = Pattern.compile("(?i)\\b([0-9]+|one|two|three|four|five)\\b").matcher(text);
    String qty = "1";
    if (count.find()) {
      String match = count.group(1).toLowerCase(Locale.US);
      int i = Arrays.asList("", "one", "two", "three", "four", "five").indexOf(match);
      qty = i > 0 ? "" + i : match;
    }
    Matcher clock = Pattern.compile("(?i)at (\\d{1,2})(?::(\\d{2}))?\\s*([ap])?").matcher(seed);
    String when = "19:00";
    if (clock.find()) {
      int h = Integer.parseInt(clock.group(1)),
          m = clock.group(2) == null ? 0 : Integer.parseInt(clock.group(2));
      if (clock.group(3) != null) h = h % 12 + ("p".equalsIgnoreCase(clock.group(3)) ? 12 : 0);
      if (h < 24 && m < 60) when = LocalTime.of(h, m).toString();
    }
    int[] mode = {Developer.git(g) ? 2 : g.optBoolean("auto") ? 1 : source};
    EditText name = field(a, "Goal", g.optString("title", text));
    EditText cat = field(a, "Category", g.optString("cat", mode[0] > 0 ? "Coding" : "Personal"));
    LinearLayout options = put(a, box(true), 7);
    for (String c : new String[] {"Coding", "Fitness", "Learning"}) {
      TextView v = add(options, button(c, false, () -> cat.setText(c)), 0, WRAP, 1, 2);
      pad(v, 1, 3);
      v.setTextSize(12);
    }
    TextView at = time(a, "Reminder time", g.optString("time", when));
    EditText target = field(a, "Daily target", g.optString("target", qty));
    target.setInputType(InputType.TYPE_CLASS_NUMBER);
    String[] names = {"Manual", "LeetCode solves", "GitHub commits"};
    TextView tracking = put(a, button("Tracking · " + names[mode[0]], false, () -> {}), 14);
    tap(
        tracking,
        "Choose tracking",
        () ->
            new AlertDialog.Builder(this)
                .setTitle("Tracking source")
                .setItems(
                    names,
                    (d, i) -> {
                      mode[0] = i;
                      tracking.setText("Tracking · " + names[i]);
                    })
                .show());
    CheckBox repeat = toggle(a, "Repeat every day", g.optBoolean("daily", true));
    put(
        a,
        button(
            "Save goal",
            true,
            () -> {
              if (str(name).isEmpty() || str(cat).isEmpty())
                throw new IllegalArgumentException("Enter a title and category");
              filter = "";
              save(
                  obj(
                      "action",
                      "edit",
                      "id",
                      g.optString("id"),
                      "title",
                      str(name),
                      "cat",
                      str(cat),
                      "time",
                      at.getTag(),
                      "target",
                      number(target, 9999),
                      "daily",
                      repeat.isChecked(),
                      "auto",
                      mode[0] == 1,
                      "github",
                      mode[0] == 2));
              if (mode[0] != 0 && data.optString(mode[0] == 1 ? "user" : "github").isEmpty())
                accounts();
            }),
        12);
    if (existing != null)
      put(
          a,
          button(
              "Delete goal",
              false,
              () ->
                  new AlertDialog.Builder(this)
                      .setMessage("Delete this goal from today and future days?")
                      .setPositiveButton(
                          "Delete",
                          (d, i) ->
                              runJob(() -> save(obj("action", "delete", "id", g.getString("id")))))
                      .setNegativeButton("Cancel", null)
                      .show()),
          10);
  }

  void detail(JSONObject g) throws Exception {
    LinearLayout b = panel(g.getString("title"));
    boolean done = Patterns.done(g);
    line(
        b,
        g.getInt("n") + " of " + g.getInt("target") + "  ·  " + pretty(g.getString("time")),
        18,
        accent,
        true,
        16);
    if (g.has("skip") || g.has("reason")) note(b, g.optString("skip", g.optString("reason")));
    if (Store.linked(data, g)) {
      note(b, "Automatic tracking · " + (Developer.git(g) ? "GitHub" : "LeetCode"));
      put(
          b,
          button(
              "View developer activity",
              true,
              () -> {
                close();
                go(1);
              }),
          12);
    } else {
      LinearLayout actions = put(b, box(true), 16);
      add(actions, button("−1", false, () -> progress(g, g.optInt("n") - 1)), WRAP, WRAP, 0, 0);
      add(
          actions,
          button(
              done ? "Undo" : "Complete", true, () -> progress(g, done ? 0 : g.optInt("target"))),
          0,
          WRAP,
          1,
          10);
    }
    put(b, button("Edit goal", false, () -> edit(g, "", 0)), 10);
    if (!done)
      put(
          b,
          button(
              "Skip or reschedule",
              false,
              () -> {
                LinearLayout p = panel("Check in");
                EditText why = field(p, "What got in the way?", "");
                TextView next =
                    time(
                        p,
                        "Try again today",
                        LocalTime.now().plusMinutes(30).withSecond(0).withNano(0).toString());
                for (boolean later : new boolean[] {true, false}) {
                  put(
                      p,
                      button(
                          later ? "Move to selected time" : "Skip today",
                          later,
                          () -> {
                            String t = later ? (String) next.getTag() : "";
                            if (str(why).isEmpty())
                              throw new IllegalArgumentException("Enter a reason first");
                            if (later && t.compareTo(Store.load(this).getString("now")) <= 0)
                              throw new IllegalArgumentException("Choose a later time today");
                            save(
                                obj(
                                    "action",
                                    "skip",
                                    "id",
                                    g.getString("id"),
                                    "reason",
                                    str(why),
                                    "time",
                                    t));
                          }),
                      12);
                }
              }),
          10);
    if ("Motovlogging".equals(g.optString("cat"))) {
      JSONObject checks =
          g.optJSONObject("checks") == null ? new JSONObject() : g.getJSONObject("checks");
      int k = 0;
      for (String name :
          new String[] {
            "Charge camera",
            "Check microphone",
            "Plan route",
            "Shoot footage",
            "Transfer files",
            "Edit",
            "Thumbnail",
            "Upload"
          }) {
        String key = "" + k++;
        toggle(b, name, checks.optBoolean(key))
            .setOnCheckedChangeListener(
                (v, ok) ->
                    runJob(
                        () -> {
                          checks.put(key, ok);
                          Store.change(
                              this,
                              obj("id", g.getString("id"), "date", sheetDate, "checks", checks));
                          g.put("checks", checks);
                        }));
      }
    }
  }

  void summary(String date) throws Exception {
    LinearLayout a =
        panel(
            date.equals(Store.day())
                ? "Daily review"
                : LocalDate.parse(date).format(DateTimeFormatter.ofPattern("MMM d, yyyy")));
    JSONArray rows = data.getJSONObject("days").optJSONArray(date);
    if (rows == null || rows.length() == 0) {
      note(a, "No recorded goals on this date.");
      return;
    }
    line(a, count(rows) + " of " + rows.length() + " goals completed", 18, accent, true, 12);
    for (int i = 0; i < rows.length(); i++) {
      JSONObject g = rows.getJSONObject(i);
      LinearLayout row = card(a, false, 10);
      line(row, g.getString("title"), 15, fg, true, 0);
      String status =
          Patterns.done(g)
              ? "Done"
              : g.has("skip")
                  ? "Skipped"
                  : date.equals(Store.day())
                          && g.optString("time").compareTo(data.getString("now")) > 0
                      ? "Upcoming"
                      : "Missed";
      note(
          row,
          status
              + "   ·   "
              + g.optInt("n")
              + " / "
              + g.optInt("target")
              + "   ·   "
              + pretty(g.getString("time")));
      if (g.has("skip") || g.has("reason")) note(row, g.optString("skip", g.optString("reason")));
      if (date.equals(Store.day())) tap(row, g.optString("title"), () -> detail(g));
    }
  }

  void ideas() throws Exception {
    LinearLayout p = panel("Ideas");
    EditText entry = field(p, "Save a thought or a ride idea", "");
    JSONArray list = data.getJSONArray("ideas");
    put(
        p,
        button(
            "Add idea",
            true,
            () -> {
              if (str(entry).isEmpty()) return;
              list.put(str(entry));
              save(obj("ideas", list));
              ideas();
            }),
        10);
    for (int j = list.length() - 1; j >= 0; j--) {
      int i = j;
      LinearLayout row = card(p, true, 8);
      add(row, label(list.getString(j), 14, fg, false), 0, WRAP, 1, 0);
      tool(
          row,
          R.drawable.ic_x,
          "Delete idea",
          () -> {
            list.remove(i);
            save(obj("ideas", list));
            ideas();
          });
    }
  }

  void code() throws Exception {
    LinearLayout row = title("Code", "Public activity today");
    tool(row, R.drawable.ic_refresh_cw, "Sync activity", () -> sync(true));
    for (String key : new String[] {"user", "github"}) {
      boolean gh = key.equals("github");
      String name = gh ? "GitHub" : "LeetCode", account = data.optString(key);
      LinearLayout p = card(content, false, 16), top = put(p, box(true), 0);
      add(
          top,
          icon(gh ? R.drawable.ic_git_branch : R.drawable.ic_code_xml, gh ? accent : lilac, 22),
          24,
          24,
          0,
          0);
      add(top, label(name, 19, fg, true), 0, WRAP, 1, 10);
      if (account.isEmpty())
        note(
            p,
            "Connect a public username to count "
                + (gh ? "authored commits." : "distinct accepted problems."));
      else {
        long stamp = data.optLong(Developer.stamp(key));
        int value = Developer.count(data, key, data.getString("date"));
        line(
            p,
            value
                + (gh
                    ? (value == 1 ? " public commit" : " public commits")
                    : (value == 1 ? " problem solved" : " problems solved")),
            22,
            gh ? accent : lilac,
            true,
            14);
        note(
            p,
            "@"
                + account
                + "  ·  "
                + (data.optBoolean(Developer.error(key))
                    ? "Sync failed · showing cached data"
                    : stamp == 0
                        ? "Waiting for sync"
                        : (Developer.stale(data, key) ? "Stale · " : "Synced ")
                            + Instant.ofEpochMilli(stamp)
                                .atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US))));
      }
      boolean exists = false;
      for (int i = 0; i < goals.length(); i++) {
        JSONObject g = goals.getJSONObject(i);
        if (gh ? Developer.git(g) : g.optBoolean("auto")) {
          exists = true;
          put(
              p,
              button(
                  g.optString("title") + "   " + g.optInt("n") + "/" + g.optInt("target"),
                  false,
                  () -> detail(g)),
              10);
        }
      }
      if (!exists)
        put(
            p,
            button(
                "Add " + name + " goal",
                false,
                () ->
                    edit(
                        null, gh ? "Make a GitHub commit" : "Solve LeetCode problems", gh ? 2 : 1)),
            10);
      JSONObject cache = data.optJSONObject(Developer.cache(key));
      JSONArray items = cache == null ? null : cache.optJSONArray(Store.day());
      if (items != null && items.length() > 0)
        put(
            p,
            button(
                "View activity",
                false,
                () -> {
                  LinearLayout a = panel(name + " today");
                  for (int i = 0; i < items.length(); i++) {
                    String id = items.getString(i);
                    TextView item =
                        line(
                            a,
                            gh ? id.substring(0, Math.min(id.length(), 12)) : id.replace('-', ' '),
                            16,
                            lilac,
                            true,
                            14);
                    if (!gh)
                      tap(
                          item,
                          id,
                          () ->
                              startActivity(
                                  new Intent(
                                      Intent.ACTION_VIEW,
                                      Uri.parse(
                                          "https://leetcode.com/problems/"
                                              + Uri.encode(id)
                                              + "/"))));
                  }
                }),
            10);
    }
    put(content, button("Manage accounts", true, this::accounts), 16);
    note(
        content,
        "LeetCode returns the latest 20 accepts. GitHub search checks up to 100 public commits by"
            + " author date on indexed default branches. Indexing delays and rate limits can affect"
            + " totals.");
    note(
        content,
        "Sync runs on open and about every 15 minutes when Android allows it. Tap refresh to check"
            + " now.");
  }

  void accounts() {
    LinearLayout a = panel("Developer accounts");
    note(
        a,
        "Enter public usernames only. Leave a field blank for manual tracking. Changing a username"
            + " clears that service’s cached results.");
    EditText lc = field(a, "LeetCode", data.optString("user")),
        gh = field(a, "GitHub", data.optString("github"));
    boolean has = false;
    for (int i = 0; i < goals.length(); i++) if (Developer.git(goals.optJSONObject(i))) has = true;
    CheckBox auto = has ? null : toggle(a, "Add a daily GitHub goal when linked", true);
    put(
        a,
        button(
            "Save and sync",
            true,
            () -> {
              String name = str(gh);
              save(obj("action", "accounts", "user", str(lc), "github", name));
              if (!name.isEmpty() && auto != null && auto.isChecked())
                save(
                    obj(
                        "action",
                        "edit",
                        "title",
                        "Make a GitHub commit",
                        "cat",
                        "Coding",
                        "time",
                        "18:30",
                        "target",
                        1,
                        "auto",
                        false,
                        "github",
                        true,
                        "daily",
                        true));
              sync(true);
            }),
        14);
  }

  void calendar() throws Exception {
    title("Year in Pixels", "");
    List<String> types = YearWidget.filters(data, year);
    if (!types.contains(yearFilter)) yearFilter = "";
    LinearLayout options = put(content, box(true), 10);
    tool(
        options,
        R.drawable.ic_chevron_left,
        "Previous year",
        () -> {
          year = Math.max(1970, year - 1);
          draw(false);
        });
    add(
        options,
        button(
            "" + year,
            false,
            () -> {
              year = yearNow();
              draw(false);
            }),
        WRAP,
        WRAP,
        0,
        5);
    tool(
        options,
        R.drawable.ic_chevron_right,
        "Next year",
        () -> {
          year = Math.min(yearNow(), year + 1);
          draw(false);
        });
    String[] names = types.toArray(new String[0]);
    names[0] = "All goals";
    add(
        options,
        button(
            (yearFilter.isEmpty() ? "All goals" : yearFilter) + " ▾",
            false,
            () ->
                new AlertDialog.Builder(this)
                    .setItems(
                        names,
                        (d, i) ->
                            runJob(
                                () -> {
                                  yearFilter = types.get(i);
                                  draw(false);
                                }))
                    .show()),
        0,
        WRAP,
        1,
        6);
    ImageView grid = put(content, new ImageView(this), 16);
    grid.setAdjustViewBounds(true);
    grid.setBackground(solid(0xff10101b, 19));
    pad(grid, 7, 7);
    grid.setImageBitmap(Pixels.render(data, year, yearFilter, 1024));
    grid.setScaleType(ImageView.ScaleType.FIT_CENTER);
    grid.setOnTouchListener(
        (v, e) -> {
          if (e.getAction() == MotionEvent.ACTION_UP) {
            float row = (e.getY() - dp(7)) * 266 / (grid.getHeight() - 2f * dp(7));
            int month = Math.max(1, Math.min(12, 1 + Math.round((row - 18) / 21)));
            runJob(() -> month(month));
          }
          return true;
        });
    note(content, "Tap a month to explore its days. The outline marks today.");
    String[] legend = {"No goals", "Missed", "Partial", "Complete"};
    LinearLayout key = put(content, box(true), 12);
    for (int j = 0; j < 4; j++) {
      View dot = add(key, new View(this), 8, 8, 0, j == 0 ? 0 : 6);
      dot.setBackground(solid(Pixels.COLORS[j + 1], 4));
      add(key, label(legend[j], 11, fg, true), 0, WRAP, 1, 4);
    }
    heading(content, "Monthly history");
    for (int m = 1; m <= 12; m++) {
      LocalDate start = LocalDate.of(year, m, 1);
      int won = 0, logged = 0;
      for (int d = 0; d < start.lengthOfMonth(); d++) {
        int type = Pixels.state(data, start.plusDays(d), yearFilter);
        if (type == 4) won++;
        if (type > 1 || start.plusDays(d).equals(LocalDate.now()) && hasGoals(start.plusDays(d)))
          logged++;
      }
      int month = m;
      LinearLayout r = card(content, true, 9);
      String name = start.format(DateTimeFormatter.ofPattern("MMMM", Locale.US));
      add(r, label(name, 16, fg, true), 0, WRAP, 1, 0);
      add(
          r,
          label(logged == 0 ? "No history" : won + " / " + logged + " complete", 13, muted, false),
          WRAP,
          WRAP,
          0,
          0);
      add(r, icon(R.drawable.ic_chevron_right, lilac, 16), 18, 18, 0, 6);
      tap(r, name, () -> month(month));
    }
  }

  boolean hasGoals(LocalDate d) {
    JSONArray a = data.optJSONObject("days").optJSONArray(d.toString());
    if (a != null)
      for (int i = 0; i < a.length(); i++)
        if (yearFilter.isEmpty() || yearFilter.equals(a.optJSONObject(i).optString("cat")))
          return true;
    return false;
  }

  void month(int m) throws Exception {
    LocalDate start = LocalDate.of(year, m, 1);
    LinearLayout b = panel(start.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US))),
        row = null;
    note(b, "Choose a date to review all goals.");
    int offset = start.getDayOfWeek().getValue() - 1;
    for (int i = -7; i < offset + start.lengthOfMonth(); i++) {
      if (i % 7 == 0) row = put(b, box(true), 8);
      if (i < offset) {
        TextView v =
            add(
                row,
                label(i < 0 ? "MTWTFSS".substring(i + 7, i + 8) : "", 14, muted, true),
                0,
                33,
                1,
                2);
        v.setGravity(Gravity.CENTER);
        continue;
      }
      LocalDate day = start.plusDays(i - offset);
      int type = Pixels.state(data, day, yearFilter);
      TextView v =
          add(
              row,
              label("" + day.getDayOfMonth(), 14, type >= 3 ? INK : Color.WHITE, true),
              0,
              40,
              1,
              2);
      v.setGravity(Gravity.CENTER);
      v.setBackground(solid(Pixels.COLORS[type], 10));
      tap(v, day.toString(), () -> summary(day.toString()));
    }
    while (row.getChildCount() < 7) add(row, new View(this), 0, 40, 1, 2);
  }

  void score(LinearLayout b, String name, Patterns.Sample v, String explanation) {
    LinearLayout r = put(b, box(true), 15);
    add(r, label(name, 15, fg, true), 0, WRAP, 1, 0);
    add(r, label(v.tries == 0 ? "—" : v.percent() + "%", 16, lilac, true), WRAP, WRAP, 0, 4);
    LinearLayout bar = put(b, box(true), 7);
    bar.setBackground(solid(light ? 0x20000000 : 0x24ffffff, 5));
    bar.setWeightSum(100);
    if (v.hits > 0) add(bar, new View(this), 0, 6, v.percent(), 0).setBackground(solid(accent, 4));
    else bar.setMinimumHeight(dp(6));
    line(b, v.ratio() + " · " + explanation, 12, muted, false, 5);
  }

  void insights() throws Exception {
    title("Habit DNA", "Your previous 56 days · calculated offline");
    LinearLayout p = card(content, false, 17);
    line(
        p,
        dna.recent + (dna.recent == 1 ? " goal completed" : " goals completed"),
        21,
        fg,
        true,
        0);
    note(p, "Last 7 days including today, compared with " + dna.previous + " in the prior 7.");
    score(p, "Consistency", dna.consistency, "scheduled goals completed");
    score(p, "Perfect days", dna.perfect, "tracked days with every goal done");
    score(p, "On time", dna.punctual, "timed manual finishes by reminder time");
    score(p, "Recovery", dna.recovery, "complete days directly after a miss");
    heading(content, "Suggested times");
    note(
        content,
        "Based on completed days by scheduled hour, or your usual finish time. Nothing changes"
            + " without your approval.");
    if (dna.habits.isEmpty()) note(content, "Create a recurring goal to learn a schedule.");
    for (int i = 0; i < goals.length(); i++) {
      JSONObject g = goals.getJSONObject(i);
      Patterns.Habit h = dna.habits.get(g.getString("id"));
      if (h == null) continue;
      LinearLayout a = card(content, false, 11);
      line(a, g.getString("title") + "  ·  " + pretty(g.getString("time")), 16, fg, true, 0);
      if (h.all.tries >= 5) {
        Patterns.Sample slot = h.slots[LocalTime.parse(g.getString("time")).getHour()];
        if (slot.tries >= 3)
          line(
              a,
              "Estimated completion here   " + Math.round(slot.estimate() * 100) + "%",
              13,
              lilac,
              true,
              8);
      }
      note(a, h.why);
      if (h.suggestion != null)
        put(
            a,
            button(
                "Use " + pretty(h.suggestion),
                true,
                () ->
                    new AlertDialog.Builder(this)
                        .setTitle("Update this recurring goal?")
                        .setMessage("The new time applies today and on future days.")
                        .setPositiveButton(
                            "Apply",
                            (d, k) ->
                                runJob(
                                    () ->
                                        save(
                                            obj(
                                                "action",
                                                "schedule",
                                                "id",
                                                g.getString("id"),
                                                "time",
                                                h.suggestion))))
                        .setNegativeButton("Cancel", null)
                        .show()),
            12);
    }
    note(
        content,
        "Estimates use (successes + 1) ÷ (attempts + 2) in that hour. We need at least five prior"
            + " days. A dash means there are no qualifying records.");
    heading(content, "Last 14 weeks");
    LinearLayout heat = card(content, false, 9);
    for (int row = 0; row < 7; row++) {
      LinearLayout strip = put(heat, box(true), 3);
      for (int col = 0; col < 14; col++) {
        LocalDate date = LocalDate.now().minusDays(97 - col * 7 - row);
        JSONArray past = data.optJSONObject("days").optJSONArray(date.toString());
        View cell = add(strip, new View(this), 0, 16, 1, 3);
        int shade =
            past == null || past.length() == 0
                ? (light ? 0x22000000 : 0x23ffffff)
                : ((int) (50 + 205f * count(past) / past.length()) << 24) | (accent & 0xffffff);
        cell.setBackground(solid(shade, 4));
        tap(cell, date.toString(), () -> summary(date.toString()));
      }
    }
    note(heat, "Each column spans seven days. Tap a square for the daily review.");
    heading(content, "Achievements");
    note(
        content,
        (dna.consistency.hits > 0 || count(goals) > 0 ? "✓ " : "○ ")
            + "First goal     "
            + (dna.best >= 1 ? "✓ " : "○ ")
            + "Perfect day     "
            + (dna.best >= 7 ? "✓ " : "○ ")
            + "7-day streak");
  }

  void notifications() {
    startActivity(
        new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
  }

  void settings() {
    LinearLayout a = panel("Settings");
    put(a, button("Developer accounts", false, this::accounts), 12);
    put(a, button("Notification settings", false, this::notifications), 8);
    CheckBox day = toggle(a, "Light glass theme", light);
    TextView night = time(a, "Daily review", data.optString("review", "22:00"));
    heading(a, "Simulated calls");
    note(
        a,
        "Local ringtone only, from 8 AM to 10 PM. No phone calls. Riding mode blocks follow-ups.");
    CheckBox ring = toggle(a, "Ring for unfinished goals", data.optBoolean("calls"));
    EditText delay =
        field(a, "Minutes after the first notification", data.optString("delay", "15"));
    delay.setInputType(InputType.TYPE_CLASS_NUMBER);
    CheckBox ride = toggle(a, "Riding mode", data.optBoolean("ride"));
    CheckBox speech = toggle(a, "Read goal aloud after answering", data.optBoolean("speak"));
    CheckBox full = toggle(a, "Show over lock screen when allowed", data.optBoolean("fullScreen"));
    if (Build.VERSION.SDK_INT >= 34)
      put(
          a,
          button(
              "Full-screen alert access",
              false,
              () ->
                  startActivity(
                      new Intent(
                          Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                          Uri.parse("package:" + getPackageName())))),
          8);
    put(
        a,
        button(
            "Preview simulated call",
            false,
            () ->
                startActivity(
                    new Intent(this, Reminder.class)
                        .putExtra("demo", true)
                        .putExtra("speak", speech.isChecked()))),
        9);
    put(
        a,
        button(
            "Save settings",
            true,
            () ->
                save(
                    obj(
                        "action",
                        "settings",
                        "review",
                        night.getTag(),
                        "calls",
                        ring.isChecked(),
                        "delay",
                        number(delay, 60),
                        "ride",
                        ride.isChecked(),
                        "speak",
                        speech.isChecked(),
                        "fullScreen",
                        full.isChecked(),
                        "light",
                        day.isChecked()))),
        12);
  }

  void voice() throws Exception {
    try {
      startActivityForResult(
          new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
              .putExtra(
                  RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
              .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true),
          2);
    } catch (ActivityNotFoundException e) {
      toast("Speech unavailable. Type your goal.");
      edit(null, "", 0);
    }
  }

  @Override
  protected void onActivityResult(int code, int result, Intent intent) {
    super.onActivityResult(code, result, intent);
    if (code == 2 && result == RESULT_OK && intent != null) {
      ArrayList<String> words = intent.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
      if (words != null && !words.isEmpty()) {
        String text = words.get(0), low = text.toLowerCase(Locale.US);
        runJob(
            () -> edit(null, text, low.contains("leetcode") ? 1 : low.contains("github") ? 2 : 0));
      }
    }
  }
}
