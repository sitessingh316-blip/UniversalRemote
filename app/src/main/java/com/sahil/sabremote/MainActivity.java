package com.sahil.sabremote;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.hardware.ConsumerIrManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class MainActivity extends Activity {
    private static final int HOME = 0, BRANDS = 1, REMOTE = 2, SCAN = 3, COOLIX = 4;

    private ConsumerIrManager ir;
    private SharedPreferences prefs;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private int screen = HOME;
    private String type = "tv";
    private JSONArray remotes;

    // auto search
    private final List<Integer> scanList = new ArrayList<>();
    private int scanPos;
    private boolean scanning;
    private TextView scanText;

    // full AC control
    private int temp = 24, mode = 0, fan = 0;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ir = (ConsumerIrManager) getSystemService(Context.CONSUMER_IR_SERVICE);
        prefs = getSharedPreferences("sabremote", MODE_PRIVATE);
        showHome();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            if (android.os.Build.VERSION.SDK_INT >= 28) BtLink.INSTANCE.stop();
            WifiLink.INSTANCE.disconnect();
        }
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        scanning = false;
        handler.removeCallbacksAndMessages(null);
    }

    @Override
    public void onBackPressed() {
        scanning = false;
        handler.removeCallbacksAndMessages(null);
        if (screen == HOME) super.onBackPressed();
        else if (screen == BRANDS) showHome();
        else showBrands();
    }

    // ---------- IR ----------
    private void send(int freq, int[] pattern) {
        if (ir == null || !ir.hasIrEmitter()) {
            toast("Is phone mein IR blaster nahi mila");
            return;
        }
        try {
            ir.transmit(freq, pattern);
        } catch (Exception e) {
            toast("Signal nahi gaya: " + e.getMessage());
        }
    }

    private void sendKey(JSONArray key) {
        try {
            JSONArray p = key.getJSONArray(2);
            int[] pattern = new int[p.length()];
            for (int i = 0; i < pattern.length; i++) pattern[i] = p.getInt(i);
            send(key.getInt(1), pattern);
        } catch (JSONException e) {
            toast("Code kharab hai");
        }
    }

    // ---------- data ----------
    private void load(String t) {
        type = t;
        try (InputStream in = getAssets().open(t + ".json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            remotes = new JSONArray(out.toString("UTF-8"));
        } catch (IOException | JSONException e) {
            remotes = new JSONArray();
            toast("Codes load nahi hue");
        }
    }

    private String label(int i) {
        JSONObject r = remotes.optJSONObject(i);
        return r.optString("brand") + " - " + r.optString("model");
    }

    // ---------- UI helpers ----------
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    private void page(String title) {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.rgb(16, 18, 24));
        sv.setFitsSystemWindows(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(18), dp(14), dp(30));
        sv.addView(root);
        setContentView(sv);
        text(title, 24);
    }

    private TextView text(String s, int size) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(8), 0, dp(8));
        root.addView(t);
        return t;
    }

    private Button button(String s, int color, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(16);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(16));
        b.setBackground(g);
        b.setMinHeight(dp(56));
        b.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            click.onClick(v);
        });
        return b;
    }

    private void full(Button b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(4), dp(5), dp(4), dp(5));
        root.addView(b, lp);
    }

    private void row(List<Button> buttons, int columns) {
        for (int i = 0; i < buttons.size(); i += columns) {
            LinearLayout line = new LinearLayout(this);
            for (int j = 0; j < columns; j++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
                lp.setMargins(dp(4), dp(4), dp(4), dp(4));
                if (i + j < buttons.size()) line.addView(buttons.get(i + j), lp);
                else line.addView(new View(this), lp);
            }
            root.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private static final int GREY = 0xFF2A2F3D, BLUE = 0xFF2563EB, RED = 0xFFDC2626, GREEN = 0xFF16A34A;

    // ---------- screens ----------
    private void showHome() {
        screen = HOME;
        page("Sab Remote");
        String[][] items = {{"tv", "TV Remote"}, {"dth", "DTH / Set-top Box"}, {"ac", "AC Remote"}};
        for (String[] it : items) {
            Button b = button(it[1], BLUE, v -> { load(it[0]); showBrands(); });
            b.setMinHeight(dp(110));
            b.setTextSize(22);
            full(b);
        }
        Button wifi = button("Android TV (Wi-Fi)", GREEN,
                v -> startActivity(new android.content.Intent(this, TvSearchActivity.class)));
        wifi.setMinHeight(dp(110));
        wifi.setTextSize(22);
        full(wifi);
        Button bt = button("Smart TV (Bluetooth)", GREEN,
                v -> startActivity(new android.content.Intent(this, BtActivity.class)));
        bt.setMinHeight(dp(110));
        bt.setTextSize(22);
        full(bt);
        if (ir == null || !ir.hasIrEmitter()) text("Is phone mein IR blaster detect nahi hua", 14);
    }

    private void showBrands() {
        screen = BRANDS;
        page(type.equals("tv") ? "TV" : type.equals("dth") ? "DTH" : "AC");
        full(button("Auto Search (brand pata nahi)", GREEN, v -> startScan()));
        if (type.equals("ac")) full(button("Temperature wala AC remote (Coolix/Midea)", BLUE, v -> showCoolix()));
        String last = prefs.getString("last_" + type, null);

        EditText search = new EditText(this);
        search.setHint("Brand search karein");
        search.setSingleLine(true);
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(Color.GRAY);
        root.addView(search);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        root.addView(list);

        Map<String, List<Integer>> brands = new LinkedHashMap<>();
        for (int i = 0; i < remotes.length(); i++) {
            if (label(i).equals(last)) {
                final int idx = i;
                root.addView(button("Pichla: " + last, RED, v -> showRemote(idx)), 2);
            }
            String brand = remotes.optJSONObject(i).optString("brand");
            brands.computeIfAbsent(brand, k -> new ArrayList<>()).add(i);
        }

        Runnable fill = () -> {
            list.removeAllViews();
            String q = search.getText().toString().toLowerCase(Locale.ROOT).trim();
            for (Map.Entry<String, List<Integer>> e : brands.entrySet()) {
                if (!e.getKey().toLowerCase(Locale.ROOT).contains(q)) continue;
                List<Integer> ids = e.getValue();
                list.addView(button(e.getKey() + "  (" + ids.size() + ")", GREY, v -> {
                    if (ids.size() == 1) showRemote(ids.get(0));
                    else pickModel(e.getKey(), ids);
                }));
            }
        };
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { fill.run(); }
            public void afterTextChanged(Editable s) {}
        });
        fill.run();
    }

    private void pickModel(String brand, List<Integer> ids) {
        screen = REMOTE;
        page(brand);
        text("Ek ek model try karein", 14);
        for (int i : ids) full(button(remotes.optJSONObject(i).optString("model"), GREY, v -> showRemote(i)));
    }

    private void showRemote(int index) {
        if (!type.equals("ac")) {
            prefs.edit().putString("last_" + type, label(index)).apply();
            IrLink.selected = remotes.optJSONObject(index);
            startActivity(new android.content.Intent(this, RemoteActivity.class).putExtra("mode", "ir"));
            return;
        }
        screen = REMOTE;
        page(label(index));
        prefs.edit().putString("last_" + type, label(index)).apply();
        JSONArray keys = remotes.optJSONObject(index).optJSONArray("keys");
        List<Button> grid = new ArrayList<>();
        for (int i = 0; i < keys.length(); i++) {
            JSONArray key = keys.optJSONArray(i);
            String name = key.optString(0);
            String n = name.toLowerCase(Locale.ROOT);
            int color = n.startsWith("power") || n.startsWith("off") ? RED : GREY;
            grid.add(button(name, color, v -> sendKey(key)));
        }
        row(grid, 3);
    }

    // ---------- auto search ----------
    private JSONArray powerKey(int index) {
        JSONArray keys = remotes.optJSONObject(index).optJSONArray("keys");
        // AC: "Off" sabse bharosemand test hai
        String[] wanted = type.equals("ac") ? new String[]{"off", "power", "power off", "power on", "on"}
                                            : new String[]{"power", "power off", "off", "power on"};
        for (String w : wanted)
            for (int i = 0; i < keys.length(); i++)
                if (keys.optJSONArray(i).optString(0).equalsIgnoreCase(w)) return keys.optJSONArray(i);
        return null;
    }

    private void startScan() {
        screen = SCAN;
        page("Auto Search");
        text(type.equals("ac") ? "Pehle AC chalu karein. Phone AC ki taraf rakhein. AC band hote hi STOP dabayein."
                : "Phone device ki taraf rakhein. TV/box band ya chalu hote hi STOP dabayein.", 15);
        scanList.clear();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < remotes.length(); i++) {
            JSONArray k = powerKey(i);
            if (k != null && seen.add(String.valueOf(k.opt(2)))) scanList.add(i);
        }
        scanPos = -1;
        scanText = text("0 / " + scanList.size(), 20);
        Button stop = button("STOP - device ne react kiya", RED, v -> pauseScan());
        stop.setMinHeight(dp(120));
        full(stop);
        List<Button> nav = new ArrayList<>();
        nav.add(button("Pichla code", GREY, v -> { pauseScan(); step(-1); }));
        nav.add(button("Agla code", GREY, v -> { pauseScan(); step(1); }));
        row(nav, 2);
        full(button("Auto shuru / jaari rakhein", BLUE, v -> {
            handler.removeCallbacksAndMessages(null);
            scanning = true;
            tick();
        }));
        full(button("Yahi sahi hai - remote kholo", GREEN, v -> {
            if (scanPos < 0) return;
            pauseScan();
            showRemote(scanList.get(scanPos));
        }));
    }

    private void pauseScan() {
        scanning = false;
        handler.removeCallbacksAndMessages(null);
    }

    private void step(int d) {
        int next = scanPos + d;
        if (next < 0 || next >= scanList.size()) return;
        scanPos = next;
        int index = scanList.get(scanPos);
        scanText.setText((scanPos + 1) + " / " + scanList.size() + "\n" + label(index));
        sendKey(powerKey(index));
    }

    private void tick() {
        if (!scanning) return;
        if (scanPos >= scanList.size() - 1) {
            scanning = false;
            toast("Saare code try ho gaye");
            return;
        }
        step(1);
        handler.postDelayed(this::tick, 1800);
    }

    // ---------- Coolix AC (temperature control) ----------
    private static final int[] TEMP_BITS = {0, 1, 3, 2, 6, 7, 5, 4, 12, 13, 9, 8, 10, 11}; // 17..30 C
    private static final String[] MODES = {"Cool", "Dry", "Fan", "Heat"};
    private static final String[] FANS = {"Auto", "Low", "Med", "High"};
    private static final int[] FAN_BITS = {0xBF, 0x9F, 0x5F, 0x3F};

    private void sendCoolix(int code) {
        List<Integer> p = new ArrayList<>();
        for (int repeat = 0; repeat < 2; repeat++) {
            p.add(4692);
            p.add(4416);
            for (int shift = 16; shift >= 0; shift -= 8) {
                int b = (code >> shift) & 0xFF;
                for (int value : new int[]{b, b ^ 0xFF})
                    for (int bit = 7; bit >= 0; bit--) {
                        p.add(552);
                        p.add(((value >> bit) & 1) == 1 ? 1656 : 552);
                    }
            }
            p.add(552);
            if (repeat == 0) p.add(5244);
        }
        int[] a = new int[p.size()];
        for (int i = 0; i < a.length; i++) a[i] = p.get(i);
        send(38000, a);
    }

    private void sendState() {
        int fanByte = mode == 1 ? 0x1F : FAN_BITS[fan];
        int tempBits = mode == 2 ? 0xE : TEMP_BITS[temp - 17];
        int modeBits = mode == 0 ? 0 : mode == 3 ? 3 : 1;
        sendCoolix((0xB2 << 16) | (fanByte << 8) | (tempBits << 4) | (modeBits << 2));
    }

    private void showCoolix() {
        screen = COOLIX;
        page("AC (Coolix/Midea)");
        TextView t = text("", 40);
        Runnable refresh = () -> t.setText(temp + "\u00B0C\n" + MODES[mode] + " | Fan " + FANS[fan]);
        refresh.run();
        List<Button> a = new ArrayList<>();
        a.add(button("ON", GREEN, v -> sendState()));
        a.add(button("OFF", RED, v -> sendCoolix(0xB27BE0)));
        row(a, 2);
        List<Button> b = new ArrayList<>();
        b.add(button("Temp -", GREY, v -> { if (temp > 17) temp--; refresh.run(); sendState(); }));
        b.add(button("Temp +", GREY, v -> { if (temp < 30) temp++; refresh.run(); sendState(); }));
        b.add(button("Mode", BLUE, v -> { mode = (mode + 1) % 4; refresh.run(); sendState(); }));
        b.add(button("Fan", BLUE, v -> { fan = (fan + 1) % 4; refresh.run(); sendState(); }));
        b.add(button("Swing", GREY, v -> sendCoolix(0xB26BE0)));
        row(b, 2);
    }
}
