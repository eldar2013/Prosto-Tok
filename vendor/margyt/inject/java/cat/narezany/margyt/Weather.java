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
    private static final String BLIZZARD = "blizzard";
    private static final String SNOW_SPEED = "snow_speed";
    private static final String RAIN_SPEED = "rain_speed";
    private static volatile int startupSnowSpeed = 5;
    private static volatile int startupRainSpeed = 5;
    private static volatile int startupMode = -1;
    private static final WeakHashMap<ViewGroup, WeatherLayer> LAYERS =
            new WeakHashMap<ViewGroup, WeatherLayer>();

    private Weather() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean snowSelected(Context context) { return prefs(context).getBoolean(SNOW, false); }
    public static boolean rainSelected(Context context) { return prefs(context).getBoolean(RAIN, false); }
    public static boolean blizzardSelected(Context context) { return prefs(context).getBoolean(BLIZZARD, false); }
    public static int snowSpeed(Context context) { return prefs(context).getInt(SNOW_SPEED, 5); }
    public static int rainSpeed(Context context) { return prefs(context).getInt(RAIN_SPEED, 5); }
    public static void setSnow(Context context, boolean enabled) { prefs(context).edit().putBoolean(SNOW, enabled).apply(); }
    public static void setRain(Context context, boolean enabled) { prefs(context).edit().putBoolean(RAIN, enabled).apply(); }
    public static void setBlizzard(Context context, boolean enabled) { prefs(context).edit().putBoolean(BLIZZARD, enabled).apply(); }
    public static void setSnowSpeed(Context context, int speed) { prefs(context).edit().putInt(SNOW_SPEED, clampSpeed(speed)).apply(); }
    public static void setRainSpeed(Context context, int speed) { prefs(context).edit().putInt(RAIN_SPEED, clampSpeed(speed)).apply(); }
    private static int clampSpeed(int speed) { return Math.max(1, Math.min(10, speed)); }

    private static int startupMode(Context context) {
        int known = startupMode;
        if (known >= 0) return known;
        synchronized (Weather.class) {
            if (startupMode < 0) {
                SharedPreferences p = prefs(context);
                startupMode = (p.getBoolean(SNOW, false) ? 1 : 0)
                        | (p.getBoolean(RAIN, false) ? 2 : 0)
                        | (p.getBoolean(BLIZZARD, false) ? 4 : 0);
                startupSnowSpeed = clampSpeed(p.getInt(SNOW_SPEED, 5));
                startupRainSpeed = clampSpeed(p.getInt(RAIN_SPEED, 5));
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
            layer = new WeatherLayer(root.getContext(), (mode & 1) != 0 || (mode & 4) != 0, (mode & 2) != 0,
                    (mode & 4) != 0, startupSnowSpeed, startupRainSpeed);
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
        private final boolean snow, rain, blizzard;
        private final int snowSpeed, rainSpeed;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private final java.util.Random random = new java.util.Random();
        private float[] sx, sy, svx, svy, rx, ry, rvx, rvy;
        private int oldWidth, oldHeight;
        private long lastFrame = SystemClock.uptimeMillis();

        WeatherLayer(Context context, boolean snow, boolean rain, boolean blizzard, int snowSpeed, int rainSpeed) {
            super(context);
            this.snow = snow; this.rain = rain; this.blizzard = blizzard;
            this.snowSpeed = snowSpeed; this.rainSpeed = rainSpeed;
            density = getResources().getDisplayMetrics().density;
            setWillNotDraw(false);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        private void init(float width, float height) {
            int flakes = snow ? (blizzard ? 650 : 52) : 0;
            int drops = rain ? 100 : 0;
            sx=new float[flakes]; sy=new float[flakes]; svx=new float[flakes]; svy=new float[flakes];
            rx=new float[drops]; ry=new float[drops]; rvx=new float[drops]; rvy=new float[drops];
            for(int i=0;i<flakes;i++){
                sx[i]=random.nextFloat()*width; sy[i]=random.nextFloat()*height;
                svx[i]=(-28f+random.nextFloat()*56f)*density;
                svy[i]=(18f+random.nextFloat()*58f)*density;
            }
            for(int i=0;i<drops;i++){
                rx[i]=random.nextFloat()*width; ry[i]=random.nextFloat()*height;
                rvx[i]=(-32f+random.nextFloat()*64f)*density;
                rvy[i]=(260f+random.nextFloat()*260f)*density;
            }
            oldWidth=(int)width; oldHeight=(int)height;
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float width=getWidth(), height=getHeight();
            if(width<=0 || height<=0) return;
            if(sx==null || oldWidth!=(int)width || oldHeight!=(int)height) init(width,height);
            long now=SystemClock.uptimeMillis();
            float dt=Math.min(0.06f,Math.max(0f,(now-lastFrame)/1000f)); lastFrame=now;
            float snowFactor=(0.35f+snowSpeed*0.19f)*(blizzard?5.0f:1f);
            float rainFactor=0.35f+rainSpeed*0.19f;
            canvas.save(); canvas.clipRect(0,0,width,height);
            if(snow){
                paint.setStyle(Paint.Style.FILL); paint.setColor(Color.argb(205,255,255,255));
                for(int i=0;i<sx.length;i++){
                    sx[i]+=svx[i]*dt*snowFactor; sy[i]+=svy[i]*dt*snowFactor;
                    if(sy[i]>height+5f){sy[i]=-random.nextFloat()*height*0.12f;sx[i]=random.nextFloat()*width;}
                    if(sx[i]<-5f)sx[i]=width+5f; else if(sx[i]>width+5f)sx[i]=-5f;
                    canvas.drawCircle(sx[i],sy[i],(1.0f+((i*37)%80)/100f*1.8f)*density,paint);
                }
            }
            if(rain){
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(1.35f*density); paint.setColor(Color.argb(145,190,220,255));
                for(int i=0;i<rx.length;i++){
                    rx[i]+=rvx[i]*dt*rainFactor; ry[i]+=rvy[i]*dt*rainFactor;
                    if(ry[i]>height+25f*density){ry[i]=-random.nextFloat()*height*0.15f;rx[i]=random.nextFloat()*width;}
                    if(rx[i]<-10f)rx[i]=width+10f; else if(rx[i]>width+10f)rx[i]=-10f;
                    canvas.drawLine(rx[i],ry[i],rx[i]-4.5f*density,ry[i]+15f*density,paint);
                }
            }
            canvas.restore(); postInvalidateDelayed(16L);
        }
    }
}