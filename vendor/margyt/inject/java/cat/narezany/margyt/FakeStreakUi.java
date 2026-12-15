package cat.narezany.margyt;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.LinearGradient;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.IdentityHashMap;
import java.util.Locale;

/** Per-@username visual streak editor. It never writes to TikTok's server. */
final class FakeStreakUi {
    private static final int HOOKED_TAG = 0x7e0c0638;
    private FakeStreakUi() {}

    static void attach(View row, ViewGroup list) {
        if (row == null || list == null || Boolean.TRUE.equals(row.getTag(HOOKED_TAG))) return;
        row.setTag(R.id.fake_streak_hooked, Boolean.TRUE);
        row.setOnLongClickListener(view -> {
            String username = usernameForRow(view, list);
            if (username == null) return false;
            PopupMenu menu = new PopupMenu(view.getContext(), view);
            menu.getMenu().add("🔥 Фейк огонёк").setOnMenuItemClickListener(item -> {
                edit(view.getContext(), username, list);
                return true;
            });
            menu.show();
            return true;
        });
    }

    private static String usernameForRow(View row, ViewGroup list) {
        int position = -1;
        Object adapter = null;
        try {
            position = ((Number) list.getClass().getMethod("getChildAdapterPosition", View.class).invoke(list, row)).intValue();
            adapter = list.getClass().getMethod("getAdapter").invoke(list);
        } catch (Throwable ignored) {}
        if (adapter != null && position >= 0) {
            Object item = invoke(adapter, "getItem", position);
            String handle = findHandle(item);
            if (handle != null) return handle;
            handle = findHandle(adapter);
            if (handle != null) return handle;
        }
        return findHandle(row);
    }

    private static Object invoke(Object target, String name, Object... args) {
        if (target == null) return null;
        for (Method method : target.getClass().getMethods()) {
            if (!method.getName().equals(name) || method.getParameterTypes().length != args.length) continue;
            try { method.setAccessible(true); return method.invoke(target, args); }
            catch (Throwable ignored) {}
        }
        return null;
    }

    private static String findHandle(Object root) {
        if (root == null) return null;
        ArrayDeque<Object> queue = new ArrayDeque<>();
        IdentityHashMap<Object, Boolean> seen = new IdentityHashMap<>();
        queue.add(root);
        int visited = 0;
        while (!queue.isEmpty() && visited++ < 120) {
            Object value = queue.removeFirst();
            if (value == null || seen.put(value, Boolean.TRUE) != null) continue;
            if (value instanceof View) {
                View view = (View) value;
                if (view instanceof TextView) {
                    CharSequence label = ((TextView) view).getText();
                    if (label != null && label.toString().trim().startsWith("@")) { String valid = clean(label.toString()); if (valid != null) return valid; }
                }
                CharSequence description = view.getContentDescription();
                if (description != null && description.toString().trim().startsWith("@")) { String valid = clean(description.toString()); if (valid != null) return valid; }
                Object tag = view.getTag();
                if (tag != null && !seen.containsKey(tag)) queue.addLast(tag);
                if (view instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) view;
                    for (int i=0; i<group.getChildCount() && visited<120; i++) queue.addLast(group.getChildAt(i));
                }
                continue;
            }
            if (value instanceof Iterable) {
                for (Object nested : (Iterable<?>) value) { if (nested != null && !seen.containsKey(nested) && visited < 120) queue.addLast(nested); }
                continue;
            }
            if (value.getClass().isArray() && !value.getClass().getComponentType().isPrimitive()) {
                int length = Math.min(java.lang.reflect.Array.getLength(value), 40);
                for (int i=0; i<length && visited<120; i++) { Object nested=java.lang.reflect.Array.get(value,i); if(nested!=null&&!seen.containsKey(nested))queue.addLast(nested); }
                continue;
            }
            if (value instanceof CharSequence) {
                String text = value.toString().trim();
                if (text.startsWith("@")) {
                    String valid = clean(text.substring(1));
                    if (valid != null) return valid;
                }
                continue;
            }
            Class<?> type = value.getClass();
            if (type.getName().startsWith("java.") || type.getName().startsWith("android.")) continue;
            Object unique = invoke(value, "getUniqueId");
            if (unique instanceof String) {
                String valid = clean((String) unique);
                if (valid != null) return valid;
            }
            for (String getter : new String[]{"getUser", "getAuthor", "getUserInfo", "getAuthorInfo", "getAwemeUser"}) {
                Object nested = invoke(value, getter);
                if (nested != null && nested != value && !seen.containsKey(nested)) queue.addLast(nested);
            }
            for (Field field : type.getDeclaredFields()) {
                if (field.getType().isPrimitive() || field.getType().isEnum()) continue;
                try {
                    field.setAccessible(true);
                    Object nested = field.get(value);
                    if (nested != null && nested != value && !seen.containsKey(nested)) queue.addLast(nested);
                } catch (Throwable ignored) {}
            }
        }
        return null;
    }

    private static String clean(String value) {
        if (value == null) return null;
        String s = value.trim();
        if (s.startsWith("@")) s = s.substring(1);
        return s.matches("[A-Za-z0-9._]{1,40}") ? s.toLowerCase(Locale.ROOT) : null;
    }

    private static void edit(Context context, String username, ViewGroup list) {
        int current = Streaks.hasFakeStreakByUsername(username)
                ? Streaks.fakeStreakCountByUsername(username) : 0;
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (context.getResources().getDisplayMetrics().density * 22);
        content.setPadding(pad, pad, pad, pad);
        LinearLayout preview = new LinearLayout(context);
        preview.setGravity(android.view.Gravity.CENTER);
        preview.setOrientation(LinearLayout.HORIZONTAL);
        FlameView flame = new FlameView(context, current);
        TextView number = new TextView(context);
        number.setTextSize(27);
        number.setTypeface(null, android.graphics.Typeface.BOLD);
        number.setPadding(pad / 2, 0, 0, 0);
        number.setText(String.valueOf(current));
        number.setTextColor(flameColour(current));
        preview.addView(flame, new LinearLayout.LayoutParams(pad * 2, pad * 2));
        preview.addView(number);
        content.addView(preview);
        EditText input = new EditText(context);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Количество дней (0–10000)");
        input.setText(String.valueOf(current));
        input.setSelectAllOnFocus(true);
        content.addView(input);
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) {
                int value = parse(s.toString());
                number.setText(String.valueOf(value));
                int colour = flameColour(value);
                number.setTextColor(colour);
                flame.setDays(value);
            }
            public void afterTextChanged(android.text.Editable e) {}
        });
        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle("Сколько дней выставить?")
                .setView(content)
                .setNegativeButton("Отмена", null)
                .setPositiveButton("Готово", (d, which) -> {
                    String raw = input.getText().toString().trim();
                    if (raw.isEmpty()) return;
                    Streaks.setFakeStreakByUsername(username, true, parse(raw));
                    refresh(list);
                }).create();
        dialog.show();
    }

    private static int parse(String value) {
        try { return Math.max(0, Math.min(10000, Integer.parseInt(value.trim()))); }
        catch (Throwable ignored) { return 0; }
    }

    private static int flameColour(int days) {
        if (days >= 200) return 0xffa64dff;
        if (days >= 100) return 0xffef36ad;
        return 0xffff563b;
    }

    private static void refresh(ViewGroup list) {
        try {
            Object adapter = list.getClass().getMethod("getAdapter").invoke(list);
            if (adapter != null) adapter.getClass().getMethod("notifyDataSetChanged").invoke(adapter);
        } catch (Throwable ignored) {}
    }

    private static final class FlameView extends View {
        private final Paint paint = new Paint(3);
        private final Path outer = new Path();
        private final Path inner = new Path();
        private int days;
        FlameView(Context context, int days) { super(context); this.days=days; setLayerType(View.LAYER_TYPE_SOFTWARE, null); }
        void setDays(int value) { days=value; invalidate(); }
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w=getWidth(), h=getHeight();
            outer.reset();
            outer.moveTo(w*.50f,h*.05f);
            outer.cubicTo(w*.67f,h*.25f,w*.96f,h*.39f,w*.86f,h*.70f);
            outer.cubicTo(w*.80f,h*.94f,w*.28f,h*.99f,w*.15f,h*.72f);
            outer.cubicTo(w*.02f,h*.46f,w*.30f,h*.33f,w*.37f,h*.19f);
            outer.cubicTo(w*.38f,h*.39f,w*.55f,h*.35f,w*.50f,h*.05f);
            outer.close();
            int top = days >= 200 ? 0xffb64dff : days >= 100 ? 0xffff38b7 : 0xffff6a35;
            int bottom = days >= 200 ? 0xff713bfa : days >= 100 ? 0xffd51b92 : 0xffe83424;
            paint.setShader(new LinearGradient(0,h*.12f,0,h*.95f,top,bottom,Shader.TileMode.CLAMP));
            canvas.drawPath(outer,paint);
            inner.reset();
            inner.moveTo(w*.51f,h*.50f);
            inner.cubicTo(w*.62f,h*.63f,w*.71f,h*.72f,w*.62f,h*.84f);
            inner.cubicTo(w*.54f,h*.96f,w*.31f,h*.90f,w*.31f,h*.77f);
            inner.cubicTo(w*.30f,h*.66f,w*.43f,h*.61f,w*.51f,h*.50f);
            inner.close();
            paint.setShader(null);paint.setColor(days >= 200 ? 0xffdcb4ff : days >= 100 ? 0xffffa7e1 : 0xffffbd72);
            canvas.drawPath(inner,paint);
        }
    }
}
