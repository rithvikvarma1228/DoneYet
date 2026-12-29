package app.doneyet;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.*;

public class Reminder extends Glass {
  Handler handler = new Handler(Looper.getMainLooper());
  TextToSpeech speech;
  Ringtone ringtone;
  JSONObject goal;
  boolean demo, linked, answered, read;
  String date;
  int seconds;

  @Override
  protected void onCreate(Bundle b) {
    super.onCreate(b);
    runJob(this::open);
  }

  @Override
  protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    stopSound();
    setIntent(intent);
    runJob(this::open);
  }

  JSONObject pending(JSONObject state) throws Exception {
    if (!date.equals(state.getString("date"))
        || state.optBoolean("ride")
        || !state.optBoolean("calls")) return null;
    JSONArray goals = Store.rows(state);
    for (int i = 0; i < goals.length(); i++) {
      JSONObject g = goals.getJSONObject(i);
      if (g.getString("id").equals(getIntent().getStringExtra("id"))
          && g.getString("time").equals(getIntent().getStringExtra("time"))
          && !Patterns.done(g)
          && !g.has("skip")) return g;
    }
    return null;
  }

  void open() throws Exception {
    handler.removeCallbacksAndMessages(null);
    answered = false;
    seconds = 30;
    Intent i = getIntent();
    demo = i.getBooleanExtra("demo", false);
    date = i.getStringExtra("date");
    JSONObject state = Store.load(this);
    read = demo ? i.getBooleanExtra("speak", false) : state.optBoolean("speak");
    if (!demo) getSystemService(NotificationManager.class).cancel(i.getIntExtra("notification", 0));
    goal = demo ? new JSONObject("{title:'Read 10 pages',n:0,target:1}") : pending(state);
    if (goal == null) {
      finish();
      return;
    }
    linked = !demo && Store.linked(state, goal);
    boolean lock = !demo && i.getBooleanExtra("lock", false);
    if (Build.VERSION.SDK_INT >= 27) {
      setShowWhenLocked(lock);
      setTurnScreenOn(lock);
    } else if (lock)
      getWindow()
          .addFlags(
              WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                  | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
    if (!state.optBoolean("ride")) {
      ringtone =
          RingtoneManager.getRingtone(
              this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE));
      if (ringtone != null
          && getSystemService(AudioManager.class).getRingerMode()
              == AudioManager.RINGER_MODE_NORMAL) ringtone.play();
    }
    showScreen();
  }

  TextView counter;
  Runnable timer =
      new Runnable() {
        public void run() {
          if (isFinishing() || answered) return;
          if (--seconds <= 0) {
            finish();
            return;
          }
          counter.setText("Ringing · " + seconds + " s");
          if (!demo && seconds % 3 == 0)
            runJob(
                () -> {
                  if (pending(Store.load(Reminder.this)) == null) finish();
                });
          handler.postDelayed(this, 1000);
        }
      };

  void showScreen() {
    while (frame.getChildCount() > 1) frame.removeViewAt(1);
    ScrollView sc = new ScrollView(this);
    sc.setFillViewport(true);
    frame.addView(sc);
    LinearLayout body = box(false);
    sc.addView(body);
    body.setGravity(Gravity.CENTER);
    pad(body, 25, 24);
    line(body, demo ? "DoneYet   /   Preview" : "DoneYet   /   Simulated call", 16, lilac, true, 0)
        .setGravity(Gravity.CENTER);
    ImageView phone = add(body, icon(R.drawable.ic_phone_call, LIME, 42), 106, 106, 0, 38);
    phone.setBackground(new Pane(54, 0x702b3345));
    pad(phone, 29, 29);
    line(body, goal.optString("title"), 30, fg, true, 22).setGravity(Gravity.CENTER);
    counter = line(body, answered ? "How did it go?" : "Ringing · 30 s", 16, muted, false, 12);
    counter.setGravity(Gravity.CENTER);
    line(
            body,
            goal.optInt("n") + " of " + goal.optInt("target") + " completed",
            16,
            accent,
            true,
            10)
        .setGravity(Gravity.CENTER);
    if (!answered) {
      put(
          body,
          button(
              "Answer reminder",
              true,
              () -> {
                stopSound();
                answered = true;
                showScreen();
                if (read) narrate();
              }),
          35);
      handler.postDelayed(timer, 1000);
    } else {
      put(body, button(linked ? "Check activity" : "Mark complete", true, () -> respond(true)), 32);
    }
    put(body, button("Snooze 10 minutes", false, () -> respond(false)), 12);
    put(body, button("Dismiss", false, this::finish), 12);
    if (demo)
      line(body, "Preview only · No changes to your goals", 12, muted, false, 20)
          .setGravity(Gravity.CENTER);
  }

  void respond(boolean complete) throws Exception {
    stopSound();
    if (!demo) {
      JSONObject current = pending(Store.load(this));
      if (current == null) {
        finish();
        return;
      }
      if (complete && linked)
        startActivity(new Intent(this, Setup.class).setAction("app.doneyet.CODE"));
      else {
        LocalDateTime later = LocalDateTime.now().plusMinutes(10);
        if (!complete && !later.toLocalDate().toString().equals(date)) {
          toast("Choose another time tomorrow.");
          finish();
          return;
        }
        JSONObject b =
            Setup.obj(
                "id",
                current.getString("id"),
                "date",
                date,
                "action",
                complete ? "progress" : "skip",
                "n",
                current.getInt("target"),
                "reason",
                "Snoozed",
                "time",
                later.toLocalTime().withSecond(0).withNano(0).toString());
        Store.change(this, b);
      }
    }
    toast(
        demo
            ? "Preview ended"
            : complete
                ? (linked ? "Check Code for progress" : "Completed")
                : "Snoozed for 10 minutes");
    finish();
  }

  void narrate() {
    speech =
        new TextToSpeech(
            this,
            status ->
                runOnUiThread(
                    () -> {
                      if (status != TextToSpeech.SUCCESS || speech == null || isFinishing()) return;
                      Set<Voice> voices = speech.getVoices();
                      if (voices != null)
                        for (Voice voice : voices) {
                          if (!voice.isNetworkConnectionRequired()
                              && "en".equals(voice.getLocale().getLanguage())
                              && (voice.getFeatures() == null
                                  || !voice
                                      .getFeatures()
                                      .contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))) {
                            if (speech.setVoice(voice) == TextToSpeech.SUCCESS) {
                              speech.speak(
                                  "Done Yet reminder. "
                                      + goal.optString("title")
                                      + ". How did it go?",
                                  TextToSpeech.QUEUE_FLUSH,
                                  null,
                                  "goal");
                              return;
                            }
                          }
                        }
                      toast("No offline English voice available");
                    }));
  }

  void stopSound() {
    handler.removeCallbacksAndMessages(null);
    if (ringtone != null) {
      ringtone.stop();
      ringtone = null;
    }
    if (speech != null) {
      speech.stop();
      speech.shutdown();
      speech = null;
    }
  }

  @Override
  protected void onStop() {
    stopSound();
    super.onStop();
    if (!isFinishing()) finish();
  }

  @Override
  protected void onDestroy() {
    stopSound();
    super.onDestroy();
  }
}
