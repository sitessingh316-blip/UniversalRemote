package com.sahil.sabremote;

import android.content.Context;
import android.hardware.ConsumerIrManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

final class IrLink implements Link {
    /** MainActivity yahan chuna hua remote rakhta hai. */
    static JSONObject selected;

    private final Context context;
    private final ConsumerIrManager ir;
    private final Map<String, JSONArray> byName = new HashMap<>();
    private final JSONObject remote;

    IrLink(Context context, JSONObject remote) {
        this.context = context;
        this.remote = remote;
        ir = (ConsumerIrManager) context.getSystemService(Context.CONSUMER_IR_SERVICE);
        JSONArray keys = remote.optJSONArray("keys");
        for (int i = 0; i < keys.length(); i++) {
            JSONArray key = keys.optJSONArray(i);
            String n = key.optString(0).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9+\\-]", "");
            if (!byName.containsKey(n)) byName.put(n, key);
        }
    }

    public String title() { return remote.optString("brand") + " - " + remote.optString("model"); }

    private JSONArray find(Key k) {
        for (String n : k.names) if (byName.containsKey(n)) return byName.get(n);
        return null;
    }

    public boolean has(Key k) { return find(k) != null; }

    public void send(Key k) {
        JSONArray key = find(k);
        if (key == null) Ui.toast(context, "This remote does not have this button");
        else transmit(context, ir, key);
    }

    static void transmit(Context c, ConsumerIrManager ir, JSONArray key) {
        if (ir == null || !ir.hasIrEmitter()) {
            Ui.toast(c, "No IR blaster found on this phone");
            return;
        }
        try {
            JSONArray p = key.getJSONArray(2);
            int[] pattern = new int[p.length()];
            for (int i = 0; i < pattern.length; i++) pattern[i] = p.getInt(i);
            ir.transmit(key.getInt(1), pattern);
        } catch (Exception e) {
            Ui.toast(c, "Signal not sent: " + e.getMessage());
        }
    }
}
