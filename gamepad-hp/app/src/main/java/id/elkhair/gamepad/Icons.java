package id.elkhair.gamepad;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Ikon garis sederhana, digambar langsung (tanpa berkas gambar). s = ukuran kotak ikon. */
final class Icons {
    private Icons() { }

    static void draw(Canvas c, String name, float cx, float cy, float s, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.1f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
        f.setColor(color);
        f.setStyle(Paint.Style.FILL);
        float h = s / 2f;
        Path path = new Path();
        switch (name) {
            case "back": // panah melengkung kembali
                path.moveTo(cx - h * 0.2f, cy - h * 0.75f);
                path.lineTo(cx - h * 0.75f, cy - h * 0.25f);
                path.lineTo(cx - h * 0.2f, cy + h * 0.25f);
                c.drawPath(path, p);
                path.reset();
                path.moveTo(cx - h * 0.7f, cy - h * 0.25f);
                path.lineTo(cx + h * 0.2f, cy - h * 0.25f);
                path.quadTo(cx + h * 0.8f, cy - h * 0.25f, cx + h * 0.8f, cy + h * 0.25f);
                path.quadTo(cx + h * 0.8f, cy + h * 0.75f, cx + h * 0.2f, cy + h * 0.75f);
                path.lineTo(cx - h * 0.3f, cy + h * 0.75f);
                c.drawPath(path, p);
                break;
            case "home":
                path.moveTo(cx - h * 0.8f, cy - h * 0.05f);
                path.lineTo(cx, cy - h * 0.8f);
                path.lineTo(cx + h * 0.8f, cy - h * 0.05f);
                c.drawPath(path, p);
                path.reset();
                path.moveTo(cx - h * 0.55f, cy - h * 0.25f);
                path.lineTo(cx - h * 0.55f, cy + h * 0.75f);
                path.lineTo(cx + h * 0.55f, cy + h * 0.75f);
                path.lineTo(cx + h * 0.55f, cy - h * 0.25f);
                c.drawPath(path, p);
                break;
            case "menu":
                for (int i = -1; i <= 1; i++) c.drawLine(cx - h * 0.7f, cy + i * h * 0.5f, cx + h * 0.7f, cy + i * h * 0.5f, p);
                break;
            case "play": // play/pause
                path.moveTo(cx - h * 0.75f, cy - h * 0.65f);
                path.lineTo(cx + h * 0.05f, cy);
                path.lineTo(cx - h * 0.75f, cy + h * 0.65f);
                path.close();
                c.drawPath(path, f);
                c.drawLine(cx + h * 0.35f, cy - h * 0.6f, cx + h * 0.35f, cy + h * 0.6f, p);
                c.drawLine(cx + h * 0.75f, cy - h * 0.6f, cx + h * 0.75f, cy + h * 0.6f, p);
                break;
            case "voldown":
            case "volup":
                path.moveTo(cx - h * 0.85f, cy - h * 0.3f);
                path.lineTo(cx - h * 0.5f, cy - h * 0.3f);
                path.lineTo(cx - h * 0.05f, cy - h * 0.75f);
                path.lineTo(cx - h * 0.05f, cy + h * 0.75f);
                path.lineTo(cx - h * 0.5f, cy + h * 0.3f);
                path.lineTo(cx - h * 0.85f, cy + h * 0.3f);
                path.close();
                c.drawPath(path, f);
                c.drawLine(cx + h * 0.3f, cy, cx + h * 0.9f, cy, p);
                if (name.equals("volup")) c.drawLine(cx + h * 0.6f, cy - h * 0.3f, cx + h * 0.6f, cy + h * 0.3f, p);
                break;
            case "gear": {
                float r = h * 0.62f;
                for (int i = 0; i < 8; i++) {
                    double a = Math.PI * 2 * i / 8;
                    c.drawLine(cx + (float) Math.cos(a) * r, cy + (float) Math.sin(a) * r,
                            cx + (float) Math.cos(a) * h * 0.9f, cy + (float) Math.sin(a) * h * 0.9f, p);
                }
                c.drawCircle(cx, cy, r, p);
                c.drawCircle(cx, cy, h * 0.22f, f);
                break;
            }
            case "link": // TV dengan gelombang wifi
                c.drawRoundRect(new RectF(cx - h * 0.85f, cy - h * 0.35f, cx + h * 0.85f, cy + h * 0.6f), h * 0.12f, h * 0.12f, p);
                c.drawLine(cx - h * 0.35f, cy + h * 0.85f, cx + h * 0.35f, cy + h * 0.85f, p);
                c.drawArc(new RectF(cx - h * 0.45f, cy - h * 0.95f, cx + h * 0.45f, cy - h * 0.15f), 220, 100, false, p);
                break;
            case "select": // dua kotak bertumpuk
                c.drawRoundRect(new RectF(cx - h * 0.8f, cy - h * 0.6f, cx + h * 0.25f, cy + h * 0.3f), h * 0.12f, h * 0.12f, p);
                c.drawRoundRect(new RectF(cx - h * 0.25f, cy - h * 0.2f, cx + h * 0.8f, cy + h * 0.7f), h * 0.12f, h * 0.12f, f);
                break;
            case "start":
                for (int i = -1; i <= 1; i++) c.drawLine(cx - h * 0.55f, cy + i * h * 0.42f, cx + h * 0.55f, cy + i * h * 0.42f, p);
                break;
            case "touch": // jari menunjuk + gelombang sentuh
                c.drawCircle(cx - h * 0.15f, cy - h * 0.45f, h * 0.22f, p);
                c.drawArc(new RectF(cx - h * 0.65f, cy - h * 0.95f, cx + h * 0.35f, cy + h * 0.05f), 200, 140, false, p);
                path.moveTo(cx - h * 0.15f, cy - h * 0.2f);
                path.lineTo(cx - h * 0.15f, cy + h * 0.45f);
                path.lineTo(cx - h * 0.45f, cy + h * 0.2f);
                c.drawPath(path, p);
                path.reset();
                path.moveTo(cx - h * 0.15f, cy + h * 0.05f);
                path.lineTo(cx + h * 0.55f, cy + h * 0.2f);
                path.lineTo(cx + h * 0.45f, cy + h * 0.9f);
                path.lineTo(cx - h * 0.05f, cy + h * 0.9f);
                path.lineTo(cx - h * 0.15f, cy + h * 0.45f);
                c.drawPath(path, p);
                break;
        }
    }
}
