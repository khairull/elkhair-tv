package id.elkhair.gamepad;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Set;

@SuppressLint("MissingPermission")
public class MainActivity extends Activity implements Hid.Listener {
    private static final int REQ_PERM = 1, REQ_ENABLE = 2, REQ_VISIBLE = 3;

    private Hid hid;
    private SharedPreferences prefs;
    private TextView status;
    private View statusDot;
    private JoystickView stick;
    private TouchpadView pad;
    private final ArrayList<ButtonsView> buttonViews = new ArrayList<>();
    // Mode stik kiri: 0 = analog (sumbu X/Y), 1 = D-pad gamepad 8 arah (hat), 2 = tombol panah (keyboard)
    private int stickMode;
    private boolean raceMode, gasOn, brakeOn; // mode balap: joystick atas = gas (RT), bawah = rem (LT)
    private static final String[] STICK_MODES = {"Analog", "D-pad 8 arah", "Tombol panah"};
    private boolean dU, dD, dL, dR, askedPerm;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK)) {
            // Dibuka di TV: tampilkan layar informasi TV, bukan gamepad.
            startActivity(new Intent(this, TvActivity.class));
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        prefs = getSharedPreferences("gamepad", MODE_PRIVATE);
        stickMode = prefs.getInt("stickMode", 2); // tombol panah (sesuai permintaan; jalan di BB Racing & menu TV)
        raceMode = prefs.getBoolean("raceMode", false);
        hid = Hid.get(this);
        setContentView(buildUi());
    }

    // ---------- UI ----------

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF0B1016, 0xFF121A23, 0xFF0B1016}));
        root.setPadding(dp(18), dp(10), dp(18), dp(10));
        root.setMotionEventSplittingEnabled(true);

        // Bar atas: status, tombol sistem, sambung, pengaturan
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(12), dp(6), dp(12), dp(6));
        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setColor(0xFF161E27);
        pillBg.setCornerRadius(dp(18));
        pillBg.setStroke(dp(1), 0xFF233040);
        pill.setBackground(pillBg);
        statusDot = new View(this);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(0xFFFFB74D);
        statusDot.setBackground(dot);
        pill.addView(statusDot, new LinearLayout.LayoutParams(dp(9), dp(9)));
        status = new TextView(this);
        status.setTextColor(0xFFB0BEC5);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        status.setMaxLines(2);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, -2, 1f);
        slp.leftMargin = dp(8);
        pill.addView(status, slp);
        top.addView(pill, new LinearLayout.LayoutParams(0, -2, 1.25f));

        ButtonsView sys = new ButtonsView(this, false);
        String[] icons = {"back", "home", "menu", "play", "voldown", "volup"};
        int[] usages = {Hid.C_BACK, Hid.C_HOME, Hid.C_MENU, Hid.C_PLAY, Hid.C_VOL_DOWN, Hid.C_VOL_UP};
        float w = 1f / icons.length;
        for (int i = 0; i < icons.length; i++) {
            final int u = usages[i];
            sys.icon(icons[i], w * i + w / 2, 0.5f, w * 0.38f, 0.4f, down -> hid.consumer(u, down));
        }
        buttonViews.add(sys);
        LinearLayout.LayoutParams sysLp = new LinearLayout.LayoutParams(0, dp(48), 2f);
        sysLp.leftMargin = dp(10);
        top.addView(sys, sysLp);

        ButtonsView actions = new ButtonsView(this, false);
        actions.icon("link", 0.25f, 0.5f, 0.19f, 0.4f, down -> { if (!down) showConnect(); })
                .icon("gear", 0.75f, 0.5f, 0.19f, 0.4f, down -> { if (!down) showSettings(); });
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(dp(120), dp(48));
        aLp.leftMargin = dp(6);
        top.addView(actions, aLp);
        root.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // Area main: [L + joystick] [layar TV + select/start] [R + A B X Y]
        LinearLayout main = new LinearLayout(this);
        main.setOrientation(LinearLayout.HORIZONTAL);
        main.setMotionEventSplittingEnabled(true);
        main.setPadding(0, dp(8), 0, 0);

        LinearLayout left = column();
        ButtonsView l1 = new ButtonsView(this, false);
        l1.pill("LT", 0.22f, 0.5f, 0.17f, 0.38f, d -> hid.trigger(false, d))
                .pill("L", 0.6f, 0.5f, 0.17f, 0.38f, d -> hid.gamepadButton(Hid.G_L1, d));
        buttonViews.add(l1);
        left.addView(l1, new LinearLayout.LayoutParams(-1, dp(44)));
        stick = new JoystickView(this, this::onStick);
        left.addView(stick, new LinearLayout.LayoutParams(-1, 0, 1f));
        main.addView(left, new LinearLayout.LayoutParams(0, -1, 1.05f));

        LinearLayout mid = column();
        mid.setPadding(dp(10), dp(4), dp(10), 0);
        pad = new TouchpadView(this, new TouchpadView.Listener() {
            @Override public void move(int dx, int dy, int wheel) { hid.mouseMove(dx, dy, wheel); }
            @Override public void button(boolean down) { hid.mouseButton(down); }
            @Override public void touch(char action, float fx, float fy) { hid.touch(action, fx, fy); }
        });
        pad.speed = prefs.getFloat("speed", 1.6f);
        pad.absolute = hid.isWifiMode();
        mid.addView(pad, new LinearLayout.LayoutParams(-1, 0, 1f));
        ButtonsView ss = new ButtonsView(this, false);
        ss.icon("select", 0.3f, 0.5f, 0.15f, 0.36f, d -> hid.gamepadButton(Hid.G_SELECT, d))
                .icon("start", 0.7f, 0.5f, 0.15f, 0.36f, d -> hid.gamepadButton(Hid.G_START, d));
        buttonViews.add(ss);
        mid.addView(ss, new LinearLayout.LayoutParams(-1, dp(56)));
        main.addView(mid, new LinearLayout.LayoutParams(0, -1, 0.9f));

        LinearLayout right = column();
        ButtonsView r1 = new ButtonsView(this, false);
        r1.pill("R", 0.4f, 0.5f, 0.17f, 0.38f, d -> hid.gamepadButton(Hid.G_R1, d))
                .pill("RT", 0.78f, 0.5f, 0.17f, 0.38f, d -> hid.trigger(true, d));
        buttonViews.add(r1);
        right.addView(r1, new LinearLayout.LayoutParams(-1, dp(44)));
        ButtonsView face = new ButtonsView(this, true);
        float r = 0.15f;
        face.face("Y", 0.5f, 0.2f, r, 0xFFFFCA28, d -> hid.gamepadButton(Hid.G_Y, d))
                .face("X", 0.2f, 0.5f, r, 0xFF42A5F5, d -> hid.gamepadButton(Hid.G_X, d))
                .face("B", 0.8f, 0.5f, r, 0xFFEF5350, d -> hid.gamepadButton(Hid.G_B, d))
                .face("A", 0.5f, 0.8f, r, 0xFF66BB6A, d -> hid.gamepadButton(Hid.G_A, d));
        buttonViews.add(face);
        right.addView(face, new LinearLayout.LayoutParams(-1, 0, 1f));
        main.addView(right, new LinearLayout.LayoutParams(0, -1, 1.05f));

        root.addView(main, new LinearLayout.LayoutParams(-1, 0, 1f));
        return root;
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setMotionEventSplittingEnabled(true);
        return c;
    }

    private void onStick(float x, float y) {
        if (raceMode) {
            boolean g = y < -0.45f, b = y > 0.45f;
            if (g != gasOn) { gasOn = g; hid.trigger(true, g); }
            if (b != brakeOn) { brakeOn = b; hid.trigger(false, b); }
        }
        if (stickMode == 0) { hid.stick(x, y); return; }
        double m = Math.hypot(x, y);
        boolean up = false, down = false, left = false, right = false;
        if (m > 0.45) {
            double ang = Math.toDegrees(Math.atan2(x, -y)); // 0 = atas, searah jarum jam
            if (ang < 0) ang += 360;
            up = ang >= 300 || ang < 60;
            right = ang >= 30 && ang < 150;
            down = ang >= 120 && ang < 240;
            left = ang >= 210 && ang < 330;
        }
        if (up == dU && down == dD && left == dL && right == dR) return;
        if (stickMode == 1) {
            hid.hat(up, down, left, right);
        } else {
            // Lepas dulu yang berhenti ditekan, baru tekan yang baru.
            if (dU && !up) hid.key(Hid.K_UP, false);
            if (dD && !down) hid.key(Hid.K_DOWN, false);
            if (dL && !left) hid.key(Hid.K_LEFT, false);
            if (dR && !right) hid.key(Hid.K_RIGHT, false);
            if (up && !dU) hid.key(Hid.K_UP, true);
            if (down && !dD) hid.key(Hid.K_DOWN, true);
            if (left && !dL) hid.key(Hid.K_LEFT, true);
            if (right && !dR) hid.key(Hid.K_RIGHT, true);
        }
        dU = up; dD = down; dL = left; dR = right;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @Override public void onState(String text, boolean connected) {
        status.setText(text.replaceFirst("^\\[[^]]+\\] ", ""));
        status.setTextColor(connected ? 0xFFE0F2F1 : 0xFFB0BEC5);
        ((GradientDrawable) statusDot.getBackground()).setColor(connected ? 0xFF66BB6A : 0xFFFFB74D);
    }

    // ---------- Izin & Bluetooth ----------

    private void ensureReady() {
        if (Build.VERSION.SDK_INT >= 31) {
            ArrayList<String> need = new ArrayList<>();
            for (String p : new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE})
                if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) need.add(p);
            if (Build.VERSION.SDK_INT >= 33 && !askedPerm
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                need.add(Manifest.permission.POST_NOTIFICATIONS);
            if (!need.isEmpty() && !(need.size() == 1 && askedPerm && need.get(0).equals(Manifest.permission.POST_NOTIFICATIONS))) {
                if (askedPerm) { onState("Izin \"Perangkat sekitar\" (Bluetooth) dibutuhkan. Buka Pengaturan aplikasi untuk mengizinkan.", false); return; }
                askedPerm = true;
                requestPermissions(need.toArray(new String[0]), REQ_PERM);
                return;
            }
        }
        BluetoothAdapter a = hid.adapter();
        if (a != null && !a.isEnabled()) {
            try { startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), REQ_ENABLE); } catch (Exception ignored) { }
            onState("Bluetooth HP mati. Nyalakan dulu.", false);
            return;
        }
        hid.start();
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        if (req != REQ_PERM) return;
        for (int k = 0; k < res.length; k++) if (res[k] != PackageManager.PERMISSION_GRANTED
                && !Manifest.permission.POST_NOTIFICATIONS.equals(perms[k])) {
            onState("Izin \"Perangkat sekitar\" (Bluetooth) dibutuhkan. Buka Pengaturan aplikasi untuk mengizinkan.", false);
            return;
        }
        ensureReady();
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_ENABLE) ensureReady();
        else if (req == REQ_VISIBLE && res != RESULT_CANCELED) {
            hid.start();
        }
    }

    // ---------- Dialog ----------

    private void showConnect() {
        if (hid.isWifiMode()) { showSettings(); return; }
        if (!hid.isReady()) { ensureReady(); }
        if (hid.isBleMode()) {
            new AlertDialog.Builder(this)
                    .setTitle("Mode Bluetooth LE")
                    .setMessage("Di mode ini TV yang menyambung ke HP. Biarkan aplikasi ini terbuka, lalu di TV: "
                            + "Setelan → Remote & aksesori → Tambahkan aksesori → pilih nama HP ini.\n\n"
                            + "Kalau sudah pernah tersambung, TV akan menyambung lagi sendiri.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        BluetoothAdapter a = hid.adapter();
        ArrayList<BluetoothDevice> list = new ArrayList<>();
        try {
            Set<BluetoothDevice> bonded = a != null ? a.getBondedDevices() : null;
            if (bonded != null) {
                for (BluetoothDevice d : bonded) if (isTvLike(d)) list.add(d);
                for (BluetoothDevice d : bonded) if (!isTvLike(d)) list.add(d);
            }
        } catch (SecurityException ignored) { }
        String[] items = new String[list.size() + 1];
        for (int i = 0; i < list.size(); i++) {
            String n;
            try { n = list.get(i).getName(); } catch (SecurityException e) { n = null; }
            items[i] = (n != null ? n : list.get(i).getAddress()) + (isTvLike(list.get(i)) ? "  📺" : "");
        }
        items[list.size()] = "+ Pasangkan TV baru…";
        new AlertDialog.Builder(this)
                .setTitle("Pilih TV")
                .setItems(items, (d, i) -> {
                    if (i == list.size()) showPairHelp();
                    else hid.connect(list.get(i));
                })
                .show();
    }

    private static boolean isTvLike(BluetoothDevice d) {
        try {
            BluetoothClass c = d.getBluetoothClass();
            return c != null && (c.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO
                    || c.getDeviceClass() == BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER);
        } catch (SecurityException e) {
            return false;
        }
    }

    private void showPairHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Pasangkan dengan TV")
                .setMessage("1. Biarkan aplikasi ini terbuka.\n"
                        + "2. Ketuk \"Buat HP terlihat\" di bawah.\n"
                        + "3. Di TV: Pengaturan → Remote & Aksesori → Tambah aksesori, lalu pilih nama HP ini.\n\n"
                        + "Atau sebaliknya: pasangkan TV dari menu Bluetooth HP, lalu kembali ke sini dan pilih TV-nya.\n\n"
                        + "Kalau TV sudah pernah dipasangkan sebelum aplikasi ini dipasang dan tidak mau terhubung: "
                        + "hapus/lupakan pasangan di HP, lalu pasangkan ulang dengan aplikasi ini terbuka.")
                .setPositiveButton("Buat HP terlihat", (d, i) -> {
                    try {
                        startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300), REQ_VISIBLE);
                    } catch (Exception ignored) { }
                })
                .setNeutralButton("Bluetooth HP", (d, i) -> {
                    try { startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); } catch (Exception ignored) { }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private android.app.Dialog settingsDialog;

    /** Panel pengaturan modern: Koneksi di kiri, Kontrol & lainnya di kanan. */
    private void showSettings() {
        if (settingsDialog != null && settingsDialog.isShowing()) settingsDialog.dismiss();
        android.app.Dialog dlg = new android.app.Dialog(this);
        dlg.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        settingsDialog = dlg;

        LinearLayout sheet = Ui.col(this);
        sheet.setPadding(dp(20), dp(16), dp(20), dp(20));
        sheet.setBackground(Ui.round(Ui.SHEET, dp(22), Ui.LINE, dp(1)));

        // Kepala
        LinearLayout head = Ui.row(this);
        LinearLayout titles = Ui.col(this);
        titles.addView(Ui.text(this, "Pengaturan", 20, Ui.TEXT, true));
        titles.addView(Ui.text(this, "Gamepad TV v" + versionName() + " · tanpa iklan", 12, Ui.MUTED, false));
        head.addView(titles, new LinearLayout.LayoutParams(0, -2, 1f));
        head.addView(Ui.button(this, "Selesai", true, v -> dlg.dismiss()));
        sheet.addView(head);

        LinearLayout cols = Ui.row(this);
        cols.setGravity(Gravity.TOP);
        sheet.addView(cols, Ui.gapTop(this, 14));

        // ---- Koneksi ----
        LinearLayout conn = Ui.card(this);
        conn.addView(Ui.label(this, "Koneksi"));
        LinearLayout st = Ui.row(this);
        View dot = new View(this);
        dot.setBackground(Ui.round(hid.isConnected() ? 0xFF66BB6A : 0xFFFFB74D, dp(5), 0, 0));
        st.addView(dot, new LinearLayout.LayoutParams(dp(10), dp(10)));
        TextView stText = Ui.text(this, status.getText().toString(), 13, Ui.TEXT, false);
        stText.setPadding(dp(8), 0, 0, 0);
        st.addView(stText, new LinearLayout.LayoutParams(0, -2, 1f));
        conn.addView(st);

        conn.addView(Ui.label(this, "Jalur"), Ui.gapTop(this, 10));
        String[] links = {Hid.LINK_WIFI, Hid.LINK_BT, Hid.LINK_BLE};
        int cur = hid.isWifiMode() ? 0 : hid.isBleMode() ? 2 : 1;
        conn.addView(Ui.segmented(this, new String[]{"Wi-Fi", "Bluetooth", "BT LE"}, cur, i -> {
            if (i == cur) return;
            releaseAll();
            hid.setLink(links[i]);
            pad.absolute = hid.isWifiMode();
            pad.invalidate();
            showSettings(); // susun ulang sesuai jalur
        }));

        if (hid.isWifiMode()) {
            conn.addView(Ui.label(this, "Alamat IP TV"), Ui.gapTop(this, 12));
            LinearLayout ipRow = Ui.row(this);
            android.widget.EditText ip = Ui.field(this, hid.wifiHost(), "contoh: 192.168.1.50");
            ipRow.addView(ip, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView go = Ui.button(this, "Sambungkan", true, v -> {
                String h = ip.getText().toString().trim();
                if (h.isEmpty()) return;
                hid.connectWifi(h);
                dlg.dismiss();
            });
            LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-2, -2);
            glp.leftMargin = dp(8);
            ipRow.addView(go, glp);
            conn.addView(ipRow);
            TextView hint = Ui.text(this, "IP ada di layar aplikasi Gamepad TV di TV. HP & TV harus satu Wi-Fi.", 12, Ui.MUTED, false);
            hint.setPadding(0, dp(6), 0, 0);
            conn.addView(hint);
        } else if (hid.isBleMode()) {
            TextView hint = Ui.text(this, "Di TV: Setelan → Remote & aksesori → Tambahkan aksesori → pilih nama HP ini.", 13, Ui.MUTED, false);
            hint.setPadding(0, dp(10), 0, 0);
            conn.addView(hint);
        } else {
            conn.addView(Ui.actionRow(this, "Pilih TV", "Dari daftar perangkat Bluetooth yang sudah dipasangkan", Ui.TEXT,
                    v -> { dlg.dismiss(); showConnect(); }), Ui.gapTop(this, 12));
            conn.addView(Ui.actionRow(this, "Pasangkan ulang TV", "Kalau TV menolak sambungan", Ui.TEXT,
                    v -> { dlg.dismiss(); pickRepair(); }), Ui.gapTop(this, 8));
        }
        conn.addView(Ui.actionRow(this, "Putuskan sambungan", null, 0xFFEF9A9A, v -> {
            hid.disconnect();
            dlg.dismiss();
        }), Ui.gapTop(this, 12));
        cols.addView(conn, new LinearLayout.LayoutParams(0, -2, 1f));

        // ---- Kontrol & lainnya ----
        LinearLayout ctl = Ui.card(this);
        ctl.addView(Ui.label(this, "Joystick"));
        int[] modes = {0, 1, 2};
        int sel = stickMode == 0 ? 0 : stickMode == 1 ? 1 : 2;
        ctl.addView(Ui.segmented(this, new String[]{"Analog", "D-pad", "Panah"}, sel, i -> {
            releaseAll();
            stickMode = modes[i];
            prefs.edit().putInt("stickMode", stickMode).apply();
        }));
        TextView sh = Ui.text(this, "Analog: standar gamepad · D-pad: Pac-Man · Panah: game yang hanya kenal tombol panah", 12, Ui.MUTED, false);
        sh.setPadding(0, dp(6), 0, dp(4));
        ctl.addView(sh);
        ctl.addView(Ui.switchRow(this, "Mode balap", "Joystick ke atas = gas, ke bawah = rem", raceMode, (b, on) -> {
            releaseAll();
            raceMode = on;
            prefs.edit().putBoolean("raceMode", raceMode).apply();
        }), Ui.gapTop(this, 6));
        if (!hid.isWifiMode()) {
            ctl.addView(Ui.label(this, "Kecepatan touchpad"), Ui.gapTop(this, 8));
            float[] speeds = {1.0f, 1.6f, 2.4f};
            int si = pad.speed < 1.3f ? 0 : pad.speed < 2.0f ? 1 : 2;
            ctl.addView(Ui.segmented(this, new String[]{"Lambat", "Sedang", "Cepat"}, si, i -> {
                pad.speed = speeds[i];
                prefs.edit().putFloat("speed", pad.speed).apply();
            }));
        }
        ctl.addView(Ui.label(this, "Lainnya"), Ui.gapTop(this, 12));
        ctl.addView(Ui.actionRow(this, "Bantuan", "Cara pakai & arti tombol", Ui.TEXT, v -> showHelp()));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -2, 1f);
        rlp.leftMargin = dp(14);
        cols.addView(ctl, rlp);

        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(sheet);
        dlg.setContentView(sv);
        android.view.Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
            w.setLayout((int) (dm.widthPixels * 0.9f), (int) (dm.heightPixels * 0.94f));
            w.setDimAmount(0.7f);
        }
        dlg.show();
    }

    private String versionName() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    private void chooseStickMode() {
        String[] items = {
                "Analog (standar gamepad)",
                "D-pad 8 arah (Pac-Man, game arah)",
                "Tombol panah (game yang hanya kenal panah)",
        };
        int[] modes = {0, 1, 2};
        new AlertDialog.Builder(this).setTitle("Mode joystick").setItems(items, (d, i) -> {
            releaseAll();
            stickMode = modes[i];
            prefs.edit().putInt("stickMode", stickMode).apply();
        }).show();
    }

    private void askWifiHost() {
        android.widget.EditText ip = new android.widget.EditText(this);
        ip.setHint("contoh: 192.168.1.50");
        ip.setText(hid.wifiHost());
        ip.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        ip.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Alamat IP TV")
                .setMessage("Lihat di TV: Setelan → Jaringan & Internet → nama Wi-Fi. HP dan TV harus di Wi-Fi yang sama.")
                .setView(ip)
                .setPositiveButton("Sambungkan", (d, i) -> {
                    String h = ip.getText().toString().trim();
                    if (!h.isEmpty()) hid.connectWifi(h);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void chooseLink() {
        String[] items = {"Wi-Fi (disarankan; lewat jaringan rumah)", "Bluetooth biasa", "Bluetooth LE"};
        String[] links = {Hid.LINK_WIFI, Hid.LINK_BT, Hid.LINK_BLE};
        new AlertDialog.Builder(this).setTitle("Jalur sambungan ke TV").setItems(items, (d, i) -> {
            releaseAll();
            hid.setLink(links[i]);
            pad.absolute = hid.isWifiMode();
            pad.invalidate();
            if (hid.isWifiMode() && hid.wifiHost().isEmpty()) askWifiHost();
        }).show();
    }

    private void pickRepair() {
        BluetoothAdapter a = hid.adapter();
        ArrayList<BluetoothDevice> list = new ArrayList<>();
        try {
            Set<BluetoothDevice> bonded = a != null ? a.getBondedDevices() : null;
            if (bonded != null) {
                for (BluetoothDevice d : bonded) if (isTvLike(d)) list.add(d);
                for (BluetoothDevice d : bonded) if (!isTvLike(d)) list.add(d);
            }
        } catch (SecurityException ignored) { }
        if (list.isEmpty()) { showPairHelp(); return; }
        String[] items = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            String n;
            try { n = list.get(i).getName(); } catch (SecurityException e) { n = null; }
            items[i] = (n != null ? n : list.get(i).getAddress()) + (isTvLike(list.get(i)) ? "  📺" : "");
        }
        new AlertDialog.Builder(this)
                .setTitle("Pasangkan ulang TV mana?")
                .setItems(items, (d, i) -> new AlertDialog.Builder(this)
                        .setMessage("Pasangan lama dihapus lalu dipasangkan ulang. Siapkan remote TV: saat muncul "
                                + "permintaan, tekan Sandingkan di TV dan Pasangkan di HP dalam 30 detik.")
                        .setPositiveButton("Mulai", (d2, j) -> hid.repair(list.get(i)))
                        .setNegativeButton("Batal", null)
                        .show())
                .show();
    }

    private void showHelp() {
        new AlertDialog.Builder(this)
                .setTitle("Gamepad TV")
                .setMessage("HP ini menjadi gamepad untuk TV. Tanpa iklan, tidak perlu aplikasi di TV.\n\n"
                        + "Jalur Wi-Fi (bawaan): HP dan TV di Wi-Fi yang sama, debug jaringan TV (adb, port 5555) aktif. "
                        + "Ketuk Hubungkan, isi IP TV. Kalau TV bertanya \"Izinkan debugging?\", pilih Selalu izinkan.\n\n"
                        + "• Joystick kiri: arah/setir analog (menu TV juga bisa). Mode joystick bisa diganti di pengaturan (panah / D-pad / analog).\n"
                        + "• A = OK, B = Kembali.\n"
                        + "• Kotak tengah (Wi-Fi) = layar TV: sentuh/usap di sini sama dengan menyentuh layar TV "
                        + "(cocok untuk Bubble Shooter, Orbia). Di jalur Bluetooth kotak ini jadi touchpad mouse.\n"
                        + "• Tombol volume HP = volume TV.\n"
                        + "• Ikon atas: Kembali, Beranda, Menu, Putar/Jeda, Volume. Ikon TV = sambungkan, roda gigi = pengaturan.")
                .setPositiveButton("OK", null)
                .show();
    }

    // ---------- Siklus hidup ----------

    @Override protected void onResume() {
        super.onResume();
        hid.setListener(this);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        if (hid.isWifiMode()) hid.start();
        else if (!hid.isReady()) ensureReady();
        try { startForegroundService(new Intent(this, GamepadService.class)); } catch (Exception ignored) { }
    }

    @Override protected void onPause() {
        releaseAll();
        hid.setListener(null);
        super.onPause();
    }

    private void releaseAll() {
        stick.release();
        gasOn = brakeOn = false;
        for (ButtonsView v : buttonViews) v.releaseAll();
        dU = dD = dL = dR = false;
        hid.releaseAll();
    }

    @Override protected void onDestroy() {
        if (isFinishing() && hid != null) {
            hid.stop();
            stopService(new Intent(this, GamepadService.class));
        }
        super.onDestroy();
    }

    @Override public boolean onKeyDown(int code, KeyEvent e) {
        if (hid.isConnected() && (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            if (e.getRepeatCount() == 0)
                hid.consumer(code == KeyEvent.KEYCODE_VOLUME_UP ? Hid.C_VOL_UP : Hid.C_VOL_DOWN, true);
            return true;
        }
        return super.onKeyDown(code, e);
    }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if (hid.isConnected() && (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN)) {
            hid.consumer(0, false);
            return true;
        }
        return super.onKeyUp(code, e);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() {
        new AlertDialog.Builder(this)
                .setMessage("Keluar dari Gamepad TV? Sambungan ke TV akan diputus.")
                .setPositiveButton("Keluar", (d, i) -> finish())
                .setNegativeButton("Batal", null)
                .show();
    }
}
