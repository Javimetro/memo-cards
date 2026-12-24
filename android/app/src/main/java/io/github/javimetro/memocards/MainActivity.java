package io.github.javimetro.memocards;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import org.json.*;
import java.io.*;
import java.util.*;

/** The same page as the website, from inside the app. It reads and writes the phone's own store, through MemoApp in app.js. */
public class MainActivity extends Activity {
    private static final String HOME = "https://memo-cards.invalid/";   // never on the network: each request is answered from the app's files
    private WebView web; private boolean loaded;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this); web.setBackgroundColor(getColor(R.color.ground)); web.getSettings().setJavaScriptEnabled(true); web.getSettings().setAllowFileAccess(false); web.getSettings().setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "MemoApp");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                String path = r.getUrl().getPath(), f = path == null || path.equals("/") ? "index.html" : path.substring(1);
                if (r.getUrl().toString().startsWith(HOME)) try { return new WebResourceResponse(f.endsWith(".html") ? "text/html" : f.endsWith(".js") ? "text/javascript" : "font/woff2", f.endsWith(".woff2") ? null : "utf-8", getAssets().open(f)); } catch (IOException e) { /* not in the app */ }
                return new WebResourceResponse("text/plain", "utf-8", 404, "Not found", null, new ByteArrayInputStream(new byte[0]));
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (r.getUrl().toString().startsWith(HOME)) return false;
                if ("https".equals(r.getUrl().getScheme())) try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (ActivityNotFoundException e) { /* no browser */ }
                return true;
            }
            @Override public void onPageFinished(WebView v, String u) { loaded = true; }
        });
        setContentView(web);
        if (Build.VERSION.SDK_INT >= 35) web.setOnApplyWindowInsetsListener((v, i) -> { android.graphics.Insets n = i.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime() | WindowInsets.Type.displayCutout()); ((ViewGroup.MarginLayoutParams) v.getLayoutParams()).setMargins(n.left, n.top, n.right, n.bottom); v.requestLayout(); return WindowInsets.CONSUMED; });
        web.loadUrl(HOME + "#" + hash(getIntent()));
    }
    private static String hash(Intent i) { String h = i.getData() == null ? null : i.getData().getFragment(); return h != null && h.matches("[a-z0-9-]{1,60}") ? h : "review"; }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); if (i.getData() != null) js("location.hash = '#x'; location.hash = '#" + hash(i) + "'"); }
    @Override protected void onStart() { super.onStart(); Store s = Store.get(this); s.listener = () -> runOnUiThread(this::push); push(); if (s.connected()) s.work.execute(s::sync); }
    @Override protected void onStop() { super.onStop(); Store.get(this).listener = null; }
    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
    private void js(String code) { if (loaded && !isDestroyed()) web.evaluateJavascript(code, null); }
    private void push() { js("window.memoPush && memoPush()"); }

    /** What app.js can ask for. The GitHub key goes in, and never comes out. */
    private final class Bridge {
        private final Store s = Store.get(MainActivity.this);
        @JavascriptInterface public boolean connected() { return s.connected(); }
        @JavascriptInterface public String data() { return s.json(); }
        @JavascriptInterface public String status() { return s.status(); }
        @JavascriptInterface public int waiting() { return s.waiting(); }
        @JavascriptInterface public void write(String part, String id, String v) throws JSONException { if (part.equals("cards") || part.equals("decks")) s.write(part, id, v == null || v.isEmpty() ? null : new JSONObject(v)); }
        @JavascriptInterface public void connect(String key) { s.work.execute(() -> { int code = s.connect(key); runOnUiThread(() -> js("memoConnected(" + code + ")")); }); }
        @JavascriptInterface public void disconnect() { s.disconnect(); }
        @JavascriptInterface public void speak(String text) { runOnUiThread(() -> Voice.say(MainActivity.this, text, null)); }
        @JavascriptInterface public void share(String text) { runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Save a copy for Anki"))); }
    }
}
