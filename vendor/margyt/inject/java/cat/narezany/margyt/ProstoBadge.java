package cat.narezany.margyt;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.text.style.ReplacementSpan;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.EditText;
import android.widget.TextView;

import com.ss.android.ugc.aweme.IAccountUserService;
import com.ss.android.ugc.aweme.profile.model.User;

import java.util.ArrayList;
import java.util.WeakHashMap;

/**
 * Badges after the signed-in user's own name, drawn on this phone only.
 * The nickname itself is never changed, so nothing is sent to TikTok.
 *
 * Two roads lead here: text passing through setText, and a look over the
 * screen after it is laid out, for names TikTok writes some other way.
 */
public final class ProstoBadge {

    private ProstoBadge() {}

    private static final String STORE = "prosto_badge_owner";
    private static final String GAP = "\u2009\uFFFC";

    private static volatile String ownName;
    private static volatile String ownHandle;

    // ------------------------------------------------------- who is signed in

    private static SharedPreferences prefs() {
        Context context = Margy.context();
        return context == null ? null : context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
    }

    private static void load() {
        if (ownName != null) return;
        SharedPreferences p = prefs();
        if (p == null) return;
        ownName = p.getString("name", "");
        ownHandle = p.getString("handle", "");
    }

    public static User getCurUser(IAccountUserService service) {
        if (service == null) return null;
        User user = service.getCurUser();
        try {
            if (user != null) remember(user.getNickname(), user.getUniqueId());
        } catch (Throwable ignored) { }
        return user;
    }

    private static void remember(String name, String handle) {
        if (name == null) return;
        String at = handle == null ? "" : handle;
        if (name.equals(ownName) && at.equals(ownHandle)) return;
        SharedPreferences p = prefs();
        if (p == null) return;
        ownName = name;
        ownHandle = at;
        p.edit().putString("name", name).putString("handle", at).apply();
    }

    // ------------------------------------------------------------- setText

    public static void setText(TextView view, CharSequence text) {
        CharSequence out = fromHook(view, text);
        if (out == text) view.setText(text);
        else view.setText(out, TextView.BufferType.SPANNABLE);
    }

    public static void setText(TextView view, CharSequence text, TextView.BufferType type) {
        CharSequence out = fromHook(view, text);
        view.setText(out, out == text ? type : TextView.BufferType.SPANNABLE);
    }

    private static CharSequence fromHook(TextView view, CharSequence text) {
        try {
            Weather.watch(view);
            if (LocalBadges.mask() == 0) return text;
            watch(view);
            load();
            String identity = matchingName();
            if (identity == null && ownHandle != null && ownHandle.length() > 0) identity = "@" + ownHandle;
            return decorate(view, text, identity);
        } catch (Throwable ignored) {
            return text;
        }
    }

    /** Nicknames are not unique; a dot is especially common. Match it only by unique @handle. */
    private static String matchingName() {
        load();
        return ownName == null || ".".equals(ownName.trim()) ? null : ownName;
    }

    // ------------------------------------------------------------- drawing

    private static final class Mark extends ImageSpan {
        final int type;

        Mark(Drawable picture, int type) {
            super(picture);
            this.type = type;
        }

        /** Centred on the letters, the way the official tick sits. */
        @Override
        public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
                         int top, int y, int bottom, Paint paint) {
            Paint.FontMetrics m = paint.getFontMetrics();
            Drawable picture = getDrawable();
            canvas.save();
            canvas.translate(x, y + (m.ascent + m.descent) / 2f - picture.getBounds().height() / 2f);
            picture.draw(canvas);
            canvas.restore();
        }
    }

    /** Where the name ends in this text, or -1 if the text is not just the name. */
    private static int nameEnd(CharSequence text, String name) {
        if (text == null || name == null || name.length() == 0) return -1;
        int start = 0;
        while (start < text.length() && filler(text.charAt(start))) start++;
        int end = start + name.length();
        if (end > text.length()) return -1;
        for (int i = 0; i < name.length(); i++) if (text.charAt(start + i) != name.charAt(i)) return -1;
        for (int i = end; i < text.length(); i++) if (!filler(text.charAt(i))) return -1;
        return end;
    }

    private static boolean filler(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\uFFFC'
                || Character.getType(c) == Character.FORMAT;
    }

    private static int marked(CharSequence text) {
        if (!(text instanceof Spanned)) return 0;
        int mask = 0;
        for (Mark mark : ((Spanned) text).getSpans(0, text.length(), Mark.class)) mask |= 1 << mark.type;
        return mask;
    }

    /** The text with exactly the chosen badges after the name, or the same object. */
    private static CharSequence decorate(TextView view, CharSequence text, String name) {
        // never in an input box: a name being edited must stay clean
        if (text == null || view instanceof EditText) return text;
        int end = nameEnd(text, name);
        if (end < 0) return text;
        int wanted = LocalBadges.mask();
        if (marked(text) == wanted) return text;

        SpannableStringBuilder out = new SpannableStringBuilder(text);
        Mark[] old = out.getSpans(0, out.length(), Mark.class);
        for (Mark mark : old) {
            int at = out.getSpanStart(mark);
            out.removeSpan(mark);
            if (at > 0) out.delete(at - 1, at + 1);
        }
        // the same characters copied back as plain text, with no picture on them
        while (out.length() >= end + 2 && out.subSequence(end, end + 2).toString().equals(GAP)
                && out.getSpans(end + 1, end + 2, ReplacementSpan.class).length == 0) {
            out.delete(end, end + 2);
        }
        int size = Math.round(view.getTextSize() * 1.05f);
        int at = end;
        for (int type = 0; type < LocalBadges.COUNT; type++) {
            if ((wanted & (1 << type)) == 0) continue;
            Drawable picture = LocalBadges.picture(view.getContext(), type, size);
            if (picture == null) continue;
            out.insert(at, GAP);
            out.setSpan(new Mark(picture, type), at + 1, at + 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            at += 2;
        }
        // only the music badge answers a tap
        if ((wanted & (1 << LocalBadges.MARGY)) != 0) view.setOnTouchListener(new Tap());
        return out;
    }

    // ------------------------------------------------- looking over a screen

    private static final WeakHashMap<View, Boolean> WATCHED = new WeakHashMap<View, Boolean>();

    private static void watch(TextView view) {
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        Context context = view.getContext();
        while (!(context instanceof Activity) && context instanceof ContextWrapper) {
            context = ((ContextWrapper) context).getBaseContext();
        }
        if (!(context instanceof Activity)) return;
        Window window = ((Activity) context).getWindow();
        View root = window == null ? null : window.peekDecorView();
        if (root == null || WATCHED.containsKey(root)) return;
        WATCHED.put(root, Boolean.TRUE);
        final Handler handler = new Handler(Looper.getMainLooper());
        final Scan scan = new Scan(root);
        root.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                if (scan.waiting) return;
                scan.waiting = true;
                handler.postDelayed(scan, 250);
            }
        });
    }

    private static final class Scan implements Runnable {
        private final java.lang.ref.WeakReference<View> root;
        boolean waiting;

        Scan(View root) {
            this.root = new java.lang.ref.WeakReference<View>(root);
        }

        @Override
        public void run() {
            waiting = false;
            try {
                View view = root.get();
                if (view == null) return;
                load();
                ArrayList<TextView> names = new ArrayList<TextView>();
                ArrayList<TextView> handles = new ArrayList<TextView>();
                String handle = ownHandle == null || ownHandle.length() == 0 ? null : "@" + ownHandle;
                String nickname = matchingName();
                collect(view, 0, new int[1], nickname, handle, names, handles);
                // Prefer a nickname only when it can identify the account.
                ArrayList<TextView> found = names.isEmpty() ? handles : names;
                for (TextView text : found) {
                    CharSequence now = text.getText();
                    CharSequence out = decorate(text, now, names.isEmpty() ? handle : nickname);
                    if (out != now) text.setText(out, TextView.BufferType.SPANNABLE);
                }
            } catch (Throwable ignored) { }
        }

        private void collect(View view, int depth, int[] seen, String nickname, String handle,
                             ArrayList<TextView> names, ArrayList<TextView> handles) {
            if (depth > 60 || ++seen[0] > 5000 || view.getVisibility() != View.VISIBLE) return;
            if (view instanceof TextView && !(view instanceof EditText)) {
                TextView text = (TextView) view;
                if (nickname != null && text.isShown() && nameEnd(text.getText(), nickname) >= 0) names.add(text);
                else if (handle != null && text.isShown() && nameEnd(text.getText(), handle) >= 0) handles.add(text);
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    collect(group.getChildAt(i), depth + 1, seen, nickname, handle, names, handles);
                }
            }
        }
    }

    // ----------------------------------------------------------------- tap

    private static final class Tap implements View.OnTouchListener {
        private boolean pressed;

        @Override
        public boolean onTouch(View view, MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                pressed = onMusic((TextView) view, event);
                return pressed;
            }
            if (!pressed) return false;
            if (action == MotionEvent.ACTION_UP) {
                pressed = false;
                if (onMusic((TextView) view, event)) {
                    Context context = view.getContext();
                    int size = Math.round(96 * context.getResources().getDisplayMetrics().density);
                    Popup.show(context, "Мемодел", "мемодел, хайпует плесень", "Понятно",
                            LocalBadges.picture(context, LocalBadges.MARGY, size));
                }
            } else if (action == MotionEvent.ACTION_CANCEL) {
                pressed = false;
            }
            return true;
        }

        private static boolean onMusic(TextView view, MotionEvent event) {
            try {
                CharSequence text = view.getText();
                Layout layout = view.getLayout();
                if (layout == null || !(text instanceof Spanned)) return false;
                Spanned spanned = (Spanned) text;
                float x = event.getX() - view.getTotalPaddingLeft() + view.getScrollX();
                float y = event.getY() - view.getTotalPaddingTop() + view.getScrollY();
                float slop = 6 * view.getResources().getDisplayMetrics().density;
                for (Mark mark : spanned.getSpans(0, spanned.length(), Mark.class)) {
                    if (mark.type != LocalBadges.MARGY) continue;
                    int at = spanned.getSpanStart(mark);
                    int line = layout.getLineForOffset(at);
                    float left = layout.getPrimaryHorizontal(at);
                    float wide = mark.getDrawable().getBounds().width();
                    if (x >= left - slop && x <= left + wide + slop
                            && y >= layout.getLineTop(line) - slop
                            && y <= layout.getLineBottom(line) + slop) return true;
                }
            } catch (Throwable ignored) { }
            return false;
        }
    }
}