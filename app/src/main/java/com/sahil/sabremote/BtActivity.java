package com.sahil.sabremote;

import android.Manifest;
import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Phone ko Bluetooth keyboard + media remote (HID) banata hai. Android 9+. */
@TargetApi(28)
@SuppressLint("MissingPermission")
public class BtActivity extends Activity {
    private static final int GREY = 0xFF2A2F3D, BLUE = 0xFF2563EB, RED = 0xFFDC2626, GREEN = 0xFF16A34A;

    // report 1 = keyboard, report 2 = consumer control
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
    private BluetoothAdapter adapter;
    private BluetoothHidDevice hid;
    private BluetoothDevice host;
    private TextView status;
    private long typeDelay;

    private static byte[] bytes(int... v) {
        byte[] b = new byte[v.length];
        for (int i = 0; i < v.length; i++) b[i] = (byte) v[i];
        return b;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildUi();
        if (Build.VERSION.SDK_INT < 28) {
            status.setText("Bluetooth mode ke liye Android 9 ya usse naya chahiye");
            return;
        }
        if (Build.VERSION.SDK_INT >= 31
                && (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED)) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE}, 1);
        } else start();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (results.length == 2 && results[0] == PackageManager.PERMISSION_GRANTED
                && results[1] == PackageManager.PERMISSION_GRANTED) start();
        else status.setText("Nearby devices permission allow karein");
    }

    private void start() {
        BluetoothManager manager = (BluetoothManager) getSystemService(BLUETOOTH_SERVICE);
        adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null) {
            status.setText("Is phone mein Bluetooth nahi hai");
            return;
        }
        if (!adapter.isEnabled()) {
            status.setText("Bluetooth band hai. ON karke yeh screen dobara kholein");
            startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            return;
        }
        boolean ok = adapter.getProfileProxy(this, new BluetoothProfile.ServiceListener() {
            @Override
            public void onServiceConnected(int profile, BluetoothProfile proxy) {
                if (isDestroyed()) {
                    adapter.closeProfileProxy(profile, proxy);
                    return;
                }
                hid = (BluetoothHidDevice) proxy;
                register();
            }

            @Override
            public void onServiceDisconnected(int profile) {
                hid = null;
                host = null;
                status.setText("Bluetooth service band ho gayi");
            }
        }, BluetoothProfile.HID_DEVICE);
        if (!ok) status.setText("Yeh phone Bluetooth remote support nahi karta");
    }

    private void register() {
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                "Sab Remote", "TV remote", "Sab Remote",
                BluetoothHidDevice.SUBCLASS1_COMBO, DESCRIPTOR);
        hid.registerApp(sdp, null, null, getMainExecutor(), new BluetoothHidDevice.Callback() {
            @Override
            public void onAppStatusChanged(BluetoothDevice device, boolean registered) {
                status.setText(registered ? "Taiyar hai. TV jodein ya paired TV chunein"
                        : "Remote register nahi hua. Screen dobara kholein");
            }

            @Override
            public void onConnectionStateChanged(BluetoothDevice device, int state) {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    host = device;
                    status.setText("Connected: " + device.getName());
                } else if (state == BluetoothProfile.STATE_CONNECTING) {
                    status.setText("Connect ho raha hai...");
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    if (device.equals(host)) host = null;
                    status.setText("Disconnected");
                }
            }
        });
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (Build.VERSION.SDK_INT >= 28 && hid != null) {
            if (host != null) hid.disconnect(host);
            hid.unregisterApp();
            adapter.closeProfileProxy(BluetoothProfile.HID_DEVICE, hid);
            hid = null;
        }
        super.onDestroy();
    }

    // ---------- sending ----------
    private boolean ready() {
        if (hid != null && host != null) return true;
        Toast.makeText(this, "Pehle TV connect karein", Toast.LENGTH_SHORT).show();
        return false;
    }

    private void report(int id, byte[] data) {
        if (hid != null && host != null) hid.sendReport(host, id, data);
    }

    private void key(int code, int modifier) {
        report(1, bytes(modifier, 0, code, 0, 0, 0, 0, 0));
        handler.postDelayed(() -> report(1, new byte[8]), 20);
    }

    private void media(int usage) {
        report(2, bytes(usage & 0xFF, usage >> 8));
        handler.postDelayed(() -> report(2, new byte[2]), 40);
    }

    private void type(String s) {
        if (!ready()) return;
        typeDelay = 0;
        for (char c : s.toCharArray()) {
            int code, mod = 0;
            if (c >= 'a' && c <= 'z') code = 4 + c - 'a';
            else if (c >= 'A' && c <= 'Z') { code = 4 + c - 'A'; mod = 2; }
            else if (c >= '1' && c <= '9') code = 30 + c - '1';
            else if (c == '0') code = 39;
            else if (c == ' ') code = 44;
            else if (c == '.') code = 55;
            else if (c == '-') code = 45;
            else continue;
            final int k = code, m = mod;
            handler.postDelayed(() -> key(k, m), typeDelay);
            typeDelay += 60;
        }
    }

    // ---------- UI ----------
    private void connectPicker() {
        if (hid == null || adapter == null) return;
        List<BluetoothDevice> devices = new ArrayList<>(adapter.getBondedDevices());
        if (devices.isEmpty()) {
            Toast.makeText(this, "Koi paired device nahi. Pehle 'Naya TV jodein'", Toast.LENGTH_LONG).show();
            return;
        }
        String[] names = new String[devices.size()];
        for (int i = 0; i < names.length; i++) names[i] = devices.get(i).getName();
        new AlertDialog.Builder(this).setTitle("TV chunein")
                .setItems(names, (d, i) -> { if (hid != null) hid.connect(devices.get(i)); })
                .show();
    }

    private void pair() {
        if (hid == null) return;
        Intent i = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
        i.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120);
        startActivity(i);
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private Button button(String s, int color, Runnable action) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(16);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(16));
        b.setBackground(g);
        b.setMinHeight(dp(60));
        b.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            action.run();
        });
        return b;
    }

    private void row(LinearLayout root, View... views) {
        LinearLayout line = new LinearLayout(this);
        for (View v : views) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            line.addView(v == null ? new View(this) : v, lp);
        }
        root.addView(line, new LinearLayout.LayoutParams(-1, -2));
    }

    private Button keyButton(String label, int color, int code) {
        return button(label, color, () -> { if (ready()) key(code, 0); });
    }

    private Button mediaButton(String label, int color, int usage) {
        return button(label, color, () -> { if (ready()) media(usage); });
    }

    private void buildUi() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.rgb(16, 18, 24));
        sv.setFitsSystemWindows(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(18), dp(14), dp(30));
        sv.addView(root);
        setContentView(sv);

        status = new TextView(this);
        status.setText("Bluetooth shuru ho raha hai...");
        status.setTextSize(18);
        status.setTextColor(Color.WHITE);
        status.setGravity(Gravity.CENTER);
        status.setPadding(0, dp(8), 0, dp(12));
        root.addView(status);

        row(root, button("Naya TV jodein", GREEN, this::pair), button("Paired TV chunein", BLUE, this::connectPicker));
        row(root, mediaButton("Power", RED, 0x30), mediaButton("Home", GREY, 0x223), mediaButton("Menu", GREY, 0x40));
        row(root, null, keyButton("\u25B2", GREY, 0x52), null);
        row(root, keyButton("\u25C0", GREY, 0x50), keyButton("OK", BLUE, 0x28), keyButton("\u25B6", GREY, 0x4F));
        row(root, null, keyButton("\u25BC", GREY, 0x51), null);
        row(root, mediaButton("Back", GREY, 0x224), mediaButton("Search", GREY, 0x221), mediaButton("Mute", GREY, 0xE2));
        row(root, mediaButton("Vol -", GREY, 0xEA), mediaButton("Vol +", GREY, 0xE9));
        row(root, mediaButton("Prev", GREY, 0xB6), mediaButton("Play/Pause", GREY, 0xCD), mediaButton("Next", GREY, 0xB5));

        EditText input = new EditText(this);
        input.setHint("TV par likhne ke liye (English)");
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        root.addView(input);
        row(root, button("Bhejein", BLUE, () -> type(input.getText().toString())),
                keyButton("Delete", GREY, 0x2A), keyButton("Enter", GREY, 0x28));
    }
}
