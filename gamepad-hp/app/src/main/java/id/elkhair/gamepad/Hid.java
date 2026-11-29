package id.elkhair.gamepad;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * HP menjadi perangkat Bluetooth HID (keyboard + tombol media + mouse + gamepad) lewat API BluetoothHidDevice
 * (Android 9+). TV melihatnya sebagai gamepad/keyboard Bluetooth biasa, jadi tidak perlu aplikasi apa pun di TV.
 */
@SuppressLint("MissingPermission")
final class Hid {
    interface Listener { void onState(String text, boolean connected); }

    static final int ID_KEYBOARD = 1, ID_CONSUMER = 2, ID_MOUSE = 3, ID_GAMEPAD = 4;

    // Usage keyboard (HID Usage Page 0x07)
    static final int K_RIGHT = 0x4F, K_LEFT = 0x50, K_DOWN = 0x51, K_UP = 0x52, K_ENTER = 0x28, K_ESC = 0x29, K_SPACE = 0x2C;
    // Usage consumer (HID Usage Page 0x0C)
    static final int C_BACK = 0x224, C_HOME = 0x223, C_MENU = 0x40, C_PLAY = 0xCD, C_VOL_UP = 0xE9, C_VOL_DOWN = 0xEA, C_MUTE = 0xE2;
    // Bit tombol gamepad. Linux memetakan tombol HID ke-n → BTN_GAMEPAD+n-1 → Android BUTTON_A, B, C, X, Y, Z, L1, R1, L2, R2, SELECT, START.
    static final int G_A = 0, G_B = 1, G_X = 3, G_Y = 4, G_L1 = 6, G_R1 = 7, G_L2 = 8, G_R2 = 9, G_SELECT = 10, G_START = 11;

    static final byte[] DESCRIPTOR = bytes(
            // Keyboard, report 1: [modifier, reserved, key1..key6]
            0x05, 0x01, 0x09, 0x06, 0xA1, 0x01, 0x85, ID_KEYBOARD,
            0x05, 0x07, 0x19, 0xE0, 0x29, 0xE7, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x08, 0x81, 0x02,
            0x95, 0x01, 0x75, 0x08, 0x81, 0x01,
            0x95, 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65, 0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81, 0x00,
            0xC0,
            // Consumer control, report 2: [usage lo, usage hi]
            0x05, 0x0C, 0x09, 0x01, 0xA1, 0x01, 0x85, ID_CONSUMER,
            0x15, 0x00, 0x26, 0xFF, 0x03, 0x19, 0x00, 0x2A, 0xFF, 0x03, 0x75, 0x10, 0x95, 0x01, 0x81, 0x00,
            0xC0,
            // Mouse, report 3: [buttons, dx, dy, wheel]
            0x05, 0x01, 0x09, 0x02, 0xA1, 0x01, 0x85, ID_MOUSE, 0x09, 0x01, 0xA1, 0x00,
            0x05, 0x09, 0x19, 0x01, 0x29, 0x03, 0x15, 0x00, 0x25, 0x01, 0x95, 0x03, 0x75, 0x01, 0x81, 0x02,
            0x95, 0x01, 0x75, 0x05, 0x81, 0x01,
            0x05, 0x01, 0x09, 0x30, 0x09, 0x31, 0x09, 0x38, 0x15, 0x81, 0x25, 0x7F, 0x75, 0x08, 0x95, 0x03, 0x81, 0x06,
            0xC0, 0xC0,
            // Gamepad, report 4: [buttons lo, buttons hi, hat(4 bit)+pad, x, y]
            0x05, 0x01, 0x09, 0x05, 0xA1, 0x01, 0x85, ID_GAMEPAD,
            0x05, 0x09, 0x19, 0x01, 0x29, 0x10, 0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95, 0x10, 0x81, 0x02,
            0x05, 0x01, 0x09, 0x39, 0x15, 0x00, 0x25, 0x07, 0x35, 0x00, 0x46, 0x3B, 0x01, 0x65, 0x14, 0x75, 0x04, 0x95, 0x01, 0x81, 0x42,
            0x65, 0x00, 0x75, 0x04, 0x95, 0x01, 0x81, 0x01,
            0x09, 0x30, 0x09, 0x31, 0x15, 0x81, 0x25, 0x7F, 0x75, 0x08, 0x95, 0x02, 0x81, 0x02,
            // Pemicu analog: Rem (LT) & Gas (RT) -> ABS_BRAKE/ABS_GAS -> Android AXIS_BRAKE/AXIS_GAS
            0x05, 0x02, 0x09, 0xC5, 0x09, 0xC4, 0x15, 0x00, 0x26, 0xFF, 0x00, 0x75, 0x08, 0x95, 0x02, 0x81, 0x02,
            0xC0);

    private static Hid inst;

    static synchronized Hid get(Context c) {
        if (inst == null) inst = new Hid(c.getApplicationContext());
        return inst;
    }

    private final Context ctx;
    private final BluetoothAdapter adapter;
    private final SharedPreferences prefs;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor exec = Executors.newSingleThreadExecutor();
    private BluetoothHidDevice hid;
    private BluetoothDevice host;
    private boolean registered, starting, wasConnecting;
    private BluetoothDevice repairing;
    private Listener listener;
    private String stateText = "Menyiapkan…";

    private final ArrayList<Integer> keys = new ArrayList<>();
    private int gpButtons, hat = 8, mouseButtons, axX, axY, brake, gas;

    private Hid(Context ctx) {
        this.ctx = ctx;
        BluetoothManager bm = ctx.getSystemService(BluetoothManager.class);
        adapter = bm != null ? bm.getAdapter() : null;
        prefs = ctx.getSharedPreferences("gamepad", Context.MODE_PRIVATE);
    }

    void setListener(Listener l) {
        listener = l;
        if (l != null) l.onState(stateText, isConnected());
    }

    private BleHid ble;
    private WifiLink wifi;
    private final java.util.HashSet<Integer> wifiHeld = new java.util.HashSet<>();
    private int wifiConsumer;

    static final String LINK_BT = "bt", LINK_BLE = "ble", LINK_WIFI = "wifi";

    String link() { return prefs.getString("link", LINK_WIFI); }
    boolean isBleMode() { return LINK_BLE.equals(link()); }
    boolean isWifiMode() { return LINK_WIFI.equals(link()); }

    /** Ganti jalur: Bluetooth biasa (HID klasik), Bluetooth LE (HOGP), atau Wi-Fi (adb jaringan TV). */
    void setLink(String link) {
        stop();
        prefs.edit().putString("link", link).apply();
        start();
    }

    String wifiHost() { return prefs.getString("wifiHost", ""); }

    void connectWifi(String host) {
        prefs.edit().putString("wifiHost", host).apply();
        if (wifi == null) wifi = new WifiLink(ctx, (text, ok) -> state("[Wi-Fi] " + text));
        wifi.connect(host);
    }

    boolean isConnected() { return host != null || (ble != null && ble.host() != null) || (wifi != null && wifi.isConnected()); }
    boolean isReady() { return isWifiMode() || ble != null || (hid != null && registered); }
    BluetoothAdapter adapter() { return adapter; }

    String hostName() {
        try { return host == null ? null : host.getName(); } catch (SecurityException e) { return null; }
    }

    void start() {
        if (isWifiMode()) {
            if (wifi != null) return; // sedang/sudah tersambung; sambung ulang lewat tombol Hubungkan
            String h = wifiHost();
            if (!h.isEmpty()) connectWifi(h);
            else state("[Wi-Fi] Ketuk Hubungkan lalu isi alamat IP TV.");
            return;
        }
        if (adapter == null) { state("HP ini tidak punya Bluetooth."); return; }
        if (!adapter.isEnabled()) { state("Bluetooth HP mati. Nyalakan dulu."); return; }
        if (isBleMode()) {
            if (ble != null) return;
            ble = new BleHid(ctx, DESCRIPTOR, (text, dev) -> state("[BLE] " + text));
            if (!ble.start()) ble = null;
            return;
        }
        if (hid != null) { if (!registered) register(); return; }
        if (starting) return;
        starting = true;
        boolean ok;
        try {
            ok = adapter.getProfileProxy(ctx, profileListener, BluetoothProfile.HID_DEVICE);
        } catch (SecurityException e) {
            ok = false;
        }
        if (ok) {
            // Sebagian HP (dan TV) menerima permintaan tapi tidak pernah menyediakan profil HID Device.
            main.postDelayed(() -> {
                if (starting && hid == null) {
                    starting = false;
                    state("HP ini tidak mendukung mode gamepad Bluetooth (HID Device).");
                }
            }, 5000);
        } else {
            starting = false;
            state("HP ini tidak mendukung mode gamepad Bluetooth (HID Device).");
        }
    }

    void stop() {
        if (ble != null) { ble.stop(); ble = null; }
        if (wifi != null) { wifi.disconnect(); wifi = null; }
        wifiHeld.clear();
        try {
            if (hid != null) {
                if (host != null) hid.disconnect(host);
                hid.unregisterApp();
                adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid);
            }
        } catch (Exception ignored) { }
        hid = null;
        host = null;
        registered = false;
        starting = false;
        state("Berhenti.");
    }

    void connect(BluetoothDevice d) {
        if (!isReady()) { state("Belum siap, tunggu sebentar…"); return; }
        try {
            if (host != null && !host.equals(d)) hid.disconnect(host);
            prefs.edit().putString("last", d.getAddress()).apply();
            state("Menghubungkan ke " + name(d) + "…");
            if (!hid.connect(d)) state("Gagal menghubungkan ke " + name(d) + ".");
        } catch (SecurityException e) {
            state("Izin Bluetooth belum diberikan.");
        }
    }

    /**
     * Hapus pasangan lalu pasangkan ulang selagi mode gamepad aktif, supaya TV membaca ulang daftar layanan HP dan
     * melihat layanan gamepad (HID). Perlu kalau HP dulu dipasangkan saat mode gamepad belum aktif.
     */
    void repair(BluetoothDevice d) {
        if (!isReady()) { state("Belum siap, tunggu sebentar…"); return; }
        repairing = d;
        prefs.edit().putString("last", d.getAddress()).apply();
        try {
            if (host != null) hid.disconnect(host);
            ctx.registerReceiver(bondReceiver, new IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED));
        } catch (Exception ignored) { }
        boolean removed = false;
        try {
            if (d.getBondState() == BluetoothDevice.BOND_BONDED)
                removed = (Boolean) BluetoothDevice.class.getMethod("removeBond").invoke(d);
        } catch (Exception ignored) { }
        if (removed) state("Menghapus pasangan lama dengan " + name(d) + "…");
        else bond(d);
    }

    private void bond(BluetoothDevice d) {
        try {
            if (d.createBond()) state("Memasangkan dengan " + name(d) + "… Tekan Sandingkan di TV dan Pasangkan di HP.");
            else { finishRepair(); state("Gagal memulai pairing. Pastikan TV menyala dan Bluetooth-nya aktif."); }
        } catch (SecurityException e) {
            finishRepair();
            state("Izin Bluetooth belum diberikan.");
        }
    }

    private final BroadcastReceiver bondReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (d == null || repairing == null || !d.equals(repairing)) return;
            int s = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR);
            int prev = i.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR);
            if (s == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDED) {
                main.postDelayed(() -> bond(d), 1500);
            } else if (s == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDING) {
                finishRepair();
                state("Pairing dengan " + name(d) + " gagal / waktu habis. Coba lagi dan konfirmasi cepat di TV dan HP.");
            } else if (s == BluetoothDevice.BOND_BONDED) {
                finishRepair();
                state("Terpasang dengan " + name(d) + ". Menghubungkan…");
                main.postDelayed(() -> connect(d), 2500);
            }
        }
    };

    private void finishRepair() {
        repairing = null;
        try { ctx.unregisterReceiver(bondReceiver); } catch (Exception ignored) { }
    }

    void disconnect() {
        if (wifi != null) { wifi.disconnect(); wifi = null; state("[Wi-Fi] Terputus. Ketuk ikon TV untuk menyambung lagi."); }
        try { if (hid != null && host != null) hid.disconnect(host); } catch (SecurityException ignored) { }
    }

    private final BluetoothProfile.ServiceListener profileListener = new BluetoothProfile.ServiceListener() {
        @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
            starting = false;
            hid = (BluetoothHidDevice) proxy;
            register();
        }

        @Override public void onServiceDisconnected(int profile) {
            hid = null;
            host = null;
            registered = false;
            state("Layanan Bluetooth terputus.");
        }
    };

    private void register() {
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                "Gamepad TV", "Gamepad HP eL Khair", "eL Khair", BluetoothHidDevice.SUBCLASS1_COMBO, DESCRIPTOR);
        try {
            if (!hid.registerApp(sdp, null, null, exec, callback))
                state("Gagal mendaftar sebagai gamepad. Tutup aplikasi keyboard/mouse Bluetooth lain, lalu coba lagi.");
        } catch (SecurityException e) {
            state("Izin Bluetooth belum diberikan.");
        }
    }

    private final BluetoothHidDevice.Callback callback = new BluetoothHidDevice.Callback() {
        @Override public void onAppStatusChanged(BluetoothDevice plugged, boolean reg) {
            main.post(() -> {
                registered = reg;
                if (!reg) { host = null; state("Mode gamepad tidak aktif."); return; }
                if (host != null) return;
                BluetoothDevice target = plugged;
                if (target == null) {
                    String last = prefs.getString("last", null);
                    if (last != null && BluetoothAdapter.checkBluetoothAddress(last)) {
                        try {
                            for (BluetoothDevice b : adapter.getBondedDevices()) if (b.getAddress().equals(last)) target = b;
                        } catch (SecurityException ignored) { }
                    }
                }
                if (target != null) connect(target);
                else state("Siap. Ketuk Hubungkan untuk memilih TV.");
            });
        }

        @Override public void onConnectionStateChanged(BluetoothDevice d, int st) {
            main.post(() -> {
                if (st == BluetoothProfile.STATE_CONNECTED) {
                    wasConnecting = false;
                    host = d;
                    prefs.edit().putString("last", d.getAddress()).apply();
                    resetAll();
                    state("Terhubung ke " + name(d));
                } else if (st == BluetoothProfile.STATE_CONNECTING) {
                    wasConnecting = true;
                    state("Menghubungkan ke " + name(d) + "…");
                } else if (st == BluetoothProfile.STATE_DISCONNECTED) {
                    if (host == null || host.equals(d)) {
                        boolean rejected = host == null && wasConnecting;
                        host = null;
                        state(rejected
                                ? name(d) + " menolak sambungan gamepad. Buka ⚙ → Pasangkan ulang TV."
                                : "Terputus dari " + name(d) + ". Ketuk Hubungkan.");
                    }
                    wasConnecting = false;
                }
            });
        }

        @Override public void onGetReport(BluetoothDevice d, byte type, byte id, int bufferSize) {
            try {
                byte[] r = report(id);
                if (r != null) hid.replyReport(d, type, id, r);
                else hid.reportError(d, BluetoothHidDevice.ERROR_RSP_INVALID_RPT_ID);
            } catch (Exception ignored) { }
        }

        @Override public void onSetReport(BluetoothDevice d, byte type, byte id, byte[] data) {
            try { hid.reportError(d, BluetoothHidDevice.ERROR_RSP_SUCCESS); } catch (Exception ignored) { }
        }
    };

    private String name(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n != null ? n : d.getAddress();
        } catch (SecurityException e) {
            return "TV";
        }
    }

    private void state(String s) {
        main.post(() -> {
            stateText = s;
            if (listener != null) listener.onState(s, isConnected());
        });
    }

    // ---------- Laporan ----------

    private byte[] report(int id) {
        switch (id) {
            case ID_KEYBOARD: {
                byte[] r = new byte[8];
                for (int i = 0; i < keys.size() && i < 6; i++) r[2 + i] = (byte) (int) keys.get(i);
                return r;
            }
            case ID_CONSUMER: return new byte[2];
            case ID_MOUSE: return new byte[]{(byte) mouseButtons, 0, 0, 0};
            case ID_GAMEPAD: return new byte[]{(byte) gpButtons, (byte) (gpButtons >> 8), (byte) hat, (byte) axX, (byte) axY, (byte) brake, (byte) gas};
        }
        return null;
    }

    private void send(int id, byte[] data) {
        WifiLink wl = wifi;
        if (wl != null && wl.isUhid()) {
            StringBuilder sb = new StringBuilder("r ");
            sb.append(String.format("%02x", id));
            for (byte x : data) sb.append(String.format("%02x", x & 0xFF));
            wl.send(sb.toString());
            return;
        }
        BleHid b = ble;
        if (b != null) { b.send(id, data); return; }
        BluetoothHidDevice h = hid;
        BluetoothDevice d = host;
        if (h == null || d == null) return;
        exec.execute(() -> {
            try { h.sendReport(d, id, data); } catch (Exception ignored) { }
        });
    }

    // ---------- Mode Wi-Fi: terjemahkan ke kode tombol Android ----------

    /** Mode Wi-Fi tanpa gamepad virtual: terjemahkan ke kode tombol. Dengan uhid, laporan HID dikirim apa adanya. */
    private boolean wifiOn() { return wifi != null && isWifiMode() && !wifi.isUhid(); }

    private void wifiKey(int code, boolean down, boolean gamepad) {
        if (code <= 0) return;
        if (down) { if (!wifiHeld.add(code)) return; } else if (!wifiHeld.remove(code)) return;
        wifi.send("k " + (down ? "d " : "u ") + code + (gamepad ? " g" : ""));
    }

    private static int keyCodeForUsage(int usage) {
        switch (usage) {
            case K_UP: return 19; case K_DOWN: return 20; case K_LEFT: return 21; case K_RIGHT: return 22;
            case K_ENTER: return 23; case K_ESC: return 111; case K_SPACE: return 62;
            case C_BACK: return 4; case C_HOME: return 3; case C_MENU: return 82; case C_PLAY: return 85;
            case C_VOL_UP: return 24; case C_VOL_DOWN: return 25; case C_MUTE: return 164;
        }
        return 0;
    }

    private static int keyCodeForButton(int bit) {
        switch (bit) {
            case G_A: return 96; case G_B: return 97; case G_X: return 99; case G_Y: return 100;
            case G_L1: return 102; case G_R1: return 103; case G_L2: return 104; case G_R2: return 105; case G_SELECT: return 109; case G_START: return 108;
        }
        return 0;
    }

    /** Sentuhan langsung di layar TV (mode Wi-Fi). action: d/m/u, posisi pecahan 0..1. */
    void touch(char action, float fx, float fy) {
        if (wifi != null && isWifiMode()) wifi.send(String.format(java.util.Locale.US, "t %c %.4f %.4f", action, fx, fy));
    }

    void key(int usage, boolean down) {
        if (wifiOn()) { wifiKey(keyCodeForUsage(usage), down, false); return; }
        Integer u = usage;
        if (down) { if (!keys.contains(u)) keys.add(u); }
        else keys.remove(u);
        send(ID_KEYBOARD, report(ID_KEYBOARD));
    }

    void consumer(int usage, boolean down) {
        if (wifiOn()) {
            if (down) { wifiConsumer = keyCodeForUsage(usage); wifiKey(wifiConsumer, true, false); }
            else { wifiKey(usage != 0 ? keyCodeForUsage(usage) : wifiConsumer, false, false); }
            return;
        }
        int u = down ? usage : 0;
        send(ID_CONSUMER, new byte[]{(byte) u, (byte) (u >> 8)});
    }

    void gamepadButton(int bit, boolean down) {
        if (wifiOn()) { wifiKey(keyCodeForButton(bit), down, true); return; }
        if (down) gpButtons |= 1 << bit; else gpButtons &= ~(1 << bit);
        send(ID_GAMEPAD, report(ID_GAMEPAD));
    }

    /** Hat 8 arah: 0 = atas, searah jarum jam, 8 = netral. */
    void hat(boolean up, boolean down, boolean left, boolean right) {
        if (wifiOn()) {
            wifiKey(19, up, true); wifiKey(20, down, true); wifiKey(21, left, true); wifiKey(22, right, true);
            return;
        }
        int h;
        if (up && right) h = 1; else if (down && right) h = 3; else if (down && left) h = 5; else if (up && left) h = 7;
        else if (up) h = 0; else if (right) h = 2; else if (down) h = 4; else if (left) h = 6; else h = 8;
        if (h == hat) return;
        hat = h;
        send(ID_GAMEPAD, report(ID_GAMEPAD));
    }

    /** Pemicu: kiri = rem (LT), kanan = gas (RT). Kirim sumbu analog penuh + tombol L2/R2 sekaligus. */
    void trigger(boolean right, boolean down) {
        if (wifiOn()) { wifiKey(right ? 105 : 104, down, true); return; }
        int bit = right ? G_R2 : G_L2;
        if (down) gpButtons |= 1 << bit; else gpButtons &= ~(1 << bit);
        if (right) gas = down ? 255 : 0; else brake = down ? 255 : 0;
        send(ID_GAMEPAD, report(ID_GAMEPAD));
    }

    /** Stik analog kiri, x/y -1..1 (kanan/bawah positif). */
    void stick(float x, float y) {
        if (wifiOn()) { // tanpa gamepad virtual: jadikan tombol arah
            wifiKey(19, y < -0.5f, true); wifiKey(20, y > 0.5f, true);
            wifiKey(21, x < -0.5f, true); wifiKey(22, x > 0.5f, true);
            return;
        }
        int nx = Math.round(Math.max(-1f, Math.min(1f, x)) * 127), ny = Math.round(Math.max(-1f, Math.min(1f, y)) * 127);
        if (nx == axX && ny == axY) return;
        axX = nx;
        axY = ny;
        send(ID_GAMEPAD, report(ID_GAMEPAD));
    }

    void mouseMove(int dx, int dy, int wheel) {
        while (dx != 0 || dy != 0 || wheel != 0) {
            int x = clamp(dx), y = clamp(dy), w = clamp(wheel);
            send(ID_MOUSE, new byte[]{(byte) mouseButtons, (byte) x, (byte) y, (byte) w});
            dx -= x; dy -= y; wheel -= w;
        }
    }

    void mouseButton(boolean down) {
        mouseButtons = down ? 1 : 0;
        send(ID_MOUSE, new byte[]{(byte) mouseButtons, 0, 0, 0});
    }

    /** Lepas semua tombol (mis. saat aplikasi ke latar belakang) supaya tidak ada tombol "nyangkut" di TV. */
    void releaseAll() {
        if (wifiOn()) {
            for (Integer c : new java.util.ArrayList<>(wifiHeld)) wifiKey(c, false, false);
            return;
        }
        if (!keys.isEmpty()) { keys.clear(); send(ID_KEYBOARD, report(ID_KEYBOARD)); }
        if (gpButtons != 0 || hat != 8 || axX != 0 || axY != 0 || brake != 0 || gas != 0) { gpButtons = 0; hat = 8; axX = axY = brake = gas = 0; send(ID_GAMEPAD, report(ID_GAMEPAD)); }
        if (mouseButtons != 0) mouseButton(false);
        send(ID_CONSUMER, new byte[2]);
    }

    private void resetAll() {
        keys.clear();
        gpButtons = 0;
        hat = 8;
        axX = axY = brake = gas = 0;
        mouseButtons = 0;
    }

    private static int clamp(int v) { return Math.max(-127, Math.min(127, v)); }

    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return b;
    }
}
