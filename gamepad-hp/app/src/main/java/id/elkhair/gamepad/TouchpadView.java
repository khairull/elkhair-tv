package id.elkhair.gamepad;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/**
 * Touchpad mouse: geser = gerakkan kursor di TV, ketuk = klik (sama dengan sentuhan layar di game),
 * dua jari naik/turun = gulir. Ketuk 2x lalu tahan-geser = seret (untuk membidik / menarik).
 */
class TouchpadView extends View {
    interface Listener {
        void move(int dx, int dy, int wheel);
        void button(boolean down);
        /** Mode layar sentuh (Wi-Fi): posisi pad = posisi di layar TV. */
        void touch(char action, float fx, float fy);
    }

    /** true: pad mewakili layar TV (sentuh langsung), false: mouse relatif. */
    boolean absolute;

    private final Listener l;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float lastX, lastY, startX, startY, accX, accY, accW;
    private long downAt, lastTapAt;
    private boolean moved, dragging, twoFinger;
    float speed = 1.6f;

    TouchpadView(Context c, Listener l) {
        super(c);
        this.l = l;
        bg.setColor(0xFF1E272C);
        text.setColor(0xFF607D8B);
        text.setTextAlign(Paint.Align.CENTER);
    }

    private boolean touching;
    private float tx, ty;

    @Override protected void onDraw(Canvas c) {
        float sw = Math.max(2f, getWidth() * 0.006f);
        rect.set(sw, sw, getWidth() - sw, getHeight() - sw);
        float r = Math.min(getWidth(), getHeight()) * 0.07f;
        bg.setStyle(Paint.Style.FILL);
        bg.setColor(touching || dragging ? 0xFF16212B : 0xFF111820);
        c.drawRoundRect(rect, r, r, bg);
        bg.setStyle(Paint.Style.STROKE);
        bg.setStrokeWidth(sw);
        bg.setColor(touching || dragging ? 0xFF26C6DA : 0xFF233040);
        c.drawRoundRect(rect, r, r, bg);
        bg.setStyle(Paint.Style.FILL);

        float cx = getWidth() / 2f, cy = getHeight() / 2f, s = Math.min(getWidth(), getHeight());
        int muted = 0xFF4E6275;
        Icons.draw(c, "touch", cx, cy - s * 0.1f, s * 0.2f, muted);
        text.setColor(muted);
        text.setTextSize(Math.min(getHeight() * 0.065f, getWidth() * 0.06f));
        String title = absolute ? "Layar TV" : "Touchpad";
        String hint = absolute ? "sentuh / usap" : dragging ? "menyeret" : "geser, ketuk = klik";
        c.drawText(title, cx, cy + s * 0.12f, text);
        text.setTextSize(text.getTextSize() * 0.8f);
        c.drawText(hint, cx, cy + s * 0.12f + text.getTextSize() * 1.5f, text);

        if (absolute && touching) { // titik sentuh
            bg.setColor(0x5526C6DA);
            c.drawCircle(tx, ty, s * 0.09f, bg);
            bg.setColor(0xFF26C6DA);
            c.drawCircle(tx, ty, s * 0.035f, bg);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (absolute) {
            float fx = Math.max(0f, Math.min(1f, e.getX() / getWidth())), fy = Math.max(0f, Math.min(1f, e.getY() / getHeight()));
            tx = e.getX();
            ty = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: touching = true; l.touch('d', fx, fy); break;
                case MotionEvent.ACTION_MOVE: l.touch('m', fx, fy); break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: touching = false; l.touch('u', fx, fy); break;
            }
            invalidate();
            return true;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                long now = e.getEventTime();
                lastX = startX = e.getX();
                lastY = startY = e.getY();
                moved = false;
                twoFinger = false;
                if (now - lastTapAt < 300) { // ketuk kedua → mulai seret
                    dragging = true;
                    l.button(true);
                    invalidate();
                }
                downAt = now;
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                if (e.getPointerCount() == 2) {
                    twoFinger = true;
                    lastY = avgY(e);
                }
                break;
            case MotionEvent.ACTION_MOVE: {
                if (twoFinger && e.getPointerCount() >= 2) {
                    float y = avgY(e);
                    accW += (lastY - y) / 25f;
                    lastY = y;
                    int w = (int) accW;
                    if (w != 0) { accW -= w; l.move(0, 0, w); }
                    moved = true;
                    break;
                }
                float x = e.getX(), y = e.getY();
                if (Math.hypot(x - startX, y - startY) > 12) moved = true;
                accX += (x - lastX) * speed;
                accY += (y - lastY) * speed;
                lastX = x;
                lastY = y;
                int dx = (int) accX, dy = (int) accY;
                if (dx != 0 || dy != 0) { accX -= dx; accY -= dy; l.move(dx, dy, 0); }
                break;
            }
            case MotionEvent.ACTION_UP: {
                long now = e.getEventTime();
                if (dragging) {
                    dragging = false;
                    l.button(false);
                    lastTapAt = 0;
                    invalidate();
                } else if (!moved && !twoFinger && now - downAt < 250) {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    l.button(true);
                    l.button(false);
                    lastTapAt = now;
                }
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                if (dragging) { dragging = false; l.button(false); invalidate(); }
                break;
        }
        return true;
    }

    private static float avgY(MotionEvent e) {
        float s = 0;
        for (int i = 0; i < e.getPointerCount(); i++) s += e.getY(i);
        return s / e.getPointerCount();
    }
}
