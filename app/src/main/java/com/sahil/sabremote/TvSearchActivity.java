package com.sahil.sabremote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;

public class TvSearchActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, String> found = new LinkedHashMap<>();   // host -> naam
    private final ArrayDeque<NsdServiceInfo> queue = new ArrayDeque<>();
    private NsdManager nsd;
    private NsdManager.DiscoveryListener discovery;
    private boolean resolving;
    private LinearLayout list;
    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        WifiLink.INSTANCE.init(this);
        nsd = (NsdManager) getSystemService(Context.NSD_SERVICE);
        LinearLayout root = Ui.page(this);
        Ui.text(root, "Android TV dhoondein", 24);
        status = Ui.text(root, "", 14);
        list = Ui.column(this);
        root.addView(list);
        Ui.add(root, Ui.button(this, "\u21BB Dobara search", Ui.KEY, () -> { stop(); search(); }));
        Ui.add(root, Ui.button(this, "IP address se jodein", Ui.KEY, this::manual));
    }

    @Override
    protected void onStart() {
        super.onStart();
        search();
    }

    @Override
    protected void onStop() {
        stop();
        super.onStop();
    }

    private void search() {
        found.clear();
        queue.clear();
        list.removeAllViews();
        status.setText("Search ho raha hai... phone aur TV ek hi Wi-Fi par hon");
        discovery = new NsdManager.DiscoveryListener() {
            public void onStartDiscoveryFailed(String t, int e) { main.post(() -> status.setText("Search shuru nahi hui (" + e + ")")); }
            public void onStopDiscoveryFailed(String t, int e) { }
            public void onDiscoveryStarted(String t) { }
            public void onDiscoveryStopped(String t) { }
            public void onServiceFound(NsdServiceInfo s) { main.post(() -> { queue.add(s); resolveNext(); }); }
            public void onServiceLost(NsdServiceInfo s) { }
        };
        nsd.discoverServices("_androidtvremote2._tcp.", NsdManager.PROTOCOL_DNS_SD, discovery);
    }

    private void stop() {
        if (discovery != null) {
            try { nsd.stopServiceDiscovery(discovery); } catch (IllegalArgumentException ignored) { }
            discovery = null;
        }
    }

    private void resolveNext() {
        if (resolving || queue.isEmpty()) return;
        resolving = true;
        nsd.resolveService(queue.poll(), new NsdManager.ResolveListener() {
            public void onResolveFailed(NsdServiceInfo s, int e) {
                main.post(() -> { resolving = false; resolveNext(); });
            }
            public void onServiceResolved(NsdServiceInfo s) {
                main.post(() -> {
                    resolving = false;
                    if (s.getHost() != null && found.put(s.getHost().getHostAddress(), s.getServiceName()) == null)
                        addTv(s.getHost().getHostAddress(), s.getServiceName());
                    resolveNext();
                });
            }
        });
    }

    private void addTv(String host, String name) {
        status.setText("TV mil gaya - Connect dabayein");
        Ui.add(list, Ui.button(this, name + "\n" + host + "   \u2022   Connect", Ui.ACCENT, () -> connect(host, name)));
    }

    private void connect(String host, String name) {
        status.setText("Connect ho raha hai...");
        if (!WifiLink.INSTANCE.isPaired(host)) {
            pair(host, name);
            return;
        }
        WifiLink.INSTANCE.connect(host, name, err -> {
            if (isFinishing() || isDestroyed()) return;
            if (err == null) openRemote();
            else {
                status.setText("Connect nahi hua: " + err);
                new AlertDialog.Builder(this).setMessage("Dobara pair karein?")
                        .setPositiveButton("Haan", (d, w) -> pair(host, name))
                        .setNegativeButton("Nahi", null).show();
            }
        });
    }

    private void pair(String host, String name) {
        WifiLink.INSTANCE.pair(host, answer -> {
            if (isFinishing() || isDestroyed()) { answer.accept(""); return; }
            EditText code = new EditText(this);
            code.setSingleLine(true);
            code.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
            new AlertDialog.Builder(this)
                    .setTitle("TV par jo code dikha, woh likhein")
                    .setView(code)
                    .setCancelable(false)
                    .setPositiveButton("Pair", (d, w) -> answer.accept(code.getText().toString()))
                    .setNegativeButton("Cancel", (d, w) -> answer.accept(""))
                    .show();
        }, err -> {
            if (isFinishing() || isDestroyed()) return;
            if (err != null) status.setText("Pairing fail: " + err);
            else WifiLink.INSTANCE.connect(host, name, e -> {
                if (isFinishing() || isDestroyed()) return;
                if (e == null) openRemote(); else status.setText("Connect nahi hua: " + e);
            });
        });
    }

    private void manual() {
        EditText ip = new EditText(this);
        ip.setHint("192.168.1.20");
        ip.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("TV ka IP address").setView(ip)
                .setPositiveButton("Connect", (d, w) -> {
                    String host = ip.getText().toString().trim();
                    if (!host.isEmpty()) connect(host, "Android TV");
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void openRemote() {
        startActivity(new Intent(this, RemoteActivity.class).putExtra("mode", "wifi"));
    }
}
