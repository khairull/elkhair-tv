package id.elkhair.gamepad;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

/**
 * Layanan latar depan. Android otomatis mencabut pendaftaran gamepad Bluetooth (HID Device) begitu aplikasinya
 * tidak lagi di latar depan — mis. saat pengguna membuka menu Bluetooth untuk pairing — sehingga TV tidak melihat
 * layanan gamepad dan menolak sambungan. Selama layanan ini jalan, pendaftaran tetap hidup.
 */
public class GamepadService extends Service {
    private static final String CH = "gamepad";

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(new NotificationChannel(CH, "Gamepad aktif", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.icon)
                .setContentTitle("Gamepad TV aktif")
                .setContentText("Ketuk untuk membuka gamepad")
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
            else startForeground(1, n);
        } catch (Exception e) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
