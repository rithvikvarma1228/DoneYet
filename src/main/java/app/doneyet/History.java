package app.doneyet;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.time.LocalDate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

final class History {
    static final int COLS = 20, ROWS = 7, COUNT = COLS * ROWS;
    static final int RED = 0xfff05244, WHITE = 0xffffffff, EMPTY = 0xffaaaaaf;
    enum Day { UNTRACKED, COMPLETE, MISSED, OPEN }

    static Day status(JSONArray goals, boolean today) throws JSONException {
        if (goals == null || goals.length() == 0) return Day.UNTRACKED;
        for (int i = 0; i < goals.length(); i++) {
            JSONObject goal = goals.getJSONObject(i);
            if (goal.getInt("n") < goal.getInt("target")) {
                return today ? Day.OPEN : Day.MISSED;
            }
        }
        return Day.COMPLETE;
    }

    static Day[] read(JSONObject data) throws JSONException {
        LocalDate today = LocalDate.parse(data.getString("date"));
        JSONObject days = data.getJSONObject("days");
        Day[] result = new Day[COUNT];
        for (int i = 0; i < COUNT; i++) {
            String date = today.minusDays(COUNT - 1 - i).toString();
            result[i] = status(days.optJSONArray(date), i == COUNT - 1);
        }
        return result;
    }

    static Bitmap render(Day[] days, int width) {
        // One image keeps a 140-dot widget below RemoteViews' view-count limit.
        Bitmap image = Bitmap.createBitmap(width, Math.round(width*336f/512), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.drawColor(0xff000000);
        canvas.scale(width/512f, width/512f);
        Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
        ink.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        ink.setTextSize(13);
        ink.setLetterSpacing(0.12f);
        ink.setColor(WHITE);
        canvas.drawText("ONE BAD DAY", 48, 47, ink);
        canvas.drawText("DOESN’T MEAN A BAD LIFE", 48, 117, ink);
        ink.setColor(RED);
        canvas.drawCircle(167, 42.5f, 5.4f, ink);
        for (int i = 0; i < COUNT; i++) {
            float x = 53 + (i % COLS) * 406f / (COLS - 1);
            float y = 142 + (i / COLS) * 160f / (ROWS - 1);
            Day day = days[i];
            ink.setColor(day == Day.MISSED ? RED : day == Day.UNTRACKED ? EMPTY : WHITE);
            canvas.drawCircle(x, y, 5.3f, ink);
            if (day == Day.OPEN) {
                ink.setColor(0xff000000);
                canvas.drawCircle(x, y, 3.4f, ink);
            }
        }
        return image;
    }
}
