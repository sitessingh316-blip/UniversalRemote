package com.sahil.sabremote;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

/** Phone ko Bluetooth keyboard + media remote banata hai (Android 9+). */
@TargetApi(28)
@SuppressLint("MissingPermission")
final class BtLink implements Link {
    static final BtLink INSTANCE = new BtLink();

    private static final byte[] DESCRIPTOR = bytes(
            0x05,0x01, 0x09,0x06, 0xA1,0x01, 0x85,0x01,
            0x05,0x07, 0x19,0xE0, 0x29,0xE7, 0x15,0x00, 0x25,0x01, 0x75,0x01, 0x95,0x08, 0x81,0x02,
            0x95,0x01, 0x75,0x08, 0x81,0x01,
            0x95,0x06, 0x75,0x08, 0x15,0x00, 0x25,0x65, 0x05,0x07, 0x19,0x00, 0x29,0x65, 0x81,0x00,
            0xC0,
            0x05,0x0C, 0x09,0x01, 0xA1,0x01, 0x85,0x02,
            0x15,0x00, 0x26,0xFF,0x03, 0x19,0x00, 0x2A,0xFF,0x03, 0x75,0x10, 0x95,0x01, 0x81,0x00,
            0xC0);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Context app;
    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice host;
    private boolean opening;
    private String status = "Bluetooth shuru ho raha hai...";
    Runnable listener;

    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return b;
    }

    String status() { return status; }

    boolean connected() { return host != null; }

    private void set(String s) {
        status = s;
        if (listener != null) listener.run();
    }

    void start(Context context) {
        app = context.getApplicationContext();
        BluetoothManager m = (BluetoothManager) app.getSystemService(Context.BLUETOOTH_SERVICE);
        adapter = m == null ? null : m.getAdapter();
        if (adapter == null) { set("Is phone mein Bluetooth nahi hai"); return; }
        if (!adapter.isEnabled()) { set("Bluetooth ON karke screen dobara kholein"); return; }
        if (hid != null || opening) { set(status); return; }
        opening = adapter.getProfileProxy(app, new BluetoothProfile.ServiceListener() {
            public void onServiceConnected(int profile, BluetoothProfile proxy) {
                opening = false;
                hid = (BluetoothHidDevice) proxy;
                register();
            }
            public void onServiceDisconnected(int profile) {
                hid = null;
                host = null;
                set("Bluetooth service band ho gayi");
            }
        }, BluetoothProfile.HID_DEVICE);
        if (!opening) set("Yeh phone Bluetooth remote support nahi karta");
    }

    private void register() {
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                "Sab Remote", "TV remote", "Sab Remote", BluetoothHidDevice.SUBCLASS1_COMBO, DESCRIPTOR);
        hid.registerApp(sdp, null, null, app.getMainExecutor(), new BluetoothHidDevice.Callback() {
            @Override
            public void onAppStatusChanged(BluetoothDevice device, boolean registered) {
                set(registered ? "Taiyar hai. TV jodein ya paired TV chunein" : "Remote register nahi hua");
            }
            @Override
            public void onConnectionStateChanged(BluetoothDevice device, int state) {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    host = device;
                    set("Connected: " + device.getName());
                } else if (state == BluetoothProfile.STATE_CONNECTING) {
                    set("Connect ho raha hai...");
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    if (device.equals(host)) host = null;
                    set("Disconnected");
                }
            }
        });
    }

    List<BluetoothDevice> bonded() {
        return hid == null ? new ArrayList<>() : new ArrayList<>(adapter.getBondedDevices());
    }

    void connect(BluetoothDevice d) { if (hid != null) hid.connect(d); }

    void stop() {
        if (hid == null) return;
        if (host != null) hid.disconnect(host);
        hid.unregisterApp();
        adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid);
        hid = null;
        host = null;
    }

    public String title() { return host == null ? "Bluetooth (connect nahi)" : "Bluetooth: " + host.getName(); }

    public boolean has(Key k) { return k.hidReport != 0; }

    public void send(Key k) {
        if (hid == null || host == null) { Ui.toast(app, "Pehle TV connect karein"); return; }
        if (k.hidReport == 1) {
            hid.sendReport(host, 1, bytes(0, 0, k.hid, 0, 0, 0, 0, 0));
            release(1, 8);
        } else {
            hid.sendReport(host, 2, bytes(k.hid & 0xFF, k.hid >> 8));
            release(2, 2);
        }
    }

    private void release(int report, int size) {
        handler.postDelayed(() -> {
            if (hid != null && host != null) hid.sendReport(host, report, new byte[size]);
        }, 30);
    }
}
