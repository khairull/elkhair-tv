package id.elkhair.gamepad;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/** Komponen tampilan gelap-modern yang dipakai panel pengaturan. */
final class Ui {
    static final int CYAN = 0xFF26C6DA, TEXT = 0xFFECEFF1, MUTED = 0xFF8FA3B3, CARD = 0xFF151D26, FIELD = 0xFF0F151C,
            LINE = 0xFF243241, SHEET = 0xFF0E141B;

    interface IntPick { void pick(int i); }

    private Ui() { }

    static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(int color, float radiusPx, int strokeColor, int strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        if (strokePx > 0) g.setStroke(strokePx, strokeColor);
        return g;
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return t;
    }

    /** Judul bagian kecil berhuruf kapital. */
    static TextView label(Context c, String s) {
        TextView t = text(c, s.toUpperCase(), 11, CYAN, true);
        t.setLetterSpacing(0.1f);
        t.setPadding(0, dp(c, 4), 0, dp(c, 8));
        return t;
    }

    static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        int p = dp(c, 16);
        l.setPadding(p, dp(c, 12), p, p);
        l.setBackground(round(CARD, dp(c, 16), LINE, dp(c, 1)));
        return l;
    }

    static LinearLayout.LayoutParams gapTop(Context c, int dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(c, dp);
        return lp;
    }

    /** Pilihan bersegmen (seperti tab): satu aktif, berwarna toska. */
    static LinearLayout segmented(Context c, String[] labels, int selected, IntPick pick) {
        LinearLayout bar = row(c);
        int p = dp(c, 4);
        bar.setPadding(p, p, p, p);
        bar.setBackground(round(FIELD, dp(c, 14), LINE, dp(c, 1)));
        TextView[] items = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView t = text(c, labels[i], 13, TEXT, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(c, 6), dp(c, 9), dp(c, 6), dp(c, 9));
            items[i] = t;
            t.setOnClickListener(v -> {
                for (int j = 0; j < items.length; j++) styleSeg(c, items[j], j == idx);
                pick.pick(idx);
            });
            styleSeg(c, t, i == selected);
            bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        return bar;
    }

    private static void styleSeg(Context c, TextView t, boolean on) {
        t.setBackground(on ? round(CYAN, dp(c, 11), 0, 0) : null);
        t.setTextColor(on ? 0xFF0A1117 : MUTED);
    }

    /** Baris dengan judul, keterangan, dan sakelar. */
    static LinearLayout switchRow(Context c, String title, String sub, boolean on, Switch.OnCheckedChangeListener l) {
        LinearLayout r = row(c);
        r.setPadding(0, dp(c, 6), 0, dp(c, 6));
        LinearLayout t = col(c);
        t.addView(text(c, title, 15, TEXT, true));
        if (sub != null) t.addView(text(c, sub, 12, MUTED, false));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        Switch s = new Switch(c);
        s.setChecked(on);
        s.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{CYAN, 0xFF90A4AE}));
        s.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{0x8826C6DA, 0xFF37474F}));
        s.setOnCheckedChangeListener(l);
        r.addView(s);
        r.setOnClickListener(v -> s.toggle());
        return r;
    }

    /** Baris aksi yang bisa diketuk (judul + keterangan + panah). */
    static LinearLayout actionRow(Context c, String title, String sub, int titleColor, View.OnClickListener l) {
        LinearLayout r = row(c);
        r.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        r.setBackground(round(FIELD, dp(c, 12), LINE, dp(c, 1)));
        LinearLayout t = col(c);
        t.addView(text(c, title, 14, titleColor, true));
        if (sub != null) t.addView(text(c, sub, 12, MUTED, false));
        r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        r.addView(text(c, "›", 22, MUTED, false));
        r.setOnClickListener(l);
        return r;
    }

    static EditText field(Context c, String value, String hint) {
        EditText e = new EditText(c);
        e.setText(value);
        e.setHint(hint);
        e.setHintTextColor(0xFF546E7A);
        e.setTextColor(TEXT);
        e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_PHONE); // keypad angka + titik
        e.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        e.setBackground(round(FIELD, dp(c, 12), LINE, dp(c, 1)));
        return e;
    }

    static TextView button(Context c, String s, boolean primary, View.OnClickListener l) {
        TextView b = text(c, s, 14, primary ? 0xFF0A1117 : TEXT, true);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 18), dp(c, 11), dp(c, 18), dp(c, 11));
        b.setBackground(primary ? round(CYAN, dp(c, 12), 0, 0) : round(FIELD, dp(c, 12), LINE, dp(c, 1)));
        b.setOnClickListener(l);
        return b;
    }
}
