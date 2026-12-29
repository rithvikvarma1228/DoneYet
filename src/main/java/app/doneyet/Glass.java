package app.doneyet;

import android.animation.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

abstract class Glass extends Activity {
  static final int MATCH = -1, WRAP = -2;
  static final int LIME = 0xffc3fa82, INK = 0xff112013;
  int fg, muted, accent, lilac, surface;
  boolean light;
  Typeface regular, bold;
  FrameLayout frame;
  Wallpaper wall;

  int dp(float n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  void palette(boolean day) {
    light = day;
    fg = day ? 0xff191932 : 0xfff9f9ff;
    muted = day ? 0xff4e5067 : 0xffc6c8de;
    accent = day ? 0xff376807 : LIME;
    lilac = day ? 0xff5b3491 : 0xffd1baff;
    surface = day ? 0xb0ffffff : 0x8c191831;
    getWindow()
        .getDecorView()
        .setSystemUiVisibility(
            day
                ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                : 0);
    int bg = day ? 0xffedf1fc : 0xff111022;
    frame.setBackgroundColor(bg);
    getWindow().setStatusBarColor(bg);
    getWindow().setNavigationBarColor(bg);
    if (wall != null) wall.invalidate();
  }

  @Override
  protected void onCreate(Bundle state) {
    super.onCreate(state);
    try {
      regular = Typeface.createFromAsset(getAssets(), "manrope500.ttf");
      bold = Typeface.createFromAsset(getAssets(), "manrope750.ttf");
    } catch (Exception e) {
      regular = Typeface.DEFAULT;
      bold = Typeface.DEFAULT_BOLD;
    }
    frame = new FrameLayout(this);
    palette(false);
    if (Build.VERSION.SDK_INT >= 30) {
      getWindow().setDecorFitsSystemWindows(false);
      frame.setOnApplyWindowInsetsListener(
          (v, in) -> {
            Insets safe =
                in.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            v.setPadding(
                safe.left,
                safe.top,
                safe.right,
                Math.max(safe.bottom, in.getInsets(WindowInsets.Type.ime()).bottom));
            return WindowInsets.CONSUMED;
          });
    } else {
      frame.setOnApplyWindowInsetsListener(
          (v, in) -> {
            int l = in.getSystemWindowInsetLeft(),
                t = in.getSystemWindowInsetTop(),
                r = in.getSystemWindowInsetRight(),
                b = in.getSystemWindowInsetBottom();
            if (Build.VERSION.SDK_INT >= 28 && in.getDisplayCutout() != null) {
              DisplayCutout d = in.getDisplayCutout();
              l = Math.max(l, d.getSafeInsetLeft());
              t = Math.max(t, d.getSafeInsetTop());
              r = Math.max(r, d.getSafeInsetRight());
              b = Math.max(b, d.getSafeInsetBottom());
            }
            v.setPadding(l, t, r, b);
            return in.consumeSystemWindowInsets();
          });
    }
    wall = new Wallpaper();
    frame.addView(wall);
    setContentView(frame);
    frame.post(frame::requestApplyInsets);
  }

  class Wallpaper extends View {
    Wallpaper() {
      super(Glass.this);
    }

    void glow(Canvas c, Paint p, float x, float y, float r, int color) {
      p.setShader(new RadialGradient(x, y, r, color, color & 0xffffff, Shader.TileMode.CLAMP));
      c.drawCircle(x, y, r, p);
    }

    Bitmap frost;
    boolean bright;

    protected void onDraw(Canvas c) {
      int w = getWidth(), h = getHeight();
      if (w == 0 || h == 0) return;
      paintScene(c, w, h);
      // Render a low-pass backdrop once per screen size and theme, never the text.
      int sampleWidth = Math.max(16, w / dp(12)), sampleHeight = Math.max(16, h / dp(12));
      if (frost == null
          || bright != light
          || frost.getWidth() != sampleWidth
          || frost.getHeight() != sampleHeight) {
        bright = light;
        frost = Bitmap.createBitmap(sampleWidth, sampleHeight, Bitmap.Config.ARGB_8888);
        Canvas small = new Canvas(frost);
        small.scale(sampleWidth / (float) w, sampleHeight / (float) h);
        paintScene(small, w, h);
      }
    }

    void paintScene(Canvas c, int w, int h) {
      c.drawColor(light ? 0xffe5e9fa : 0xff0c0e1c);
      Paint p = new Paint(3);
      glow(c, p, w * .9f, h * .17f, w * .86f, light ? 0xffbda6fd : 0xff7054b9);
      glow(c, p, w * .02f, h * .4f, w * .65f, light ? 0xff94e2dc : 0xff176273);
      glow(c, p, w * .8f, h * .93f, w * .8f, light ? 0xffc8b9fb : 0xff40265e);
      // A luminous folded ribbon falls behind the frosted surfaces.
      Path curve = new Path();
      curve.moveTo(-.1f * w, .48f * h);
      curve.cubicTo(.18f * w, .19f * h, .6f * w, .52f * h, 1.12f * w, .065f * h);
      curve.lineTo(1.15f * w, .32f * h);
      curve.cubicTo(.58f * w, .68f * h, .34f * w, .27f * h, -w * .1f, .52f * h);
      p.setShader(
          new LinearGradient(
              0,
              h * .3f,
              w,
              h * .4f,
              new int[] {0x2255ffe5, 0x66999aff, 0x99eaaaff, 0x33d2beff},
              null,
              Shader.TileMode.CLAMP));
      c.drawPath(curve, p);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(dp(1));
      c.drawPath(curve, p);
    }
  }

  class Pane extends Drawable {
    // The panel magnifies the softened wallpaper slightly, while foreground icons stay crisp.
    final int[] location = new int[2], origin = new int[2];
    final Matrix zoom = new Matrix();
    Bitmap cached;
    BitmapShader fog;
    final float corner;
    final int tint;
    final Paint brush = new Paint(3);

    Pane(int radius, int tint) {
      corner = dp(radius);
      this.tint = tint;
    }

    @Override
    public void draw(Canvas canvas) {
      RectF rect = new RectF(getBounds());
      rect.inset(1, 1);
      brush.setStyle(Paint.Style.FILL);
      if (getCallback() instanceof View && wall.frost != null) {
        View host = (View) getCallback();
        if (host.getRootView() == wall.getRootView()
            && host.getParent() instanceof LinearLayout
            && host instanceof LinearLayout) {
          if (cached != wall.frost) {
            cached = wall.frost;
            fog = new BitmapShader(cached, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
          }
          host.getLocationInWindow(location);
          wall.getLocationInWindow(origin);
          zoom.setScale(
              wall.getWidth() / (float) cached.getWidth(),
              wall.getHeight() / (float) cached.getHeight());
          zoom.postTranslate(origin[0] - location[0], origin[1] - location[1]);
          zoom.postScale(1.08f, 1.08f, rect.centerX(), rect.centerY());
          fog.setLocalMatrix(zoom);
          brush.setShader(fog);
          brush.setColor(Color.WHITE);
          canvas.drawRoundRect(rect, corner, corner, brush);
        }
      }
      brush.setShader(null);
      brush.setColor(tint);
      canvas.drawRoundRect(rect, corner, corner, brush);
      brush.setColor(Color.WHITE);
      brush.setShader(
          new LinearGradient(
              0,
              0,
              rect.width() * .6f,
              rect.height(),
              new int[] {0x28ffffff, 0x08ffffff, 0x02bec8ff, 0x12cdcaff},
              null,
              Shader.TileMode.CLAMP));
      canvas.drawRoundRect(rect, corner, corner, brush);
      brush.setStyle(Paint.Style.STROKE);
      brush.setStrokeWidth(Math.max(1, dp(.75f)));
      brush.setShader(
          new LinearGradient(
              0,
              0,
              rect.width(),
              rect.height(),
              new int[] {0x97ffffff, 0x30ffffff, 0x15ffffff, 0x55efeaff},
              null,
              Shader.TileMode.CLAMP));
      canvas.drawRoundRect(rect, corner, corner, brush);
    }

    public int getOpacity() {
      return PixelFormat.TRANSLUCENT;
    }

    public void setAlpha(int alpha) {}

    public void setColorFilter(ColorFilter filter) {}
  }

  GradientDrawable solid(int color, int radius) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  <T extends View> T add(LinearLayout target, T child, int w, int h, float weight, int gap) {
    LinearLayout.LayoutParams lp =
        new LinearLayout.LayoutParams(w > 0 ? dp(w) : w, h > 0 ? dp(h) : h, weight);
    if (target.getOrientation() == LinearLayout.VERTICAL) lp.topMargin = dp(gap);
    else lp.leftMargin = dp(gap);
    target.addView(child, lp);
    return child;
  }

  <T extends View> T put(LinearLayout target, T child, int gap) {
    return add(target, child, MATCH, WRAP, 0, gap);
  }

  LinearLayout box(boolean horizontal) {
    LinearLayout a = new LinearLayout(this);
    a.setOrientation(horizontal ? 0 : 1);
    a.setGravity(horizontal ? Gravity.CENTER_VERTICAL : Gravity.START);
    return a;
  }

  void pad(View v, int x, int y) {
    v.setPadding(dp(x), dp(y), dp(x), dp(y));
  }

  LinearLayout card(LinearLayout parent, boolean row, int gap) {
    LinearLayout b = put(parent, box(row), gap);
    b.setBackground(new Pane(24, surface));
    pad(b, 16, 15);
    return b;
  }

  TextView label(String text, float size, int color, boolean strong) {
    TextView t = new TextView(this);
    t.setText(text);
    t.setTextSize(size);
    t.setTypeface(strong ? bold : regular);
    t.setTextColor(color);
    t.setIncludeFontPadding(false);
    t.setLineSpacing(dp(2), 1);
    if (size >= 21) t.setLetterSpacing(-.035f);
    return t;
  }

  TextView line(LinearLayout b, String text, float size, int color, boolean strong, int gap) {
    return put(b, label(text, size, color, strong), gap);
  }

  void note(LinearLayout b, String text) {
    line(b, text, 13, muted, false, 8);
  }

  void heading(LinearLayout b, String value) {
    line(b, value, 19, fg, true, 22);
  }

  ImageView icon(int res, int color, int size) {
    ImageView i = new ImageView(this);
    i.setImageResource(res);
    i.setColorFilter(color);
    i.setScaleType(ImageView.ScaleType.FIT_CENTER);
    i.setMinimumWidth(dp(size));
    i.setMinimumHeight(dp(size));
    return i;
  }

  interface Job {
    void run() throws Exception;
  }

  void runJob(Job f) {
    try {
      f.run();
    } catch (Exception e) {
      android.util.Log.e("DoneYet", "Unable to complete action", e);
      toast(
          e instanceof IllegalArgumentException
              ? e.getMessage()
              : "Could not save. Check your input.");
    }
  }

  void toast(String msg) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
  }

  void tap(View v, String desc, Job f) {
    v.setContentDescription(desc);
    v.setOnClickListener(
        a -> {
          a.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
          runJob(f);
        });
    v.setForeground(
        new RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33ffffff), null, solid(Color.WHITE, 23)));
  }

  ImageView tool(LinearLayout row, int res, String name, Job f) {
    ImageView i = add(row, icon(res, fg, 20), 43, 43, 0, 8);
    pad(i, 11, 11);
    i.setBackground(new Pane(22, surface));
    tap(i, name, f);
    return i;
  }

  TextView button(String name, boolean main, Job f) {
    TextView v = label(name, 14, main ? INK : fg, true);
    pad(v, 14, 11);
    v.setGravity(Gravity.CENTER);
    v.setMinHeight(dp(46));
    v.setBackground(main ? solid(LIME, 24) : new Pane(24, surface));
    tap(v, name, f);
    return v;
  }

  class Ring extends View {
    int percent;
    float sweep;

    Ring(int n) {
      super(Glass.this);
      percent = n;
      sweep = n;
      setContentDescription(n + " percent complete");
    }

    void animateFrom(int old) {
      if (old == percent || !ValueAnimator.areAnimatorsEnabled()) return;
      ValueAnimator animator = ValueAnimator.ofFloat(old, percent);
      animator.setDuration(420);
      animator.addUpdateListener(
          a -> {
            sweep = (float) a.getAnimatedValue();
            invalidate();
          });
      animator.start();
    }

    protected void onDraw(Canvas c) {
      float w = Math.min(getWidth(), getHeight()), m = w / 2f;
      Paint p = new Paint(3);
      p.setStyle(Paint.Style.STROKE);
      p.setStrokeWidth(w * .08f);
      p.setStrokeCap(Paint.Cap.ROUND);
      p.setColor(light ? 0x225a3c85 : 0x34ffffff);
      c.drawCircle(m, m, w * .435f, p);
      p.setAlpha(255);
      p.setShader(
          new LinearGradient(
              0,
              0,
              w,
              w,
              light ? 0xff4b9016 : LIME,
              light ? 0xff008e86 : 0xff79f5ce,
              Shader.TileMode.CLAMP));
      c.drawArc(
          w * .065f, w * .065f, w * .935f, w * .935f, -90, Math.max(.4f, sweep * 3.6f), false, p);
      p.setStyle(Paint.Style.FILL);
      p.setShader(null);
      p.setColor(fg);
      p.setTextAlign(Paint.Align.CENTER);
      p.setTypeface(bold);
      p.setTextSize(w * (percent == 100 ? .218f : .25f));
      c.drawText(percent + "%", m, m - (p.ascent() + p.descent()) / 2, p);
    }
  }
}
