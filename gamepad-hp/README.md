# Gamepad TV (`id.elkhair.gamepad`)

Aplikasi HP yang menjadikan HP **gamepad + keyboard + mouse Bluetooth** untuk Android TV. Tanpa iklan dan analitik,
**tidak perlu aplikasi apa pun di TV** (izin INTERNET hanya untuk jalur Wi-Fi di jaringan rumah): TV melihat HP sebagai gamepad Bluetooth biasa, jadi bekerja di
semua game dan menu.

## Jalur sambungan
- **Wi-Fi (bawaan, dipakai di TV eL Khair).** HP tersambung ke adb jaringan TV (port 5555), menaruh APK-nya sendiri di
  `/data/local/tmp`, lalu menjalankan `Injector` di TV sebagai proses shell (`app_process`). Tombol dan sentuhan
  dikirim lewat TCP langsung (port 27184, tanpa Nagle) dan disuntikkan sebagai tombol/sentuhan asli, jadi jalan di semua
  game dan menu. Syarat: HP dan TV satu Wi-Fi, debug jaringan TV aktif. Kotak tengah = layar sentuh TV.
- **Bluetooth biasa (HID Device)** dan **Bluetooth LE (HOGP)**: untuk TV lain. TV Toshiba/Hisense Android 11 di sini
  menolak sambungan HID yang dimulai HP ("Reject Incoming HID Connection") dan tidak menampilkan HP BLE di
  "Tambah aksesori", jadi dua jalur ini tidak dipakai di sana.

## Kenapa Bluetooth HID?
Android tidak mengizinkan aplikasi biasa menyuntikkan tombol ke aplikasi lain. Penerima di TV lewat aksesibilitas hanya
bisa gestur/aksi global, tidak bisa tombol D-pad/gamepad ke game. API `BluetoothHidDevice` (Android 9+) membuat HP
tampil sebagai perangkat input sungguhan, sehingga tombol masuk ke game seperti dari gamepad fisik.

Syarat: HP Android 9+ yang mendukung profil *HID Device* (kebanyakan HP; beberapa merek mematikannya — aplikasi akan
menampilkan “HP ini tidak mendukung…”).

## Kontrol
| Kontrol | Dikirim ke TV |
|---|---|
| D-pad (geser untuk ganti arah, 8/4 arah) | tombol panah keyboard (default) atau hat gamepad (⚙) |
| OK di tengah D-pad | Enter (mode panah) / tombol A (mode gamepad) |
| A B X Y, L R, SELECT START | tombol gamepad (A juga = OK, B juga = Kembali di menu) |
| Back, Home, Menu, ⏯, Vol −/+ | tombol media/sistem |
| Tombol volume HP | volume TV |
| Touchpad | mouse: geser = kursor, ketuk = klik/sentuh, 2x ketuk + tahan = seret, 2 jari = gulir |

## Pemasangan pertama
1. Pasang APK di HP, buka **Gamepad TV**, izinkan *Perangkat sekitar*.
2. ⚙/Hubungkan → **+ Pasangkan TV baru** → *Buat HP terlihat*, lalu di TV: Pengaturan → Remote & Aksesori →
   Tambah aksesori → pilih nama HP. (Atau pasangkan dari menu Bluetooth HP.)
3. Berikutnya cukup buka aplikasi: tersambung otomatis ke TV terakhir.

Pasangan lama yang dibuat sebelum aplikasi ini terpasang kadang tidak mau tersambung sebagai gamepad: lupakan pasangan
di HP lalu pasangkan ulang dengan aplikasi terbuka.

## Build
```
./gradlew assembleRelease
```
Ditandatangani dengan keystore eL Khair (`keystore/keystore.properties` di folder induk, di luar git), sama seperti
modul lain. Butuh JDK 17 (bukan JRE).
