package cat.narezany.margyt;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.Base64;

/** Which badges are switched on, and their pictures. */
public final class LocalBadges {
    private static final String PREFS = "prosto_local_badges";
    private static final char FIRST = '\uF8FD';
    static final int COUNT = 3;
    static final int MARGY = 2;

    private static volatile int mask = -1;
    private static final Bitmap[] PICTURES = new Bitmap[COUNT];

    private LocalBadges() {}

    private static SharedPreferences prefs() {
        Context c = Margy.context();
        return c == null ? null : c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** One bit per badge; asked on every piece of text, so it is kept. */
    static int mask() {
        int known = mask;
        if (known >= 0) return known;
        SharedPreferences p = prefs();
        if (p == null) return 0;
        int read = 0;
        for (int i = 0; i < COUNT; i++) if (p.getBoolean("selected_" + i, false)) read |= 1 << i;
        return mask = read;
    }

    public static boolean selected(int type) {
        return type >= 0 && type < COUNT && (mask() & (1 << type)) != 0;
    }

    public static void setSelected(int type, boolean on) {
        SharedPreferences p = prefs();
        if (type < 0 || type >= COUNT || p == null) return;
        p.edit().putBoolean("selected_" + type, on).apply();
        mask = -1;
        int next = mask();
        mask = on ? next | (1 << type) : next & ~(1 << type);
    }

    public static String marksFor(String uid) {
        try {
            String own = Account.id();
            if (uid == null || own == null || !uid.equals(own)) return "";
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < COUNT; i++) if (selected(i)) b.append((char) (FIRST + i));
            return b.toString();
        } catch (Throwable e) {
            return "";
        }
    }

    public static boolean isMark(char c) { return c >= FIRST && c < FIRST + COUNT; }

    public static int typeFor(char c) { return isMark(c) ? c - FIRST : -1; }

    public static Drawable picture(Context c, int type, int size) {
        if (c == null || type < 0 || type >= COUNT) return null;
        Bitmap bitmap;
        synchronized (PICTURES) {
            bitmap = PICTURES[type];
            if (bitmap == null) {
                String data = type == 0 ? ProstoBadgeArt.CHECK
                        : type == 1 ? ProstoBadgeArt.TT : ProstoBadgeArt.MARGY;
                byte[] png = Base64.decode(data, Base64.DEFAULT);
                bitmap = PICTURES[type] = BitmapFactory.decodeByteArray(png, 0, png.length);
            }
        }
        if (bitmap == null) return null;
        BitmapDrawable drawable = new BitmapDrawable(c.getResources(), bitmap);
        drawable.setBounds(0, 0, Math.max(1, size), Math.max(1, size));
        return drawable;
    }
}