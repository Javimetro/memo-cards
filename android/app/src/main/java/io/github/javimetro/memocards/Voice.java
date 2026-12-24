package io.github.javimetro.memocards;

import android.content.Context;
import android.os.*;
import android.speech.tts.*;
import android.widget.Toast;
import java.util.*;

/** The phone's own voice, in British English if it has one. Use it from the main thread. */
final class Voice {
    private static TextToSpeech tts;
    private static boolean ready;
    private static String next;
    private static Runnable after;

    static void say(Context c, String text, Runnable done) {
        Context app = c.getApplicationContext();
        if (after != null) after.run();
        next = text.replaceAll("\\s*/\\s*", ", ").replace("…", ""); after = done;
        if (tts != null) { if (ready) speak(app); return; }
        tts = new TextToSpeech(app, code -> new Handler(Looper.getMainLooper()).post(() -> { if (code == TextToSpeech.SUCCESS) { ready = true; speak(app); } else fail(app); }));
    }
    private static void speak(Context app) {
        if (tts.setLanguage(Locale.UK) < 0 && tts.setLanguage(Locale.US) < 0) { fail(app); return; }
        tts.setSpeechRate(.85f);
        Handler main = new Handler(Looper.getMainLooper()); String id = UUID.randomUUID().toString();
        Runnable mine = after;
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String i) {}
            @Override public void onDone(String i) { if (id.equals(i)) main.post(() -> end(mine)); }
            @Override public void onError(String i) { if (id.equals(i)) main.post(() -> end(mine)); }
        });
        if (tts.speak(next, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS) fail(app);
    }
    private static void end(Runnable mine) { if (mine != null && after == mine) { after = null; mine.run(); } }
    private static void fail(Context app) {
        Toast.makeText(app, "The sound didn't play. Check that your phone has an English voice.", Toast.LENGTH_LONG).show();
        if (tts != null) tts.shutdown();
        tts = null; ready = false; Runnable a = after; after = null; if (a != null) a.run();
    }
}
