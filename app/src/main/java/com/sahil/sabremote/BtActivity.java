package com.sahil.sabremote;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

@SuppressLint({"MissingPermission", "NewApi"})
public class BtActivity extends Activity {
    private TextView status;
    private boolean allowed;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = Ui.page(this);
        Ui.text(root, "Bluetooth Remote", 24);
        status = Ui.text(root, "", 17);
        Ui.add(root, Ui.button(this, "Naya TV jodein", Ui.GREEN, this::pair));
        Ui.add(root, Ui.button(this, "Paired TV chunein", Ui.BLUE, this::choose));
        Ui.add(root, Ui.button(this, "Remote kholein", Ui.ACCENT,
                () -> startActivity(new Intent(this, RemoteActivity.class).putExtra("mode", "bt"))));
        if (Build.VERSION.SDK_INT < 28) {
            status.setText("Bluetooth mode ke liye Android 9 ya naya chahiye");
        } else if (Build.VERSION.SDK_INT >= 31
                && (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED)) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE}, 1);
        } else allowed = true;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        allowed = results.length == 2 && results[0] == PackageManager.PERMISSION_GRANTED
                && results[1] == PackageManager.PERMISSION_GRANTED;
        if (allowed) begin();
        else status.setText("Nearby devices permission allow karein");
    }

    private void begin() {
        BtLink.INSTANCE.listener = () -> status.setText(BtLink.INSTANCE.status());
        BtLink.INSTANCE.start(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (allowed) begin();
    }

    @Override
    protected void onDestroy() {
        BtLink.INSTANCE.listener = null;
        super.onDestroy();
    }

    private void pair() {
        if (!allowed) return;
        Intent i = new Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE);
        i.putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120);
        startActivity(i);
    }

    private void choose() {
        if (!allowed) return;
        List<BluetoothDevice> devices = BtLink.INSTANCE.bonded();
        if (devices.isEmpty()) {
            Ui.toast(this, "Koi paired device nahi. Pehle 'Naya TV jodein'");
            return;
        }
        String[] names = new String[devices.size()];
        for (int i = 0; i < names.length; i++) names[i] = devices.get(i).getName();
        new AlertDialog.Builder(this).setTitle("TV chunein")
                .setItems(names, (d, i) -> BtLink.INSTANCE.connect(devices.get(i)))
                .show();
    }
}
