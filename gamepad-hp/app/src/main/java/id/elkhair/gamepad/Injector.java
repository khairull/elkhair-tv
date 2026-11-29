package id.elkhair.gamepad;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

/**
 * Berjalan DI TV sebagai proses shell (dijalankan HP lewat adb Wi-Fi):
 *   CLASSPATH=/data/local/tmp/elkhair-gamepad.apk app_process / id.elkhair.gamepad.Injector LEBAR TINGGI
 * Membaca perintah per baris dari stdin lalu menyuntikkan tombol/sentuhan asli ke TV:
 *   k d|u KEYCODE [g]   tombol turun/naik (g = sumber gamepad)
 *   t d|m|u FX FY       sentuhan, posisi dalam pecahan 0..1 dari layar
 *   r HEX               laporan HID mentah (byte pertama = report ID) untuk gamepad virtual uhid
 * Gamepad virtual dibuat lewat /dev/uhid (shell boleh: grup uhid), jadi TV melihatnya sebagai gamepad/keyboard/mouse
 * fisik — game yang hanya menerima perangkat asli (mis. BB Racing) pun bisa.
 */
public final class Injector {
    public static void main(String[] args) throws Exception {
        int w = args.length > 1 ? Integer.parseInt(args[0]) : 1920;
        int h = args.length > 1 ? Integer.parseInt(args[1]) : 1080;
        Class<?> imc = Class.forName("android.hardware.input.InputManager");
        Object im = imc.getMethod("getInstance").invoke(null);
        Method inject = imc.getMethod("injectInputEvent", InputEvent.class, int.class);
        // Nama perangkat HP (arg ke-4, spasi diganti '_'); ditampilkan di layar Gamepad TV pada TV.
        String phone = args.length > 3 ? args[3].replace('_', ' ') : "HP";
        boolean uhidOk = new java.io.File("/dev/uhid").canWrite();
        String mode = uhidOk ? "uhid" : "key";
        java.io.RandomAccessFile uhid = null;
        BufferedReader r;
        if (args.length > 2) {
            // Mode soket: terima satu sambungan TCP langsung dari HP (tanpa Nagle, jeda kecil), lalu tutup pendengar.
            java.net.ServerSocket ss = new java.net.ServerSocket(Integer.parseInt(args[2]));
            ss.setSoTimeout(20000);
            System.out.println("siap " + mode + " " + w + "x" + h);
            System.out.flush();
            java.net.Socket sock = ss.accept();
            ss.close();
            sock.setTcpNoDelay(true);
            String ip = sock.getInetAddress().getHostAddress();
            if (uhidOk) uhid = openUhid(NAME_PREFIX + phone + " | " + ip);
            r = new BufferedReader(new InputStreamReader(sock.getInputStream()));
        } else {
            if (uhidOk) uhid = openUhid(NAME_PREFIX + phone);
            System.out.println("siap " + mode + " " + w + "x" + h);
            System.out.flush();
            r = new BufferedReader(new InputStreamReader(System.in));
        }
        long touchDown = 0;
        String line;
        while ((line = r.readLine()) != null) {
            String[] p = line.trim().split(" ");
            try {
                long now = SystemClock.uptimeMillis();
                if (p[0].equals("k") && p.length >= 3) {
                    int action = p[1].equals("d") ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP;
                    int code = Integer.parseInt(p[2]);
                    int src = p.length > 3 ? (InputDevice.SOURCE_GAMEPAD | InputDevice.SOURCE_KEYBOARD) : InputDevice.SOURCE_KEYBOARD;
                    KeyEvent e = new KeyEvent(now, now, action, code, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                            KeyEvent.FLAG_FROM_SYSTEM, src);
                    inject.invoke(im, e, 0);
                } else if (p[0].equals("t") && p.length >= 4) {
                    int action = p[1].equals("d") ? MotionEvent.ACTION_DOWN
                            : p[1].equals("u") ? MotionEvent.ACTION_UP : MotionEvent.ACTION_MOVE;
                    float x = Float.parseFloat(p[2]) * w, y = Float.parseFloat(p[3]) * h;
                    if (action == MotionEvent.ACTION_DOWN) touchDown = now;
                    MotionEvent e = MotionEvent.obtain(touchDown, now, action, x, y, 0);
                    e.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                    inject.invoke(im, e, 0);
                    e.recycle();
                } else if (p[0].equals("r") && p.length >= 2 && uhid != null) {
                    byte[] rep = hex(p[1]);
                    byte[] ev = new byte[4 + 2 + 4096];
                    le32(ev, 0, UHID_INPUT2);
                    le16(ev, 4, rep.length);
                    System.arraycopy(rep, 0, ev, 6, rep.length);
                    synchronized (uhid) { uhid.write(ev); }
                } else if (p[0].equals("q")) {
                    break;
                }
            } catch (Throwable t) {
                System.out.println("galat " + t);
                System.out.flush();
            }
        }
        if (uhid != null) {
            try { byte[] ev = new byte[EV_SIZE]; le32(ev, 0, UHID_DESTROY); uhid.write(ev); uhid.close(); } catch (Exception ignored) { }
        }
    }

    // ---------- uhid ----------
    private static final int UHID_DESTROY = 1, UHID_GET_REPORT = 9, UHID_GET_REPORT_REPLY = 10, UHID_CREATE2 = 11,
            UHID_INPUT2 = 12, UHID_SET_REPORT = 13, UHID_SET_REPORT_REPLY = 14;
    private static final int EV_SIZE = 4376; // sizeof(struct uhid_event)

    /** Awalan nama perangkat; dipakai layar TV untuk mengenali gamepad dari HP. */
    static final String NAME_PREFIX = "eL Khair Gamepad | ";

    private static java.io.RandomAccessFile openUhid(String devName) {
        try {
            java.io.RandomAccessFile out = new java.io.RandomAccessFile("/dev/uhid", "rw");
            byte[] ev = new byte[EV_SIZE];
            le32(ev, 0, UHID_CREATE2);
            byte[] name = devName.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if (name.length > 127) name = java.util.Arrays.copyOf(name, 127);
            System.arraycopy(name, 0, ev, 4, name.length);
            byte[] rd = Hid.DESCRIPTOR;
            le16(ev, 260, rd.length);
            le16(ev, 262, 0x03);      // BUS_USB
            le32(ev, 264, 0x1209);    // vendor (pid.codes)
            le32(ev, 268, 0x2701);    // product
            le32(ev, 272, 0x0100);    // version
            System.arraycopy(rd, 0, ev, 280, rd.length);
            out.write(ev);
            // Jawab permintaan dari kernel supaya tidak menunggu timeout.
            readerFor(out);
            return out;
        } catch (Throwable e) {
            System.out.println("uhid gagal: " + e);
            System.out.flush();
            return null;
        }
    }

    private static void readerFor(java.io.RandomAccessFile out) {
        java.io.RandomAccessFile in = out;
        Thread t = new Thread(() -> {
            byte[] ev = new byte[EV_SIZE + 64];
            try {
                while (true) {
                    int n = in.read(ev);
                    if (n < 4) continue;
                    int type = (ev[0] & 0xFF) | (ev[1] & 0xFF) << 8 | (ev[2] & 0xFF) << 16 | (ev[3] & 0xFF) << 24;
                    if (type == UHID_GET_REPORT || type == UHID_SET_REPORT) {
                        byte[] rep = new byte[EV_SIZE];
                        le32(rep, 0, type == UHID_GET_REPORT ? UHID_GET_REPORT_REPLY : UHID_SET_REPORT_REPLY);
                        System.arraycopy(ev, 4, rep, 4, 4); // id
                        le16(rep, 8, type == UHID_GET_REPORT ? 5 : 0); // GET: EIO (tidak didukung), SET: sukses
                        synchronized (out) { out.write(rep); }
                    }
                }
            } catch (Exception ignored) { }
        });
        t.setDaemon(true);
        t.start();
    }

    private static void le16(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >> 8); }

    private static void le32(byte[] b, int o, int v) { le16(b, o, v); le16(b, o + 2, v >> 16); }

    private static byte[] hex(String s) {
        byte[] b = new byte[s.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return b;
    }
}
