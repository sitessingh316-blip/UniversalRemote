package com.sahil.sabremote;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.io.IOException;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.Principal;
import java.security.PrivateKey;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.security.interfaces.RSAPublicKey;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.KeyManager;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509ExtendedKeyManager;
import javax.net.ssl.X509TrustManager;

/**
 * Android TV / Google TV remote protocol v2 (pairing port 6467, remote port 6466).
 * Protocol: github.com/tronikos/androidtvremote2
 */
final class WifiLink implements Link {
    static final WifiLink INSTANCE = new WifiLink();
    private static final String ALIAS = "sabremote_tv";
    private static final int FEATURES = 1 | 2 | 4 | 32 | 64 | 512;

    interface Result { void done(String error); }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService writer = Executors.newSingleThreadExecutor();
    private Context app;
    private volatile SSLSocket socket;
    private volatile boolean ready;
    private volatile long imeCounter, fieldCounter;
    private String name = "Android TV";
    Runnable listener;

    void init(Context c) { app = c.getApplicationContext(); }

    boolean connected() { return ready; }

    private void changed() {
        main.post(() -> { if (listener != null) listener.run(); });
    }

    // ---------- certificate ----------
    private static KeyStore keyStore() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias(ALIAS)) {
            KeyPairGenerator g = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore");
            g.initialize(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN
                    | KeyProperties.PURPOSE_VERIFY | KeyProperties.PURPOSE_DECRYPT | KeyProperties.PURPOSE_ENCRYPT)
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_NONE, KeyProperties.DIGEST_SHA256,
                            KeyProperties.DIGEST_SHA384, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1,
                            KeyProperties.SIGNATURE_PADDING_RSA_PSS)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE,
                            KeyProperties.ENCRYPTION_PADDING_RSA_PKCS1)
                    .setRandomizedEncryptionRequired(false)
                    .build());
            g.generateKeyPair();
        }
        return ks;
    }

    /** pinned == null sirf pairing ke waqt, jab code se TV verify hota hai. */
    private static SSLSocket open(String host, int port, final String pinned) throws Exception {
        final KeyStore ks = keyStore();
        final PrivateKey key = (PrivateKey) ks.getKey(ALIAS, null);
        final X509Certificate cert = (X509Certificate) ks.getCertificate(ALIAS);
        KeyManager km = new X509ExtendedKeyManager() {
            public String[] getClientAliases(String t, Principal[] i) { return new String[]{ALIAS}; }
            public String chooseClientAlias(String[] t, Principal[] i, Socket s) { return ALIAS; }
            public String[] getServerAliases(String t, Principal[] i) { return null; }
            public String chooseServerAlias(String t, Principal[] i, Socket s) { return null; }
            public X509Certificate[] getCertificateChain(String a) { return new X509Certificate[]{cert}; }
            public PrivateKey getPrivateKey(String a) { return key; }
        };
        // TV ka certificate self-signed hota hai, isliye pairing wale certificate se milate hain
        X509TrustManager tm = new X509TrustManager() {
            public void checkClientTrusted(X509Certificate[] c, String a) throws CertificateException {
                throw new CertificateException();
            }
            public void checkServerTrusted(X509Certificate[] c, String a) throws CertificateException {
                try {
                    if (pinned != null && !pinned.equals(fingerprint(c[0])))
                        throw new CertificateException("TV badal gaya, dobara pair karein");
                } catch (CertificateException e) {
                    throw e;
                } catch (Exception e) {
                    throw new CertificateException(e);
                }
            }
            public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
        SSLContext ctx = SSLContext.getInstance("TLS");
        ctx.init(new KeyManager[]{km}, new TrustManager[]{tm}, null);
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(host, port), 5000);
        SSLSocket s = (SSLSocket) ctx.getSocketFactory().createSocket(raw, host, port, true);
        s.setSoTimeout(20000);
        s.startHandshake();
        return s;
    }

    private static String fingerprint(X509Certificate c) throws Exception {
        return Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(c.getEncoded()), Base64.NO_WRAP);
    }

    private static byte[] unsigned(BigInteger n) {
        byte[] b = n.toByteArray();
        return b.length > 1 && b[0] == 0 ? Arrays.copyOfRange(b, 1, b.length) : b;
    }

    // ---------- pairing ----------
    interface CodePrompt { void ask(java.util.function.Consumer<String> answer); }

    private static Proto outer() { return new Proto().num(1, 2).num(2, 200); }

    private static Map<Integer, Object> expect(SSLSocket s, int field) throws IOException {
        Map<Integer, Object> m = Proto.parse(Proto.readFrame(s.getInputStream()));
        if (!Long.valueOf(200).equals(m.get(2)) || !m.containsKey(field))
            throw new IOException("TV ne pairing mana kar di (" + m.get(2) + ")");
        return m;
    }

    /** Apne thread par chalta hai; CodePrompt UI par code poochta hai. */
    void pair(String host, CodePrompt prompt, Result result) {
        new Thread(() -> {
            String error = null;
            try (SSLSocket s = open(host, 6467, null)) {
                outer().msg(10, new Proto().str(1, "atvremote").str(2, "Sab Remote")).send(s.getOutputStream());
                expect(s, 11);
                Proto hex = new Proto().num(1, 3).num(2, 6);
                outer().msg(20, new Proto().msg(1, hex).num(3, 1)).send(s.getOutputStream());
                expect(s, 20);
                outer().msg(30, new Proto().msg(1, hex).num(2, 1)).send(s.getOutputStream());
                expect(s, 31);

                java.util.concurrent.SynchronousQueue<String> box = new java.util.concurrent.SynchronousQueue<>();
                main.post(() -> prompt.ask(code -> new Thread(() -> {
                    try { box.offer(code, 5, java.util.concurrent.TimeUnit.SECONDS); }
                    catch (InterruptedException ignored) { }
                }).start()));
                String code = box.poll(90, java.util.concurrent.TimeUnit.SECONDS);
                if (code == null || code.isEmpty()) throw new IOException("Code nahi daala gaya");
                code = code.trim();
                if (!code.matches("[0-9a-fA-F]{6}")) throw new IOException("Code 6 akshar ka hota hai");

                X509Certificate server = (X509Certificate) s.getSession().getPeerCertificates()[0];
                RSAPublicKey mine = (RSAPublicKey) keyStore().getCertificate(ALIAS).getPublicKey();
                RSAPublicKey theirs = (RSAPublicKey) server.getPublicKey();
                MessageDigest h = MessageDigest.getInstance("SHA-256");
                h.update(unsigned(mine.getModulus()));
                h.update(unsigned(mine.getPublicExponent()));
                h.update(unsigned(theirs.getModulus()));
                h.update(unsigned(theirs.getPublicExponent()));
                h.update(new byte[]{(byte) Integer.parseInt(code.substring(2, 4), 16),
                        (byte) Integer.parseInt(code.substring(4, 6), 16)});
                byte[] secret = h.digest();
                if ((secret[0] & 0xFF) != Integer.parseInt(code.substring(0, 2), 16))
                    throw new IOException("Code galat hai");
                outer().msg(40, new Proto().bytes(1, secret)).send(s.getOutputStream());
                expect(s, 41);
                app.getSharedPreferences("sabremote", 0).edit()
                        .putString("cert_" + host, fingerprint(server)).apply();
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            final String err = error;
            main.post(() -> result.done(err));
        }).start();
    }

    // ---------- remote ----------
    boolean isPaired(String host) {
        return app.getSharedPreferences("sabremote", 0).contains("cert_" + host);
    }

    void connect(String host, String tvName, Result result) {
        disconnect();
        name = tvName;
        new Thread(() -> {
            SSLSocket s = null;
            boolean reported = false;
            try {
                String pin = app.getSharedPreferences("sabremote", 0).getString("cert_" + host, null);
                if (pin == null) throw new IOException("Pehle pair karein");
                s = open(host, 6466, pin);
                socket = s;
                while (socket == s) {
                    Map<Integer, Object> m = Proto.parse(Proto.readFrame(s.getInputStream()));
                    if (m.containsKey(1)) {           // configure
                        write(new Proto().msg(1, new Proto().num(1, FEATURES).msg(2,
                                new Proto().num(3, 1).str(4, "1").str(5, "atvremote").str(6, "1.0.0"))));
                    } else if (m.containsKey(2)) {    // set active
                        write(new Proto().msg(2, new Proto().num(1, FEATURES)));
                    } else if (m.containsKey(8)) {    // ping
                        Object v = Proto.parse((byte[]) m.get(8)).get(1);
                        write(new Proto().msg(9, new Proto().num(1, v == null ? 0 : (Long) v)));
                    } else if (m.containsKey(40) && !reported) {   // start
                        reported = true;
                        ready = true;
                        app.getSharedPreferences("sabremote", 0).edit()
                                .putString("tv_host", host).putString("tv_name", tvName).apply();
                        main.post(() -> result.done(null));
                        changed();
                    } else if (m.containsKey(20)) {   // text box info
                        Map<Integer, Object> ime = Proto.parse((byte[]) m.get(20));
                        if (ime.containsKey(1))
                            imeCounter = number(Proto.parse((byte[]) ime.get(1)).get(1), imeCounter);
                        if (ime.containsKey(2))
                            fieldCounter = number(Proto.parse((byte[]) ime.get(2)).get(1), fieldCounter);
                    } else if (m.containsKey(22)) {
                        Map<Integer, Object> show = Proto.parse((byte[]) m.get(22));
                        if (show.containsKey(2))
                            fieldCounter = number(Proto.parse((byte[]) show.get(2)).get(1), fieldCounter);
                    }
                }
            } catch (Exception e) {
                if (!reported) {
                    String err = e.getMessage() == null ? e.toString() : e.getMessage();
                    main.post(() -> result.done(err));
                }
            } finally {
                if (s != null) {
                    try { s.close(); } catch (IOException ignored) { }
                    if (socket == s) {
                        socket = null;
                        ready = false;
                        changed();
                    }
                }
            }
        }).start();
    }

    private static long number(Object o, long fallback) { return o instanceof Long ? (Long) o : fallback; }

    /** Pichle wale TV se dobara judta hai. */
    void reconnect() {
        if (ready || socket != null) return;
        String host = app.getSharedPreferences("sabremote", 0).getString("tv_host", null);
        if (host != null)
            connect(host, app.getSharedPreferences("sabremote", 0).getString("tv_name", "Android TV"),
                    err -> { if (err != null) Ui.toast(app, "TV connect nahi hua: " + err); });
    }

    void disconnect() {
        final SSLSocket s = socket;
        socket = null;
        ready = false;
        if (s != null) writer.execute(() -> {
            try { s.close(); } catch (IOException ignored) { }
        });
    }

    private void write(Proto p) {
        final SSLSocket s = socket;
        if (s == null) return;
        writer.execute(() -> {
            try { p.send(s.getOutputStream()); }
            catch (IOException e) {
                try { s.close(); } catch (IOException ignored) { }
            }
        });
    }

    public String title() { return ready ? name : "Android TV (connect nahi)"; }

    public boolean has(Key k) { return true; }

    public void send(Key k) {
        if (!ready) {
            Ui.toast(app, "TV se jud raha hai...");
            reconnect();
            return;
        }
        write(new Proto().msg(10, new Proto().num(1, k.android).num(2, 3)));
    }

    void sendText(String text) {
        if (!ready) { Ui.toast(app, "Pehle TV connect karein"); return; }
        if (text.isEmpty()) return;
        Proto object = new Proto().num(1, text.length()).num(2, text.length()).str(3, text);
        write(new Proto().msg(21, new Proto().num(1, imeCounter).num(2, fieldCounter)
                .msg(3, new Proto().num(1, 1).msg(2, object))));
    }
}
