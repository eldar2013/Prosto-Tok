package cat.narezany.margyt;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.util.WeakHashMap;

/** Touch-through snow and rain effects, enabled only from the next app launch. */
public final class Weather {
    private static final String PREFS = "margyt_weather";
    private static final String SNOW = "snow";
    private static final String RAIN = "rain";
    private static volatile int startupMode = -1;
    private static final WeakHashMap<ViewGroup, WeatherLayer> LAYERS =
            new WeakHashMap<ViewGroup, WeatherLayer>();

    private Weather() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean snowSelected(Context context) { return prefs(context).getBoolean(SNOW, false); }
    public static boolean rainSelected(Context context) { return prefs(context).getBoolean(RAIN, false); }
    public static void setSnow(Context context, boolean enabled) { prefs(context).edit().putBoolean(SNOW, enabled).apply(); }
    public static void setRain(Context context, boolean enabled) { prefs(context).edit().putBoolean(RAIN, enabled).apply(); }

    private static int startupMode(Context context) {
        int known = startupMode;
        if (known >= 0) return known;
        synchronized (Weather.class) {
            if (startupMode < 0) {
                SharedPreferences p = prefs(context);
                startupMode = (p.getBoolean(SNOW, false) ? 1 : 0)
                        | (p.getBoolean(RAIN, false) ? 2 : 0);
            }
            return startupMode;
        }
    }

    /** Called by the existing TextView hook, so no additional bytecode hook is needed. */
    public static void watch(TextView view) {
        try {
            if (view == null) return;
            int mode = startupMode(view.getContext());
            if (mode == 0) return;
            Context context = view.getContext();
            while (!(context instanceof Activity) && context instanceof ContextWrapper) {
                context = ((ContextWrapper) context).getBaseContext();
            }
            if (!(context instanceof Activity)) return;
            Activity activity = (Activity) context;
            View decor = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return;
            ViewGroup root = (ViewGroup) decor;
            Runnable attach = () -> attach(root, mode);
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) attach.run();
            else root.post(attach);
        } catch (Throwable ignored) { }
    }

    private static void attach(ViewGroup root, int mode) {
        try {
            if (!root.isAttachedToWindow()) return;
            WeatherLayer layer = LAYERS.get(root);
            if (layer != null && layer.getParent() == root) return;
            layer = new WeatherLayer(root.getContext(), (mode & 1) != 0, (mode & 2) != 0);
            layer.setClickable(false);
            layer.setFocusable(false);
            layer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            layer.setElevation(1000f);
            LAYERS.put(root, layer);
            root.addView(layer, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable ignored) { }
    }

    private static final class WeatherLayer extends View {
        private final boolean snow, rain;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private final long started = SystemClock.uptimeMillis();

        WeatherLayer(Context context, boolean snow, boolean rain) {
            super(context);
            this.snow = snow;
            this.rain = rain;
            density = getResources().getDisplayMetrics().density;
            setWillNotDraw(false);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width = getWidth(), height = getHeight();
            if (width <= 0 || height <= 0) return;
            float seconds = (SystemClock.uptimeMillis() - started) / 1000f;
            canvas.save();
            canvas.clipRect(0, 0, width, height);
            if (snow) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.argb(190, 255, 255, 255));
                for (int i = 0; i < 42; i++) {
                    float x = wrap(i * 83f + (float) Math.sin(seconds * 0.55f + i) * 24f
                            + seconds * ((i % 5) - 2) * 2.2f, width);
                    float y = wrap(i * 137f + seconds * (17f + (i % 4) * 7f), height);
                    canvas.drawCircle(x, y, (1.1f + (i % 4) * 0.55f) * density, paint);
                }
            }
            if (rain) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(1.35f * density);
                paint.setColor(Color.argb(125, 190, 220, 255));
                for (int i = 0; i < 64; i++) {
                    float x = wrap(i * 71f - seconds * 42f, width);
                    float y = wrap(i * 113f + seconds * 430f, height);
                    canvas.drawLine(x, y, x - 4.5f * density, y + 15f * density, paint);
                }
            }
            canvas.restore();
            postInvalidateDelayed(34L);
        }

        private static float wrap(float value, float limit) {
            if (limit <= 0) return 0;
            float result = value % limit;
            return result < 0 ? result + limit : result;
        }
    }
}
