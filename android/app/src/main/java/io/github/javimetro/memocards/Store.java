package io.github.javimetro.memocards;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** The one copy of the cards on this phone, for both the app and the widget. Changes wait here until GitHub has them. */
final class Store {
    static final String REPO = "Javimetro/memo-cards-data";
    static String file = "https://api.github.com/repos/" + REPO + "/contents/cards.json";
    static final class Refused extends IOException { final int code; Refused(int code) { super("GitHub " + code); this.code = code; } }

    private static Store one;
    static synchronized Store get(Context c) { if (one == null) one = new Store(c.getApplicationContext()); return one; }

    private final Context app;
    private final SharedPreferences prefs;
    private final Object net = new Object();
    final ExecutorService work = Executors.newSingleThreadExecutor();
    Runnable listener;   // the open app page
    private JSONObject base, all;
    private JSONArray ops;
    private String status = "";

    private Store(Context c) {
        app = c; prefs = c.getSharedPreferences("memo", Context.MODE_PRIVATE);
        try { base = new JSONObject(prefs.getString("base", "")); if (!Rules.good(base)) base = null; } catch (JSONException e) { base = null; }
        try { ops = new JSONArray(prefs.getString("ops", "[]")); } catch (JSONException e) { ops = new JSONArray(); }
        mix();
    }
    private void mix() { try { all = base == null ? null : Rules.lay(base, ops); } catch (JSONException e) { all = base; } }

    synchronized boolean ready() { return all != null; }
    synchronized JSONObject cards() { return copy("cards"); }
    synchronized JSONObject decks() { return copy("decks"); }
    private JSONObject copy(String part) { try { return all == null ? new JSONObject() : new JSONObject(all.getJSONObject(part).toString()); } catch (JSONException e) { return new JSONObject(); } }
    synchronized String json() { return all == null ? "null" : all.toString(); }
    synchronized int waiting() { return ops.length(); }
    synchronized String status() { return status; }
    synchronized boolean keyProblem() { return "Key problem".equals(status); }
    private void status(String s) { synchronized (this) { status = s; } }

    /** v null deletes. */
    void write(String part, String id, JSONObject v) {
        synchronized (this) {
            JSONArray next = new JSONArray();
            try {
                for (int i = 0; i < ops.length(); i++) { JSONObject o = ops.getJSONObject(i); if (!o.getString("c").equals(part) || !o.getString("id").equals(id)) next.put(o); }
                next.put(new JSONObject().put("c", part).put("id", id).put("v", v == null ? JSONObject.NULL : v).put("n", UUID.randomUUID().toString()));
            } catch (JSONException e) { throw new IllegalStateException(e); }
            ops = next; prefs.edit().putString("ops", ops.toString()).commit(); mix();
            status = "Saving…";
        }
        changed(); SyncJob.soon(app);
    }

    void changed() { MemoWidget.refresh(app); Runnable l = listener; if (l != null) l.run(); }

    /** Reads what is new, then sends what waits. True if it should be tried again later. */
    boolean sync() {
        synchronized (net) {
            String key = key();
            if (key == null) return false;
            boolean again = false;
            try {
                for (int turn = 0; ; turn++) {
                    try { round(key); break; }
                    catch (Refused e) { if ((e.code == 409 || e.code == 422) && turn < 3) continue; throw e; }   // changed elsewhere meanwhile: read it again
                }
                status(waiting() > 0 ? "Saving…" : "Saved");
            } catch (Refused e) {
                boolean bad = e.code == 401 || e.code == 403 || e.code == 404;
                status(bad ? "Key problem" : waiting() > 0 ? "Changes waiting" : "Can't reach GitHub"); again = !bad;
            } catch (IOException | JSONException e) { status(waiting() > 0 ? "Changes waiting" : "Offline"); again = true; }
            changed();
            return again;
        }
    }
    void round(String key) throws IOException, JSONException {
        JSONObject r = call(key, "GET", null), file = new JSONObject(new String(Base64.decode(r.getString("content"), Base64.DEFAULT), StandardCharsets.UTF_8));
        if (!Rules.good(file)) throw new JSONException("shape");
        JSONArray sent; JSONObject next = null;
        synchronized (this) {
            keep(file, ops); sent = new JSONArray(ops.toString());
            if (sent.length() > 0) next = Rules.lay(file, sent);
        }
        if (next == null) return;
        call(key, "PUT", new JSONObject().put("message", message(file, sent)).put("sha", r.getString("sha"))
            .put("content", Base64.encodeToString(Rules.text(next).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP)));
        synchronized (this) {
            Set<String> done = new HashSet<>(); JSONArray rest = new JSONArray();
            for (int i = 0; i < sent.length(); i++) done.add(sent.getJSONObject(i).getString("n"));
            for (int i = 0; i < ops.length(); i++) if (!done.contains(ops.getJSONObject(i).getString("n"))) rest.put(ops.getJSONObject(i));
            keep(next, rest);
        }
    }
    private void keep(JSONObject b, JSONArray o) { base = b; ops = o; prefs.edit().putString("base", b.toString()).putString("ops", o.toString()).commit(); mix(); }
    private static String message(JSONObject file, JSONArray sent) throws JSONException {
        JSONObject o = sent.getJSONObject(0), v = o.optJSONObject("v");
        if (sent.length() == 1 && o.getString("c").equals("cards") && v != null && !file.getJSONObject("cards").has(o.getString("id"))) return "Add card: " + v.optString("es") + " = " + v.optString("en");
        return "Update cards (" + sent.length() + (sent.length() == 1 ? " change)" : " changes)");
    }
    private static JSONObject call(String key, String method, JSONObject body) throws IOException, JSONException {
        HttpURLConnection h = (HttpURLConnection) new URL(file).openConnection();
        try {
            h.setRequestMethod(method); h.setConnectTimeout(15000); h.setReadTimeout(20000); h.setUseCaches(false);
            h.setRequestProperty("Authorization", "Bearer " + key); h.setRequestProperty("Accept", "application/vnd.github+json");
            h.setRequestProperty("X-GitHub-Api-Version", "2022-11-28"); h.setRequestProperty("User-Agent", "memo-cards");
            if (body != null) { h.setDoOutput(true); h.setRequestProperty("Content-Type", "application/json"); try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes(StandardCharsets.UTF_8)); } }
            int code = h.getResponseCode();
            if (code < 200 || code > 299) throw new Refused(code);
            ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] part = new byte[8192];
            try (InputStream in = h.getInputStream()) { for (int n; (n = in.read(part)) > 0; ) b.write(part, 0, n); }
            return new JSONObject(b.toString("UTF-8"));
        } finally { h.disconnect(); }
    }

    /** Tries a new key, and keeps it only if it opens the cards. The answer is 0, or GitHub's code, or -1 with no connection. */
    int connect(String key) {
        synchronized (net) {
            try {
                if (!key.matches("[A-Za-z0-9_]+")) return 401;
                round(key); saveKey(key); status("Saved"); changed(); SyncJob.regular(app); return 0;
            } catch (Refused e) { return e.code; } catch (IOException | JSONException e) { return -1; } catch (Exception e) { return -2; }
        }
    }
    void disconnect() {
        synchronized (net) { synchronized (this) {
            SharedPreferences.Editor e = prefs.edit().remove("key"); status = "";
            if (ops.length() == 0) { base = null; e.remove("base"); }
            e.commit(); mix();
        } }
        MemoWidget.refresh(app);
    }
    boolean connected() { return prefs.contains("key"); }

    // GitHub's key is encrypted with a key that never leaves the phone's own secure storage.
    private static SecretKey lock() throws Exception {
        KeyStore k = KeyStore.getInstance("AndroidKeyStore"); k.load(null);
        if (k.containsAlias("memo")) return (SecretKey) k.getKey("memo", null);
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder("memo", KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    private void saveKey(String key) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE, lock());
        prefs.edit().putString("key", Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + " " + Base64.encodeToString(c.doFinal(key.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP)).commit();
    }
    private String key() {
        String s = prefs.getString("key", null);
        if (s == null) return null;
        try {
            String[] p = s.split(" "); Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, lock(), new GCMParameterSpec(128, Base64.decode(p[0], Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(p[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (Exception e) { status("Key problem"); return null; }
    }
}
