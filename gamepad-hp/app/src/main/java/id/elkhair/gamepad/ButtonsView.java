package id.elkhair.gamepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;

/** Kumpulan tombol dalam satu view, multi-sentuh (bisa tekan beberapa tombol sekaligus). */
class ButtonsView extends View {
    interface OnPress { void press(boolean down); }

    static final int FACE = 0, FLAT = 1, PILL = 2;

    static final class Btn {
        final String label, icon;
        final float cx, cy, rw, rh; // posisi & ukuran relatif terhadap view (0..1)
        final int color, style;
        final OnPress cb;
        boolean down;
        final RectF rect = new RectF();

        Btn(String label, String icon, int style, float cx, float cy, float rw, float rh, int color, OnPress cb) {
            this.label = label; this.icon = icon; this.style = style;
            this.cx = cx; this.cy = cy; this.rw = rw; this.rh = rh; this.color = color; this.cb = cb;
        }
    }

    private final ArrayList<Btn> btns = new ArrayList<>();
    private final Btn[] byPointer = new Btn[16];
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG),
            text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean square;

    /** square=true: rw/rh dihitung dari sisi terpendek supaya tombol tetap bulat. */
    ButtonsView(Context c, boolean square) {
        super(c);
        this.square = square;
        stroke.setStyle(Paint.Style.STROKE);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
    }

    /** Tombol bulat bergaya gamepad (huruf berwarna dengan cincin). */
    ButtonsView face(String label, float cx, float cy, float r, int color, OnPress cb) {
        btns.add(new Btn(label, null, FACE, cx, cy, r, r, color, cb));
        return this;
    }

    /** Tombol datar berikon. */
    ButtonsView icon(String icon, float cx, float cy, float rw, float rh, OnPress cb) {
        btns.add(new Btn(null, icon, FLAT, cx, cy, rw, rh, 0xFF26C6DA, cb));
        return this;
    }

    /** Tombol kapsul bertulisan pendek (L, R). */
    ButtonsView pill(String label, float cx, float cy, float rw, float rh, OnPress cb) {
        btns.add(new Btn(label, null, PILL, cx, cy, rw, rh, 0xFF26C6DA, cb));
        return this;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float s = Math.min(w, h);
        float sw = square ? s : w, sh = square ? s : h;
        float ox = (w - sw) / 2f, oy = (h - sh) / 2f;
        for (Btn b : btns) {
            float x = ox + b.cx * sw, y = oy + b.cy * sh, rx = b.rw * sw, ry = b.rh * sh;
            b.rect.set(x - rx, y - ry, x + rx, y + ry);
        }
    }

    @Override protected void onDraw(Canvas c) {
        for (Btn b : btns) {
            float cx = b.rect.centerX(), cy = b.rect.centerY();
            float r = Math.min(b.rect.width(), b.rect.height()) / 2f;
            switch (b.style) {
                case FACE: {
                    if (b.down) {
                        fill.setShader(null);
                        fill.setColor(b.color);
                    } else {
                        fill.setShader(new RadialGradient(cx - r * 0.3f, cy - r * 0.35f, r * 1.4f, 0xFF2A3644, 0xFF141B23, Shader.TileMode.CLAMP));
                    }
                    c.drawCircle(cx, cy, r, fill);
                    fill.setShader(null);
                    stroke.setStrokeWidth(r * 0.07f);
                    stroke.setColor(b.color);
                    c.drawCircle(cx, cy, r * 0.96f, stroke);
                    text.setColor(b.down ? 0xFFFFFFFF : b.color);
                    text.setTextSize(r * 0.85f);
                    c.drawText(b.label, cx, cy - (text.descent() + text.ascent()) / 2f, text);
                    break;
                }
                case FLAT: {
                    fill.setShader(null);
                    fill.setColor(b.down ? 0xFF26C6DA : 0xFF1B232D);
                    c.drawRoundRect(b.rect, r * 0.55f, r * 0.55f, fill);
                    stroke.setStrokeWidth(Math.max(1f, r * 0.04f));
                    stroke.setColor(0xFF2A3644);
                    if (!b.down) c.drawRoundRect(b.rect, r * 0.55f, r * 0.55f, stroke);
                    Icons.draw(c, b.icon, cx, cy, r * 1.05f, b.down ? 0xFF0E1419 : 0xFFCFD8DC);
                    break;
                }
                default: { // PILL
                    fill.setShader(null);
                    fill.setColor(b.down ? 0xFF26C6DA : 0xFF1B232D);
                    c.drawRoundRect(b.rect, r, r, fill);
                    stroke.setStrokeWidth(Math.max(1f, r * 0.06f));
                    stroke.setColor(b.down ? 0xFF26C6DA : 0xFF2F3D4C);
                    c.drawRoundRect(b.rect, r, r, stroke);
                    text.setColor(b.down ? 0xFF0E1419 : 0xFFCFD8DC);
                    text.setTextSize(r * 0.9f);
                    c.drawText(b.label, cx, cy - (text.descent() + text.ascent()) / 2f, text);
                }
            }
        }
    }

    private Btn hit(float x, float y) {
        Btn best = null;
        float bd = Float.MAX_VALUE;
        for (Btn b : btns) {
            // Area sentuh sedikit lebih besar dari gambar tombol.
            float padX = b.rect.width() * 0.18f, padY = b.rect.height() * 0.18f;
            if (x < b.rect.left - padX || x > b.rect.right + padX || y < b.rect.top - padY || y > b.rect.bottom + padY) continue;
            float d = (x - b.rect.centerX()) * (x - b.rect.centerX()) + (y - b.rect.centerY()) * (y - b.rect.centerY());
            if (d < bd) { bd = d; best = b; }
        }
        return best;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        switch (a) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) {
                    if (a != MotionEvent.ACTION_MOVE && i != e.getActionIndex()) continue;
                    int id = e.getPointerId(i);
                    if (id >= byPointer.length) continue;
                    set(id, hit(e.getX(i), e.getY(i)));
                }
                break;
            case MotionEvent.ACTION_POINTER_UP: {
                int id = e.getPointerId(e.getActionIndex());
                if (id < byPointer.length) set(id, null);
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                for (int id = 0; id < byPointer.length; id++) set(id, null);
                break;
        }
        return true;
    }

    private void set(int pointer, Btn b) {
        Btn old = byPointer[pointer];
        if (old == b) return;
        byPointer[pointer] = b;
        if (old != null && !heldByOther(old)) { old.down = false; old.cb.press(false); }
        if (b != null && !b.down) {
            b.down = true;
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            b.cb.press(true);
        }
        invalidate();
    }

    private boolean heldByOther(Btn b) {
        for (Btn x : byPointer) if (x == b) return true;
        return false;
    }

    void releaseAll() {
        for (int id = 0; id < byPointer.length; id++) set(id, null);
    }
}
