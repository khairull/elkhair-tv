package id.elkhair.kontroltv;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.view.KeyEvent;
import android.view.View;

import org.json.JSONArray;
import org.json.JSONObject;

/** /remote: remote TV lewat tombol inline Telegram (callback "r:…"). */
final class Remote {
    private Remote() {}

    static final String TEXT = "🎮 *Remote TV*\nTekan tombol seperti remote biasa. Arah & OK menggerakkan fokus di aplikasi yang sedang tampil.";

    static JSONObject keyboard() throws Exception {
        return kb(new String[][] {
                {"⏻ Standby", "r:sleep", "🔇 Bisu", "r:mute", "☀️ Nyalakan", "r:wake"},
                {"🏠 Home", "r:home", "▲", "r:up", "✖️ Tutup", "r:close"},
                {"◀", "r:left", "OK", "r:ok", "▶", "r:right"},
                {"↩️ Back", "r:back", "▼", "r:down", "⏯", "r:pp"},
                {"🔉", "r:vol-", "⏮", "r:prev", "⏭", "r:next", "🔊", "r:vol+"},
                {"⬅️ Menu", "m:main"}});
    }

    /** Menjalankan satu tombol; mengembalikan teks singkat untuk notifikasi kecil di Telegram, atau null. */
    static String press(Context c, String key) {
        boolean locked = TvLock.active(c);
        switch (key) {
            case "vol-": return "🔉 " + Extras.volume(c, Math.max(0, Extras.volume(c, -1) - 5)) + "%";
            case "vol+": return "🔊 " + Extras.volume(c, Math.min(100, Extras.volume(c, -1) + 5)) + "%";
            case "mute": return Extras.toggleMute(c) ? "🔇 Dibisukan" : "🔊 Suara aktif";
            case "sleep": return GuardService.standby() ? "🌙 Standby" : "⚠️ Standby tidak didukung";
            case "wake": return BotService.wakeScreen(c) ? "☀️ Layar menyala" : "⚠️ Gagal menyalakan layar";
            case "pp": Extras.mediaKey(c, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); return "⏯";
            case "prev": Extras.mediaKey(c, KeyEvent.KEYCODE_MEDIA_PREVIOUS); return "⏮";
            case "next": Extras.mediaKey(c, KeyEvent.KEYCODE_MEDIA_NEXT); return "⏭";
            default: break;
        }
        if (locked) return "🔒 TV sedang dikunci — buka dulu dengan /bukatv";
        if (GuardService.instance == null) return "⚠️ Penjaga (aksesibilitas) tidak aktif";
        boolean ok;
        switch (key) {
            case "up": ok = GuardService.moveFocus(View.FOCUS_UP); break;
            case "down": ok = GuardService.moveFocus(View.FOCUS_DOWN); break;
            case "left": ok = GuardService.moveFocus(View.FOCUS_LEFT); break;
            case "right": ok = GuardService.moveFocus(View.FOCUS_RIGHT); break;
            case "ok":
                ok = GuardService.pressOk();
                if (!ok) { Extras.mediaKey(c, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE); return "⏯ (tidak ada yang difokus)"; }
                break;
            case "back": ok = GuardService.global(AccessibilityService.GLOBAL_ACTION_BACK); break;
            case "home": ok = GuardService.global(AccessibilityService.GLOBAL_ACTION_HOME); break;
            case "close": ok = GuardService.closeCurrent(); break;
            default: return null;
        }
        return ok ? null : "⚠️ Tidak bisa di layar ini";
    }

    private static JSONObject kb(String[][] rows) throws Exception {
        JSONArray r = new JSONArray();
        for (String[] row : rows) {
            JSONArray line = new JSONArray();
            for (int i = 0; i + 1 < row.length; i += 2) line.put(new JSONObject().put("text", row[i]).put("callback_data", row[i + 1]));
            r.put(line);
        }
        return new JSONObject().put("inline_keyboard", r);
    }
}
