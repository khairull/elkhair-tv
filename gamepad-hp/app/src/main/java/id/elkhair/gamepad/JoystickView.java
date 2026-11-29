package id.elkhair.gamepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * Joystick analog. Sentuh di mana saja di area ini, kenop mengikuti jari (dibatasi lingkaran) dan kembali ke tengah
 * saat dilepas. Keluaran x/y -1..1. Di mode D-pad, arah dipotong ke 8 arah.
 */
class JoystickView extends View {
    interface Listener { void stick(float x, float y); }

    private final Listener l;
    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG),
            knob = new Paint(Paint.ANTI_ALIAS_FLAG), knobRing = new Paint(Paint.ANTI_ALIAS_FLAG),
            chevron = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float kx, ky; // posisi kenop relatif -1..1
    private int pointer = -1;
    private boolean active;
    private int lastDir = -1;
    int accent = 0xFF26C6DA;

    JoystickView(Context c, Listener l) {
        super(c);
        this.l = l;
        ring.setStyle(Paint.Style.STROKE);
        knobRing.setStyle(Paint.Style.STROKE);
        chevron.setStyle(Paint.Style.STROKE);
        chevron.setStrokeCap(Paint.Cap.ROUND);
        chevron.setStrokeJoin(Paint.Join.ROUND);
    }

    private float radius() { return Math.min(getWidth(), getHeight()) / 2f * 0.9f; }

    @Override protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = radius();
        base.setShader(new RadialGradient(cx, cy, r, 0xFF1F2A36, 0xFF121820, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r, base);
        ring.setStrokeWidth(r * 0.025f);
        ring.setColor(active ? accent : 0xFF2C3A48);
        c.drawCircle(cx, cy, r, ring);
        ring.setColor(0x332C3A48);
        c.drawCircle(cx, cy, r * 0.62f, ring);

        chevron.setStrokeWidth(r * 0.035f);
        for (int i = 0; i < 4; i++) {
            boolean lit = active && dirLit(i);
            chevron.setColor(lit ? accent : 0xFF3D4E60);
            c.save();
            c.rotate(i * 90, cx, cy);
            Path p = new Path();
            float tip = cy - r * 0.86f, w = r * 0.09f;
            p.moveTo(cx - w, tip + w);
            p.lineTo(cx, tip);
            p.lineTo(cx + w, tip + w);
            c.drawPath(p, chevron);
            c.restore();
        }

        float kr = r * 0.4f, x = cx + kx * (r - kr * 0.55f), y = cy + ky * (r - kr * 0.55f);
        if (active) {
            glow.setShader(new RadialGradient(x, y, kr * 1.6f, (accent & 0x00FFFFFF) | 0x55000000, 0x00000000, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, kr * 1.6f, glow);
        }
        knob.setShader(new RadialGradient(x - kr * 0.3f, y - kr * 0.35f, kr * 1.3f, 0xFF4A5A6C, 0xFF1A222C, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, kr, knob);
        knobRing.setStrokeWidth(r * 0.02f);
        knobRing.setColor(active ? accent : 0xFF55687C);
        c.drawCircle(x, y, kr, knobRing);
        knobRing.setColor(0x22FFFFFF);
        c.drawCircle(x, y, kr * 0.62f, knobRing);
    }

    private boolean dirLit(int i) {
        switch (i) {
            case 0: return ky < -0.4f;
            case 1: return kx > 0.4f;
            case 2: return ky > 0.4f;
            default: return kx < -0.4f;
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            pointer = e.getPointerId(0);
            active = true;
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            track(e.getX(), e.getY());
        } else if (a == MotionEvent.ACTION_MOVE) {
            int i = e.findPointerIndex(pointer);
            if (i >= 0) track(e.getX(i), e.getY(i));
        } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL
                || (a == MotionEvent.ACTION_POINTER_UP && e.getPointerId(e.getActionIndex()) == pointer)) {
            release();
        }
        return true;
    }

    private void track(float px, float py) {
        float r = radius() * 0.75f; // jarak penuh sedikit sebelum tepi
        float dx = (px - getWidth() / 2f) / r, dy = (py - getHeight() / 2f) / r;
        float m = (float) Math.hypot(dx, dy);
        if (m > 1f) { dx /= m; dy /= m; m = 1f; }
        if (m < 0.12f) { dx = 0; dy = 0; } // zona mati
        kx = dx;
        ky = dy;
        int dir = m < 0.4f ? -1 : (int) Math.round((Math.atan2(dy, dx) + Math.PI) / (Math.PI / 4)) % 8;
        if (dir != lastDir) {
            if (dir >= 0) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            lastDir = dir;
        }
        l.stick(kx, ky);
        invalidate();
    }

    void release() {
        pointer = -1;
        active = false;
        lastDir = -1;
        if (kx != 0 || ky != 0) { kx = 0; ky = 0; l.stick(0, 0); }
        invalidate();
    }
}
