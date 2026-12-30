package com.sahil.sabremote;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;

/** Ek hi remote screen: IR, Bluetooth aur Wi-Fi ke liye. */
public class RemoteActivity extends Activity {
    private static final String[] TABS = {"Remote", "Control", "Mirroring", "Settings"};

    private Link link;
    private String mode;
    private int tab;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("sabremote", MODE_PRIVATE);
        mode = getIntent().getStringExtra("mode");
        if ("wifi".equals(mode)) {
            WifiLink.INSTANCE.init(this);
            link = WifiLink.INSTANCE;
        } else if ("bt".equals(mode)) {
            link = BtLink.INSTANCE;
        } else if (IrLink.selected != null) {
            link = new IrLink(this, IrLink.selected);
        } else {
            finish();
            return;
        }
        if (b != null) tab = b.getInt("tab");
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putInt("tab", tab);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (link == null) return;
        if (prefs.getBoolean("awake", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (link == WifiLink.INSTANCE) {
            WifiLink.INSTANCE.listener = this::render;
            WifiLink.INSTANCE.reconnect();
        }
        if (link == BtLink.INSTANCE) BtLink.INSTANCE.listener = this::render;
        render();
    }

    @Override
    protected void onPause() {
        if (link == WifiLink.INSTANCE) WifiLink.INSTANCE.listener = null;
        if (link == BtLink.INSTANCE) BtLink.INSTANCE.listener = null;
        super.onPause();
    }

    private void render() {
        LinearLayout screen = Ui.column(this);
        screen.setBackgroundColor(Ui.BG);
        screen.setFitsSystemWindows(true);
        ScrollView sv = new ScrollView(this);
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 14));
        sv.addView(body);
        screen.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bar = new LinearLayout(this);
        for (int i = 0; i < TABS.length; i++) {
            final int t = i;
            Button btn = Ui.button(this, TABS[i], i == tab ? Ui.ACCENT : Ui.KEY, () -> { tab = t; render(); });
            btn.setTextSize(13);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 5), Ui.dp(this, 3), Ui.dp(this, 5));
            bar.addView(btn, lp);
        }
        screen.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        setContentView(screen);

        Ui.text(body, link.title(), 18);
        if (tab == 0) remote(body);
        else if (tab == 1) control(body);
        else if (tab == 2) mirroring(body);
        else settings(body);
    }

    private Button key(String label, Key k) { return key(label, k, Ui.KEY); }

    private Button key(String label, Key k, int color) {
        Button b = Ui.button(this, label, color, () -> link.send(k));
        if (!link.has(k)) b.setAlpha(0.35f);
        return b;
    }

    private View gap() {
        View v = new View(this);
        v.setMinimumHeight(Ui.dp(this, 14));
        return v;
    }

    private void remote(LinearLayout body) {
        Ui.row(body, key("\u23FB", Key.POWER, Ui.RED), key("Guide", Key.GUIDE),
                key("Source", Key.SOURCE), key("Home", Key.HOME));
        body.addView(gap());
        Ui.row(body, key("Tools", Key.TOOLS), key("\u25B2", Key.UP), key("Info", Key.INFO));
        Ui.row(body, key("\u25C0", Key.LEFT), key("OK", Key.OK, Ui.ACCENT), key("\u25B6", Key.RIGHT));
        Ui.row(body, key("Back", Key.BACK), key("\u25BC", Key.DOWN), key("Exit", Key.EXIT));
        body.addView(gap());
        Ui.row(body, key("Vol +", Key.VOL_UP), key("Menu", Key.MENU), key("CH +", Key.CH_UP));
        Ui.row(body, key("Vol \u2212", Key.VOL_DOWN), key("Mute", Key.MUTE), key("CH \u2212", Key.CH_DOWN));
    }

    private void control(LinearLayout body) {
        Ui.row(body, key("1", Key.D1), key("2\nABC", Key.D2), key("3\nDEF", Key.D3));
        Ui.row(body, key("4\nGHI", Key.D4), key("5\nJKL", Key.D5), key("6\nMNO", Key.D6));
        Ui.row(body, key("7\nPQRS", Key.D7), key("8\nTUV", Key.D8), key("9\nWXYZ", Key.D9));
        Ui.row(body, key("TTX", Key.TTX), key("0", Key.D0), key("Pre-CH", Key.PRE_CH));
        body.addView(gap());
        Ui.row(body, key("\u23EA", Key.REWIND), key("\u25A0", Key.STOP),
                key("\u25B6", Key.PLAY), key("\u23E9", Key.FORWARD));
        Ui.row(body, key("A", Key.RED, Ui.RED), key("B", Key.YELLOW, Ui.YELLOW),
                key("C", Key.GREEN, Ui.GREEN), key("D", Key.BLUE, Ui.BLUE));
        if (link == WifiLink.INSTANCE) {
            EditText input = new EditText(this);
            input.setHint("TV par likhne ke liye");
            input.setSingleLine(true);
            input.setTextColor(0xFFFFFFFF);
            input.setHintTextColor(0xFF888888);
            body.addView(input);
            Ui.add(body, Ui.button(this, "Bhejein", Ui.ACCENT,
                    () -> WifiLink.INSTANCE.sendText(input.getText().toString())));
        }
        if (link instanceof IrLink) {
            Ui.text(body, "Is remote ke saare button", 15);
            JSONArray keys = IrLink.selected.optJSONArray("keys");
            ConsumerIrManager ir = (ConsumerIrManager) getSystemService(CONSUMER_IR_SERVICE);
            for (int i = 0; i < keys.length(); i += 3) {
                Button[] line = new Button[3];
                for (int j = 0; j < 3 && i + j < keys.length(); j++) {
                    JSONArray k = keys.optJSONArray(i + j);
                    line[j] = Ui.button(this, k.optString(0), Ui.KEY, () -> IrLink.transmit(this, ir, k));
                }
                Ui.row(body, line);
            }
        }
    }

    private void mirroring(LinearLayout body) {
        Ui.text(body, "Phone ki screen TV par dikhane ke liye phone ki Cast setting khulegi. "
                + "Phone aur TV ek hi Wi-Fi par rakhein.", 16);
        Ui.add(body, Ui.button(this, "Screen Mirroring shuru karein", Ui.ACCENT, () -> {
            try {
                startActivity(new Intent(Settings.ACTION_CAST_SETTINGS));
            } catch (ActivityNotFoundException | SecurityException e) {
                try {
                    startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
                    Ui.toast(this, "Yahan Cast / Wireless display dhoondein");
                } catch (ActivityNotFoundException e2) {
                    Ui.toast(this, "Is phone mein Cast setting nahi mili");
                }
            }
        }));
    }

    private void toggle(LinearLayout body, String label, String pref, boolean def) {
        boolean on = prefs.getBoolean(pref, def);
        Ui.add(body, Ui.button(this, label + ": " + (on ? "ON" : "OFF"), on ? Ui.ACCENT : Ui.KEY, () -> {
            prefs.edit().putBoolean(pref, !on).apply();
            if (pref.equals("awake") && on) getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            if (pref.equals("awake") && !on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            render();
        }));
    }

    private void settings(LinearLayout body) {
        toggle(body, "Button vibration", "vibrate", true);
        toggle(body, "Screen on rakhein", "awake", false);
        Ui.add(body, Ui.button(this, "Android TV dhoondein (Wi-Fi)", Ui.KEY,
                () -> startActivity(new Intent(this, TvSearchActivity.class))));
        Ui.add(body, Ui.button(this, "Bluetooth se jodein", Ui.KEY,
                () -> startActivity(new Intent(this, BtActivity.class))));
        Ui.add(body, Ui.button(this, "Home / brand badlein", Ui.KEY, () -> startActivity(
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))));
    }
}
