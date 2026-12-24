package io.github.javimetro.memocards;

import android.content.Context;
import android.media.*;
import android.os.*;
import android.speech.tts.*;
import android.widget.Toast;
import java.util.*;

/** The phone's own voice, in American English if it has one. Use it from the main thread. Each way to fail has its own message. */
final class Voice {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static TextToSpeech tts;
    private static boolean ready;
    private static String next, now;
    private static Runnable after;

    static void say(Context c, String text, Runnable done) {
        Context app = c.getApplicationContext();
        next = text.replaceAll("\\s*/\\s*", ", ").replace("…", "");
        if (after != null && after != done) after.run();
        after = done;
        if (app.getSystemService(AudioManager.class).getStreamVolume(AudioManager.STREAM_MUSIC) == 0) { fail(app, "Your media volume is off. Turn it up to hear the word.", false); return; }
        MAIN.removeCallbacksAndMessages(null);
        MAIN.postDelayed(() -> fail(app, "The phone's voice doesn't answer. Try again.", true), 8000);
        if (tts != null) { if (ready) speak(app); return; }
        tts = new TextToSpeech(app, code -> new Handler(Looper.getMainLooper()).post(() -> { if (code == TextToSpeech.SUCCESS) { ready = true; speak(app); } else fail(app, "Your phone has no voice for reading text. Install Speech Services by Google.", true); }));
    }
    private static void speak(Context app) {
        if (tts == null) return;
        boolean ok = false;
        for (Locale l : new Locale[]{Locale.US, Locale.UK, Locale.ENGLISH}) if (tts.setLanguage(l) >= 0) { ok = true; break; }
        if (!ok) { fail(app, "Your phone has no English voice. Add one in Settings, under Text-to-speech.", true); return; }
        tts.setSpeechRate(.85f);
        tts.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        String id = now = UUID.randomUUID().toString(); Handler h = new Handler(Looper.getMainLooper());
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            private void on(String i, Runnable r) { h.post(() -> { if (i.equals(now)) r.run(); }); }
            @Override public void onStart(String i) { on(i, () -> MAIN.removeCallbacksAndMessages(null)); }
            @Override public void onDone(String i) { on(i, Voice::end); }
            @Override public void onError(String i) { onError(i, 0); }
            @Override public void onError(String i, int code) { on(i, () -> fail(app, "The voice stopped with error " + code + ".", true)); }
        });
        if (tts.speak(next, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) fail(app, "The phone's voice didn't start. Try again.", true);
    }
    private static void end() { MAIN.removeCallbacksAndMessages(null); Runnable a = after; after = null; if (a != null) a.run(); }
    private static void fail(Context app, String why, boolean restart) {
        Toast.makeText(app, why, Toast.LENGTH_LONG).show();
        if (restart) { if (tts != null) tts.shutdown(); tts = null; ready = false; now = null; }
        end();
    }
}
