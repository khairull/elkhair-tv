package id.elkhair.gamepad;

import android.content.Context;

import java.io.File;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dadb.AdbKeyPair;
import dadb.AdbShellResponse;
import dadb.AdbShellStream;
import dadb.Dadb;

/**
 * Mode Wi-Fi: HP tersambung ke adb jaringan TV (port 5555), menaruh dirinya sendiri di /data/local/tmp lalu
 * menjalankan {@link Injector} di TV. Setelah itu setiap tombol dikirim sebagai satu baris teks dan TV menyuntikkan
 * tombol/sentuhan asli — berfungsi di semua game dan menu. Pertama kali, TV menanyakan "Izinkan debugging?".
 */
final class WifiLink {
    interface Listener { void onWifiState(String text, boolean connected); }

    private static final String REMOTE = "/data/local/tmp/elkhair-gamepad.apk";
    private static final int PORT = 27184;
    private volatile java.net.Socket sock;

    private final Context ctx;
    private final Listener l;
    private final LinkedBlockingQueue<String> out = new LinkedBlockingQueue<>();
    private volatile boolean connected, running;
    private volatile Dadb dadb;
    private volatile AdbShellStream shell;
    private Thread worker;

    WifiLink(Context ctx, Listener l) {
        this.ctx = ctx;
        this.l = l;
    }

    boolean isConnected() { return connected; }

    /** true kalau TV berhasil membuat gamepad virtual (uhid); kirim laporan HID mentah, bukan kode tombol. */
    boolean isUhid() { return uhid; }
    private volatile boolean uhid;

    void connect(String host) {
        disconnect();
        running = true;
        out.clear();
        worker = new Thread(() -> run(host), "wifi-link");
        worker.start();
    }

    void disconnect() {
        running = false;
        connected = false;
        out.offer("q");
        try { if (sock != null) sock.close(); } catch (Exception ignored) { }
        sock = null;
        try { if (shell != null) shell.close(); } catch (Exception ignored) { }
        try { if (dadb != null) dadb.close(); } catch (Exception ignored) { }
        shell = null;
        dadb = null;
        if (worker != null) worker.interrupt();
        worker = null;
    }

    /** Nama HP untuk ditampilkan di TV, aman untuk baris perintah shell (spasi jadi '_'). */
    private String phoneName() {
        String n = null;
        try { n = android.provider.Settings.Global.getString(ctx.getContentResolver(), "device_name"); } catch (Exception ignored) { }
        if (n == null || n.trim().isEmpty()) n = android.os.Build.MODEL;
        n = n.trim().replaceAll("[^A-Za-z0-9 ._-]", "").replace(' ', '_');
        if (n.isEmpty()) n = "HP";
        return n.length() > 40 ? n.substring(0, 40) : n;
    }

    void send(String line) {
        if (connected) out.offer(line);
    }

    private void run(String host) {
        try {
            l.onWifiState("Menyambung ke " + host + "… Kalau di TV muncul \"Izinkan debugging?\", pilih Selalu izinkan lalu Izinkan.", false);
            File priv = new File(ctx.getFilesDir(), "adbkey"), pub = new File(ctx.getFilesDir(), "adbkey.pub");
            if (!priv.exists() || !pub.exists()) AdbKeyPair.generate(priv, pub);
            AdbKeyPair keys = AdbKeyPair.read(priv, pub);
            Dadb d = Dadb.create(host, 5555, keys, 10000, 0);
            dadb = d;

            // Ukuran layar TV untuk sentuhan.
            AdbShellResponse size = d.shell("wm size");
            int w = 1920, h = 1080;
            Matcher m = Pattern.compile("(\\d+)x(\\d+)").matcher(size.getOutput());
            while (m.find()) { w = Integer.parseInt(m.group(1)); h = Integer.parseInt(m.group(2)); } // override menang

            // Taruh APK ini di TV (hanya kalau berubah) sebagai kelas untuk Injector.
            File apk = new File(ctx.getApplicationInfo().sourceDir);
            String remoteSize = d.shell("stat -c %s " + REMOTE + " 2>/dev/null").getOutput().trim();
            if (!remoteSize.equals(String.valueOf(apk.length()))) {
                l.onWifiState("Menyiapkan TV…", false);
                d.push(apk, REMOTE, 0644, System.currentTimeMillis());
            }

            AdbShellStream s = d.openShell("CLASSPATH=" + REMOTE + " exec app_process / " + Injector.class.getName()
                    + " " + w + " " + h + " " + PORT + " " + phoneName());
            shell = s;
            // Tunggu Injector siap mendengarkan, lalu sambung langsung lewat TCP (lebih cepat dari aliran adb).
            StringBuilder hello = new StringBuilder();
            long until = System.currentTimeMillis() + 15000;
            while (hello.indexOf("siap") < 0) {
                if (System.currentTimeMillis() > until) throw new java.io.IOException("TV tidak menjawab");
                dadb.AdbShellPacket pkt = s.read();
                if (pkt == null) throw new java.io.IOException("TV menutup sambungan");
                hello.append(new String(pkt.getPayload()));
                if (pkt instanceof dadb.AdbShellPacket.Exit) throw new java.io.IOException("penyuntik di TV berhenti: " + hello);
            }
            uhid = hello.indexOf("siap uhid") >= 0;
            sock = new java.net.Socket();
            sock.setTcpNoDelay(true);
            sock.connect(new java.net.InetSocketAddress(host, PORT), 5000);
            java.io.OutputStream os = sock.getOutputStream();
            connected = true;
            l.onWifiState("Terhubung (Wi-Fi) ke TV " + host + (uhid ? " · gamepad virtual" : ""), true);
            while (running) {
                String line = out.take();
                if (!running) break;
                StringBuilder sb = new StringBuilder(line).append('\n');
                String more;
                while ((more = out.poll()) != null) sb.append(more).append('\n');
                os.write(sb.toString().getBytes());
                os.flush();
            }
        } catch (InterruptedException ignored) {
        } catch (Throwable t) {
            String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
            if (running) l.onWifiState("Gagal tersambung ke TV: " + msg
                    + ". Pastikan TV menyala, satu Wi-Fi dengan HP, dan debug jaringan TV aktif.", false);
        } finally {
            boolean was = connected;
            connected = false;
            if (was && running) l.onWifiState("Sambungan Wi-Fi ke TV terputus. Ketuk Hubungkan.", false);
        }
    }
}
