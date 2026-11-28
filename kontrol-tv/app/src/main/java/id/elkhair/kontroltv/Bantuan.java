package id.elkhair.kontroltv;

import org.json.JSONArray;
import org.json.JSONObject;

/** /bantuan: penjelasan tiap perintah dalam satu pesan berhalaman (HTML, tombol ◀ ▶ dan tab kategori). */
final class Bantuan {
    private Bantuan() {}

    private static final String[] TAB = {"📺 Umum", "🔒 Aplikasi", "🛡 Kunci TV", "🕌 Sholat", "🖼 Foto & APK", "⚙️ Atur"};

    private static String cmd(String c, String d) { return "<code>" + c + "</code>\n" + d + "\n\n"; }

    private static final String[] PAGES = {
            "<b>📺 Umum &amp; Media</b>\n<blockquote>"
            + cmd("/menu", "Menu utama dengan tombol kategori (juga /start).")
            + cmd("/status", "Layar menyala/standby, aplikasi yang sedang dibuka, status penjaga kunci.")
            + cmd("/remote", "Remote TV di Telegram: arah, OK, Back, Home, volume, media, standby, nyalakan.")
            + cmd("/standby", "Matikan layar TV.")
            + cmd("/nyalakan", "Nyalakan layar dari standby (juga /hidupkan). Tidak bisa bila TV mati total.")
            + cmd("/tutup", "Tutup aplikasi yang sedang tampil, kembali ke Home.")
            + cmd("/pause  /play  /next  /prev", "Kendali pemutar yang aktif (SmartTube, Al-Qur'an TV, dll.).")
            + cmd("/volume 30", "Atur volume 0–100. Tanpa angka: lihat volume sekarang.")
            + cmd("/mute", "Bisukan / bunyikan lagi.")
            + "<b>Link YouTube</b>\nKirim link ke chat, langsung diputar di TV lewat SmartTube.</blockquote>",

            "<b>🔒 Kunci Aplikasi</b>\n<i>nama = sebagian nama aplikasi, mis. youtube · durasi: 30m, 2j, 1j30m</i>\n<blockquote>"
            + cmd("/apps", "Daftar aplikasi dengan tombol kunci/buka.")
            + cmd("/kunci nama", "Kunci aplikasi; bila sedang dibuka langsung ditutup.")
            + cmd("/buka nama [menit]", "Buka kunci. Dengan menit: hanya sementara, lalu terkunci lagi.")
            + cmd("/terkunci", "Daftar aplikasi yang terkunci.")
            + cmd("/kuncisemua [1j]", "Kunci semua aplikasi hiburan, sampai dibuka atau selama durasi.")
            + cmd("/bukasemua", "Cabut kunci-semua (kunci per aplikasi tetap berlaku).")
            + cmd("/jadwal nama 21:00-05:00", "Kunci otomatis tiap hari. /jadwal: daftar · /jadwal hapus nama")
            + cmd("/batas nama 2j", "Batas pemakaian harian, habis = terkunci sampai besok. /batas: daftar · /batas hapus nama")
            .trim() + "</blockquote>",

            "<b>🛡 Kunci Seluruh TV</b>\n<blockquote>"
            + cmd("/kuncitv [1j] [pesan]", "Layar kunci menutupi seluruh TV, opsional dengan durasi dan pesan.\nContoh: /kuncitv 1j Waktunya belajar")
            + cmd("/bukatv [menit]", "Buka kunci TV. Dengan menit: buka sementara, lalu terkunci lagi.")
            + cmd("/jadwaltv 21:00-05:00", "Kunci TV otomatis tiap hari. /jadwaltv: lihat · /jadwaltv hapus")
            + cmd("/pin 1234", "PIN darurat 4–8 angka untuk membuka kunci langsung di TV. Pesan berisi PIN otomatis dihapus.")
            .trim() + "</blockquote>",

            "<b>🕌 Sholat, Laporan &amp; Pesan</b>\n<blockquote>"
            + cmd("/sholat", "Jadwal sholat hari ini.")
            + cmd("/pengingat 10", "Pengingat ke HP 10 menit sebelum waktu sholat. /pengingat mati")
            + cmd("/modesholat 15", "Saat waktu sholat, aplikasi hiburan dikunci 15 menit. /modesholat mati")
            + cmd("/cuaca", "Cuaca saat ini di lokasi TV.")
            + cmd("/laporan", "Lama pemakaian tiap aplikasi hari ini.")
            + cmd("/laporanotomatis 21:00", "Kirim laporan tiap hari pada jam itu. /laporanotomatis mati")
            + cmd("/notifapp", "Hidup/matikan notifikasi ke HP setiap ada aplikasi dibuka.")
            + cmd("/log", "20 aktivitas terakhir.")
            + cmd("/pesan teks", "Tampilkan pesan di tengah layar TV dengan bunyi.\nContoh: /pesan Ayo makan malam!")
            .trim() + "</blockquote>",

            "<b>🖼 Foto &amp; Aplikasi</b>\n<blockquote>"
            + "<b>Kirim foto</b>\nMasuk folder Wallpaper (screensaver foto). Beri keterangan <code>home</code> agar langsung jadi background Home.\n\n"
            + cmd("/background", "Pilih background Home dari folder Wallpaper (juga /wallpaper).")
            + cmd("/folder", "Isi folder Wallpaper: lihat, jadikan background, hapus.")
            + "<b>Kirim file .apk</b>\nDipasang di TV (maks 20 MB), konfirmasi muncul di layar TV.\n\n"
            + cmd("/pasang https://…/app.apk", "Pasang APK dari link (maks 300 MB).")
            + cmd("/hapus nama", "Uninstall aplikasi, konfirmasi di TV.")
            .trim() + "</blockquote>",

            "<b>⚙️ Pengaturan &amp; Keamanan</b>\n<blockquote>"
            + cmd("/pengaturan", "Buka layar pengaturan Kontrol TV di TV, akses 5 menit.")
            + cmd("/izin", "Periksa izin aplikasi dan pulihkan otomatis yang bisa (juga /perbaiki).")
            + cmd("/admin", "Daftar admin. /admin tambah ID · /admin hapus ID (hanya pemilik).")
            + cmd("/alias ID Ibu", "Nama pengirim yang tampil di TV untuk chat ID itu (hanya pemilik).")
            + cmd("/lepas", "Putuskan bot dari TV ini, dengan konfirmasi (hanya pemilik).")
            .trim() + "</blockquote>"
    };

    static String text(int page) {
        int p = clamp(page);
        return "❓ <b>Bantuan Kontrol TV</b>  ·  " + (p + 1) + "/" + PAGES.length + "\n\n" + PAGES[p];
    }

    static JSONObject keyboard(int page) throws Exception {
        int p = clamp(page);
        JSONArray rows = new JSONArray();
        JSONArray tabs = new JSONArray();
        for (int i = 0; i < TAB.length; i++) {
            tabs.put(btn(i == p ? "• " + TAB[i] + " •" : TAB[i], "h:" + i));
            if (tabs.length() == 3) { rows.put(tabs); tabs = new JSONArray(); }
        }
        if (tabs.length() > 0) rows.put(tabs);
        rows.put(new JSONArray()
                .put(btn("◀", "h:" + clamp(p - 1 < 0 ? PAGES.length - 1 : p - 1)))
                .put(btn((p + 1) + " / " + PAGES.length, "h:" + p))
                .put(btn("▶", "h:" + (p + 1 >= PAGES.length ? 0 : p + 1))));
        rows.put(new JSONArray().put(btn("🏠 Menu utama", "m:main")).put(btn("🎮 Remote", "m:remote")));
        return new JSONObject().put("inline_keyboard", rows);
    }

    static void send(String token, long chat) throws Exception {
        Bot.api(token, "sendMessage", new JSONObject().put("chat_id", chat).put("parse_mode", "HTML")
                .put("text", text(0)).put("reply_markup", keyboard(0))
                .put("link_preview_options", new JSONObject().put("is_disabled", true)), 15000);
    }

    /** Tombol halaman (callback "h:N"): ganti isi pesan yang sama. */
    static void page(String token, long chat, long msgId, int page) throws Exception {
        try {
            Bot.api(token, "editMessageText", new JSONObject().put("chat_id", chat).put("message_id", msgId).put("parse_mode", "HTML")
                    .put("text", text(page)).put("reply_markup", keyboard(page))
                    .put("link_preview_options", new JSONObject().put("is_disabled", true)), 15000);
        } catch (Exception ignored) {}   // "message is not modified" saat menekan halaman yang sama
    }

    private static int clamp(int p) { return Math.max(0, Math.min(PAGES.length - 1, p)); }

    private static JSONObject btn(String t, String d) throws Exception { return new JSONObject().put("text", t).put("callback_data", d); }
}
