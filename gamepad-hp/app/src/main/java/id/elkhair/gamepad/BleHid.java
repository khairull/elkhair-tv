package id.elkhair.gamepad;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattServer;
import android.bluetooth.BluetoothGattServerCallback;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.le.AdvertiseCallback;
import android.bluetooth.le.AdvertiseData;
import android.bluetooth.le.AdvertiseSettings;
import android.bluetooth.le.BluetoothLeAdvertiser;
import android.content.Context;
import android.os.ParcelUuid;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.UUID;

/**
 * Gamepad lewat Bluetooth LE (HID over GATT / HOGP). TV menemukannya di "Tambah aksesori" seperti remote/gamepad BLE,
 * lalu TV sendiri yang memasangkan dan membuka sambungan — cocok untuk TV yang menolak sambungan HID klasik dari HP.
 */
@SuppressLint("MissingPermission")
final class BleHid {
    interface Listener { void onBleState(String text, BluetoothDevice connected); }

    private static UUID u16(int v) { return UUID.fromString(String.format("%08x-0000-1000-8000-00805f9b34fb", v)); }

    private static final UUID S_HID = u16(0x1812), S_BAT = u16(0x180F), S_DIS = u16(0x180A);
    private static final UUID C_INFO = u16(0x2A4A), C_MAP = u16(0x2A4B), C_CTRL = u16(0x2A4C), C_REPORT = u16(0x2A4D),
            C_PROTO = u16(0x2A4E), C_BAT = u16(0x2A19), C_PNP = u16(0x2A50), C_MANUF = u16(0x2A29);
    private static final UUID D_CCCD = u16(0x2902), D_REF = u16(0x2908);
    private static final int[] IDS = {Hid.ID_KEYBOARD, Hid.ID_CONSUMER, Hid.ID_MOUSE, Hid.ID_GAMEPAD};

    private final Context ctx;
    private final BluetoothManager bm;
    private final byte[] reportMap;
    private final Listener l;
    private BluetoothGattServer server;
    private BluetoothLeAdvertiser adv;
    private final ArrayDeque<BluetoothGattService> pending = new ArrayDeque<>();
    private final HashMap<Integer, BluetoothGattCharacteristic> reports = new HashMap<>();
    private final HashMap<Integer, byte[]> lastValue = new HashMap<>();
    private BluetoothGattCharacteristic battery;
    private volatile BluetoothDevice host;
    private boolean advertising;

    // Antrian notifikasi: Android hanya boleh satu notifikasi menunggu pada satu waktu.
    private final ArrayDeque<Object[]> queue = new ArrayDeque<>();
    private boolean sending;

    BleHid(Context ctx, byte[] reportMap, Listener l) {
        this.ctx = ctx;
        this.bm = ctx.getSystemService(BluetoothManager.class);
        this.reportMap = reportMap;
        this.l = l;
    }

    BluetoothDevice host() { return host; }

    boolean start() {
        BluetoothAdapter a = bm.getAdapter();
        if (a == null || !a.isEnabled()) { l.onBleState("Bluetooth HP mati.", null); return false; }
        adv = a.getBluetoothLeAdvertiser();
        if (adv == null || !a.isMultipleAdvertisementSupported()) {
            l.onBleState("HP ini tidak bisa beriklan Bluetooth LE, mode BLE tidak didukung.", null);
            return false;
        }
        server = bm.openGattServer(ctx, cb);
        if (server == null) { l.onBleState("Gagal membuka GATT server.", null); return false; }
        pending.clear();
        pending.add(hidService());
        pending.add(batteryService());
        pending.add(disService());
        server.addService(pending.poll());
        l.onBleState("Menyiapkan mode BLE…", null);
        return true;
    }

    void stop() {
        try { if (advertising) adv.stopAdvertising(advCb); } catch (Exception ignored) { }
        advertising = false;
        try {
            if (server != null) {
                if (host != null) server.cancelConnection(host);
                server.close();
            }
        } catch (Exception ignored) { }
        server = null;
        host = null;
        synchronized (queue) { queue.clear(); sending = false; }
    }

    // ---------- Layanan ----------

    private BluetoothGattService hidService() {
        BluetoothGattService s = new BluetoothGattService(S_HID, BluetoothGattService.SERVICE_TYPE_PRIMARY);
        s.addCharacteristic(ro(C_INFO, new byte[]{0x11, 0x01, 0x00, 0x02}));
        s.addCharacteristic(ro(C_MAP, reportMap));
        BluetoothGattCharacteristic ctrl = new BluetoothGattCharacteristic(C_CTRL,
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE, BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED);
        s.addCharacteristic(ctrl);
        BluetoothGattCharacteristic proto = new BluetoothGattCharacteristic(C_PROTO,
                BluetoothGattCharacteristic.PROPERTY_READ | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED | BluetoothGattCharacteristic.PERMISSION_WRITE_ENCRYPTED);
        proto.setValue(new byte[]{1});
        s.addCharacteristic(proto);
        for (int id : IDS) {
            BluetoothGattCharacteristic r = new BluetoothGattCharacteristic(C_REPORT,
                    BluetoothGattCharacteristic.PROPERTY_READ | BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                    BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED);
            r.setValue(new byte[size(id)]);
            BluetoothGattDescriptor cccd = new BluetoothGattDescriptor(D_CCCD,
                    BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED | BluetoothGattDescriptor.PERMISSION_WRITE_ENCRYPTED);
            cccd.setValue(new byte[]{0, 0});
            r.addDescriptor(cccd);
            BluetoothGattDescriptor ref = new BluetoothGattDescriptor(D_REF, BluetoothGattDescriptor.PERMISSION_READ_ENCRYPTED);
            ref.setValue(new byte[]{(byte) id, 0x01});
            r.addDescriptor(ref);
            s.addCharacteristic(r);
            reports.put(id, r);
        }
        return s;
    }

    private BluetoothGattService batteryService() {
        BluetoothGattService s = new BluetoothGattService(S_BAT, BluetoothGattService.SERVICE_TYPE_PRIMARY);
        battery = new BluetoothGattCharacteristic(C_BAT,
                BluetoothGattCharacteristic.PROPERTY_READ | BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                BluetoothGattCharacteristic.PERMISSION_READ);
        battery.setValue(new byte[]{100});
        BluetoothGattDescriptor cccd = new BluetoothGattDescriptor(D_CCCD,
                BluetoothGattDescriptor.PERMISSION_READ | BluetoothGattDescriptor.PERMISSION_WRITE);
        cccd.setValue(new byte[]{0, 0});
        battery.addDescriptor(cccd);
        s.addCharacteristic(battery);
        return s;
    }

    private BluetoothGattService disService() {
        BluetoothGattService s = new BluetoothGattService(S_DIS, BluetoothGattService.SERVICE_TYPE_PRIMARY);
        s.addCharacteristic(ro(C_MANUF, "eL Khair".getBytes()));
        // PnP ID: sumber USB-IF, VID/PID bebas (gamepad generik), versi 1.0
        s.addCharacteristic(ro(C_PNP, new byte[]{0x02, 0x6B, 0x1D, 0x46, 0x02, 0x00, 0x01}));
        return s;
    }

    private static BluetoothGattCharacteristic ro(UUID u, byte[] v) {
        BluetoothGattCharacteristic c = new BluetoothGattCharacteristic(u, BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ_ENCRYPTED);
        c.setValue(v);
        return c;
    }

    private static int size(int id) {
        switch (id) {
            case Hid.ID_KEYBOARD: return 8;
            case Hid.ID_CONSUMER: return 2;
            case Hid.ID_MOUSE: return 4;
            default: return 7;
        }
    }

    // ---------- Iklan ----------

    private void advertise() {
        if (advertising || adv == null) return;
        AdvertiseSettings set = new AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
                .setConnectable(true).setTimeout(0).build();
        AdvertiseData data = new AdvertiseData.Builder()
                .addServiceUuid(new ParcelUuid(S_HID))
                .setIncludeDeviceName(true)
                .build();
        try {
            adv.startAdvertising(set, data, advCb);
            advertising = true;
        } catch (Exception e) {
            l.onBleState("Gagal beriklan BLE: " + e.getMessage(), null);
        }
    }

    private final AdvertiseCallback advCb = new AdvertiseCallback() {
        @Override public void onStartSuccess(AdvertiseSettings s) {
            if (host == null) l.onBleState("Mode BLE siap. Di TV: Setelan → Remote & aksesori → Tambahkan aksesori.", null);
        }

        @Override public void onStartFailure(int errorCode) {
            advertising = false;
            l.onBleState("Gagal beriklan BLE (kode " + errorCode + "). Nama HP mungkin terlalu panjang.", null);
        }
    };

    // ---------- GATT ----------

    private final BluetoothGattServerCallback cb = new BluetoothGattServerCallback() {
        @Override public void onServiceAdded(int status, BluetoothGattService service) {
            BluetoothGattService next = pending.poll();
            if (next != null && server != null) server.addService(next);
            else advertise();
        }

        @Override public void onConnectionStateChange(BluetoothDevice d, int status, int newState) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                host = d;
                try { if (advertising) { adv.stopAdvertising(advCb); advertising = false; } } catch (Exception ignored) { }
                // Pertahankan sambungan dari sisi HP juga.
                try { server.connect(d, false); } catch (Exception ignored) { }
                l.onBleState("Terhubung (BLE) ke " + name(d), d);
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (d.equals(host)) host = null;
                synchronized (queue) { queue.clear(); sending = false; }
                l.onBleState("Terputus (BLE). Menunggu TV…", null);
                advertise();
            }
        }

        @Override public void onCharacteristicReadRequest(BluetoothDevice d, int reqId, int offset, BluetoothGattCharacteristic c) {
            byte[] v = c.getValue();
            if (v == null) v = new byte[0];
            if (offset > v.length) { server.sendResponse(d, reqId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null); return; }
            server.sendResponse(d, reqId, BluetoothGatt.GATT_SUCCESS, offset, Arrays.copyOfRange(v, offset, v.length));
        }

        @Override public void onCharacteristicWriteRequest(BluetoothDevice d, int reqId, BluetoothGattCharacteristic c,
                                                           boolean prepared, boolean needResp, int offset, byte[] value) {
            if (C_PROTO.equals(c.getUuid()) && value != null) c.setValue(value);
            if (needResp) server.sendResponse(d, reqId, BluetoothGatt.GATT_SUCCESS, 0, null);
        }

        @Override public void onDescriptorReadRequest(BluetoothDevice d, int reqId, int offset, BluetoothGattDescriptor desc) {
            byte[] v = desc.getValue();
            if (v == null) v = new byte[0];
            if (offset > v.length) { server.sendResponse(d, reqId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null); return; }
            server.sendResponse(d, reqId, BluetoothGatt.GATT_SUCCESS, offset, Arrays.copyOfRange(v, offset, v.length));
        }

        @Override public void onDescriptorWriteRequest(BluetoothDevice d, int reqId, BluetoothGattDescriptor desc,
                                                       boolean prepared, boolean needResp, int offset, byte[] value) {
            if (D_CCCD.equals(desc.getUuid()) && value != null) desc.setValue(value);
            if (needResp) server.sendResponse(d, reqId, BluetoothGatt.GATT_SUCCESS, 0, null);
        }

        @Override public void onNotificationSent(BluetoothDevice d, int status) {
            synchronized (queue) { sending = false; }
            pump();
        }
    };

    private String name(BluetoothDevice d) {
        try { String n = d.getName(); return n != null ? n : d.getAddress(); } catch (Exception e) { return "TV"; }
    }

    // ---------- Kirim laporan ----------

    void send(int id, byte[] data) {
        BluetoothGattCharacteristic c = reports.get(id);
        if (c == null || host == null || server == null) return;
        byte[] cccd = c.getDescriptor(D_CCCD).getValue();
        if (cccd == null || (cccd[0] & 1) == 0) return; // TV belum berlangganan
        synchronized (queue) {
            // Gerakan mouse boleh menumpuk, laporan tombol tidak boleh hilang.
            queue.add(new Object[]{c, data});
            if (queue.size() > 64) queue.poll();
        }
        lastValue.put(id, data);
        pump();
    }

    private void pump() {
        Object[] item;
        synchronized (queue) {
            if (sending || queue.isEmpty()) return;
            item = queue.poll();
            sending = true;
        }
        BluetoothGattCharacteristic c = (BluetoothGattCharacteristic) item[0];
        c.setValue((byte[]) item[1]);
        boolean ok = false;
        try {
            BluetoothDevice h = host;
            if (h != null && server != null) ok = server.notifyCharacteristicChanged(h, c, false);
        } catch (Exception ignored) { }
        if (!ok) {
            synchronized (queue) { sending = false; }
        }
    }
}
