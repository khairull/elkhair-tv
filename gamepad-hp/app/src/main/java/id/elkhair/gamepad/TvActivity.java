package id.elkhair.gamepad;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.input.InputManager;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.net.Inet4Address;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;

/**
 * Layar Gamepad TV di sisi TV: alamat IP TV (yang diisi di HP), status jaringan & debug jaringan, dan daftar HP yang
 * sedang tersambung sebagai gamepad (berubah langsung saat HP tersambung/terputus). TV tidak perlu app ini untuk
 * bermain; ini hanya papan informasi.
 */
public class TvActivity extends Activity implements InputManager.InputDeviceListener {
    private static final int CYAN = 0xFF26C6DA, TEXT = 0xFFECEFF1, MUTED = 0xFF90A4AE, CARD = 0xFF141C25, LINE = 0xFF22303E;

    private InputManager im;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final HashMap<Integer, Long> since = new HashMap<>();
    private TextView ip, ipHint, netChip, adbChip, countBadge;
    private LinearLayout list;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        im = getSystemService(InputManager.class);
        setContentView(build());
    }

    @Override protected void onResume() {
        super.onResume();
        im.registerInputDeviceListener(this, main);
        refresh();
        main.postDelayed(tick, 5000);
    }

    @Override protected void onPause() {
        im.unregisterInputDeviceListener(this);
        main.removeCallbacks(tick);
        super.onPause();
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() { refreshNetwork(); main.postDelayed(this, 5000); }
    };

    @Override public void onInputDeviceAdded(int id) { refreshDevices(); }
    @Override public void onInputDeviceRemoved(int id) { since.remove(id); refreshDevices(); }
    @Override public void onInputDeviceChanged(int id) { refreshDevices(); }

    // ---------- Tampilan ----------

    private View build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF0A0F15, 0xFF0F2230, 0xFF0A0F15}));
        root.setPadding(dp(48), dp(28), dp(48), dp(16));

        // Kepala: ikon + judul
        LinearLayout head = row();
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        head.addView(logo, new LinearLayout.LayoutParams(dp(56), dp(56)));
        LinearLayout titles = col();
        titles.setPadding(dp(16), 0, 0, 0);
        titles.addView(text("Gamepad TV", 28, TEXT, true));
        titles.addView(text("Mainkan game TV pakai HP sebagai gamepad", 14, MUTED, false));
        head.addView(titles);
        root.addView(head);

        LinearLayout body = row();
        body.setGravity(Gravity.TOP);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, 0, 1f);
        blp.topMargin = dp(20);
        root.addView(body, blp);

        // Kiri: IP & status
        LinearLayout left = col();
        LinearLayout ipCard = card();
        ipCard.addView(text("ALAMAT IP TV INI", 12, CYAN, true));
        ip = text("…", 46, TEXT, true);
        ip.setPadding(0, dp(6), 0, dp(2));
        ipCard.addView(ip);
        ipHint = text("", 14, MUTED, false);
        ipCard.addView(ipHint);
        left.addView(ipCard, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout chips = row();
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.topMargin = dp(14);
        netChip = chip();
        adbChip = chip();
        chips.addView(netChip);
        LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(-2, -2);
        c2.leftMargin = dp(10);
        chips.addView(adbChip, c2);
        left.addView(chips, clp);

        LinearLayout steps = card();
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(14);
        steps.addView(text("CARA MENYAMBUNG", 12, CYAN, true));
        String[] s = {"Pasang aplikasi Gamepad TV di HP.", "Sambungkan HP ke Wi-Fi yang sama dengan TV.",
                "Di HP ketuk ikon TV, isi IP di atas, Sambungkan."};
        for (int i = 0; i < s.length; i++) {
            TextView t = text((i + 1) + "   " + s[i], 14, TEXT, false);
            t.setPadding(0, dp(6), 0, 0);
            steps.addView(t);
        }
        left.addView(steps, slp);
        body.addView(left, new LinearLayout.LayoutParams(0, -2, 1.1f));

        // Kanan: gamepad tersambung
        LinearLayout right = card();
        LinearLayout hdr = row();
        hdr.addView(text("GAMEPAD TERHUBUNG", 12, CYAN, true), new LinearLayout.LayoutParams(0, -2, 1f));
        countBadge = text("0", 13, 0xFF0A0F15, true);
        countBadge.setGravity(Gravity.CENTER);
        countBadge.setPadding(dp(10), dp(2), dp(10), dp(2));
        GradientDrawable bb = new GradientDrawable();
        bb.setColor(CYAN);
        bb.setCornerRadius(dp(12));
        countBadge.setBackground(bb);
        hdr.addView(countBadge);
        right.addView(hdr);
        list = col();
        list.setPadding(0, dp(10), 0, 0);
        right.addView(list);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, -2, 1f);
        rlp.leftMargin = dp(24);
        body.addView(right, rlp);

        TextView foot = text("Tanpa iklan · eL Khair · v" + version(), 12, 0xFF546E7A, false);
        foot.setGravity(Gravity.END);
        root.addView(foot, new LinearLayout.LayoutParams(-1, -2));
        return root;
    }

    private void refresh() {
        refreshNetwork();
        refreshDevices();
    }

    private void refreshNetwork() {
        String addr = null, kind = "Tidak ada jaringan";
        try {
            ConnectivityManager cm = getSystemService(ConnectivityManager.class);
            Network n = cm.getActiveNetwork();
            if (n != null) {
                NetworkCapabilities nc = cm.getNetworkCapabilities(n);
                if (nc != null) kind = nc.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ? "Kabel LAN"
                        : nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" : "Jaringan";
                LinkProperties lp = cm.getLinkProperties(n);
                if (lp != null) for (LinkAddress la : lp.getLinkAddresses())
                    if (la.getAddress() instanceof Inet4Address) { addr = la.getAddress().getHostAddress(); break; }
            }
        } catch (Exception ignored) { }
        ip.setText(addr != null ? addr : "—");
        ipHint.setText(addr != null ? "Isi alamat ini di aplikasi Gamepad TV di HP."
                : "TV belum tersambung ke jaringan. Sambungkan TV ke Wi-Fi rumah dulu.");
        setChip(netChip, addr != null, addr != null ? "Jaringan: " + kind : "Jaringan: terputus");
        boolean adb = Settings.Global.getInt(getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
        setChip(adbChip, adb, adb ? "Debug jaringan: aktif" : "Debug jaringan: mati (HP tidak bisa menyambung)");
    }

    private void refreshDevices() {
        list.removeAllViews();
        int ours = 0;
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        SimpleDateFormat hm = new SimpleDateFormat("HH:mm", Locale.getDefault());
        java.util.ArrayList<String> others = new java.util.ArrayList<>();
        for (int id : im.getInputDeviceIds()) {
            InputDevice d = im.getInputDevice(id);
            if (d == null) continue;
            String name = d.getName();
            if (name != null && name.startsWith(Injector.NAME_PREFIX)) {
                // Kernel memecah satu gamepad HP jadi beberapa perangkat (Keyboard, Mouse, ...): tampilkan sekali saja.
                String[] parts = name.substring(Injector.NAME_PREFIX.length()).split(" \\| ");
                String phone = parts[0], from = parts.length > 1 ? parts[1].trim().split(" ")[0] : "";
                if (!seen.add(phone + "|" + from)) continue;
                ours++;
                if (!since.containsKey(id)) since.put(id, System.currentTimeMillis());
                list.addView(deviceRow(phone, (from.isEmpty() ? "" : from + " · ") + "terhubung sejak " + hm.format(new Date(since.get(id)))));
            } else if (!d.isVirtual() && ((d.getSources() & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD || (d.getSources() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK)) {
                others.add(name);
            }
        }
        if (ours == 0) {
            TextView t = text("Belum ada HP terhubung", 18, TEXT, true);
            t.setPadding(0, dp(12), 0, dp(4));
            list.addView(t);
            list.addView(text("Begitu HP tersambung, namanya muncul di sini.", 14, MUTED, false));
        }
        countBadge.setText(String.valueOf(ours));
    }

    private View deviceRow(String phone, String sub) {
        LinearLayout r = row();
        r.setPadding(dp(14), dp(12), dp(14), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1A2632);
        bg.setCornerRadius(dp(12));
        r.setBackground(bg);
        View dot = new View(this);
        GradientDrawable dd = new GradientDrawable();
        dd.setShape(GradientDrawable.OVAL);
        dd.setColor(0xFF66BB6A);
        dot.setBackground(dd);
        r.addView(dot, new LinearLayout.LayoutParams(dp(12), dp(12)));
        LinearLayout t = col();
        t.setPadding(dp(14), 0, 0, 0);
        t.addView(text(phone, 18, TEXT, true));
        t.addView(text(sub, 13, MUTED, false));
        r.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(8);
        r.setLayoutParams(lp);
        return r;
    }

    // ---------- Pembantu ----------

    private LinearLayout card() {
        LinearLayout c = col();
        c.setPadding(dp(24), dp(16), dp(24), dp(18));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), LINE);
        c.setBackground(bg);
        return c;
    }

    private TextView chip() {
        TextView t = text("", 13, TEXT, false);
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        return t;
    }

    private void setChip(TextView t, boolean ok, String s) {
        t.setText((ok ? "●  " : "○  ") + s);
        t.setTextColor(ok ? 0xFFA5D6A7 : 0xFFFFCC80);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(ok ? 0x2266BB6A : 0x22FFB74D);
        bg.setCornerRadius(dp(16));
        t.setBackground(bg);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(color);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        if (bold && sp <= 13) t.setLetterSpacing(0.08f);
        return t;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    private LinearLayout col() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private String version() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return ""; }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
