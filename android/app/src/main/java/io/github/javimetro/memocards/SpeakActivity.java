package io.github.javimetro.memocards;

import android.app.Activity;
import android.content.Intent;
import android.os.*;
import android.view.*;
import org.json.JSONObject;

/** Says a card's English word for the widget. It can't be seen: Android may silence an app that has nothing open, so this is open while the word sounds. */
public class SpeakActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable end = this::finish;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow(); w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        w.setGravity(Gravity.TOP | Gravity.START); w.setLayout(1, 1);
        say(getIntent());
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); say(i); }
    private void say(Intent i) {
        String id = i.getData() == null ? null : i.getData().getQueryParameter("id"); JSONObject card = id == null ? null : Store.get(this).cards().optJSONObject(id);
        if (card == null) { finish(); return; }
        main.removeCallbacks(end); main.postDelayed(end, 15000);
        Voice.say(this, card.optString("en"), end);
    }
    @Override public void finish() { main.removeCallbacks(end); super.finish(); overridePendingTransition(0, 0); }
}
