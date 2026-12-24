package io.github.javimetro.memocards;

import static org.junit.Assert.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.io.*;

@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "w412dp-h900dp-xxhdpi")
public class WidgetTest {
    private Context c; private Store s;
    @Before public void start() throws Exception {
        c = RuntimeEnvironment.getApplication(); java.lang.reflect.Field f = Store.class.getDeclaredField("one"); f.setAccessible(true); f.set(null, null);
        c.getSharedPreferences("widget", 0).edit().clear().commit(); c.getSharedPreferences("memo", 0).edit().clear().commit();
        s = Store.get(c);
        s.write("decks", "d", new JSONObject().put("name", "D").put("at", 1)); assertFalse(s.ready());
        c.getSharedPreferences("memo", 0).edit().putString("ops", "[]").putString("base", "{decks:{d:{name:D,at:1}},cards:{a:{es:'herederos',en:'heirs',deck:d,at:9,note:n},b:{es:'voluntad / testamento / deseo',en:'will',deck:d,at:8}}}").commit();
        f.set(null, null); s = Store.get(c); assertTrue(s.ready());
    }
    private View draw(String name, int w, int h, float size) throws Exception {
        View v = MemoWidget.draw(c, MemoWidget.look(c, System.currentTimeMillis()), w >= 220 ? 220 : 100, h >= 185 ? 185 : h >= 150 ? 150 : 80).apply(c, new FrameLayout(c));
        float d = c.getResources().getDisplayMetrics().density; int W = Math.round(w * d), H = Math.round(h * d);
        for (int i = 0; i < 3; i++) { v.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY)); v.layout(0, 0, W, H); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
        String dir = System.getProperty("shots", "");
        if (!dir.isEmpty()) { Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); v.draw(new Canvas(b)); try (OutputStream o = new FileOutputStream(new File(dir, name + "-" + w + "x" + h + ".png"))) { b.compress(Bitmap.CompressFormat.PNG, 100, o); } }
        return v;
    }
    private String text(View v, int id) { return ((TextView) v.findViewById(id)).getText().toString(); }
    private boolean seen(View v, int id) { View x = v.findViewById(id); while (x != null) { if (x.getVisibility() != View.VISIBLE) return false; if (x == v) return true; x = (View) x.getParent(); } return false; }
    private void send(View v, int id) { assertTrue(v.findViewById(id).performClick()); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); for (Intent i : Shadows.shadowOf((android.app.Application) c).getBroadcastIntents()) if (i.getComponent() != null && i.getComponent().getClassName().endsWith("MemoWidget")) last = i; new MemoWidget().onReceive(c, last); }
    private Intent last;

    @Test public void showGradeUndo() throws Exception {
        View v = draw("closed", 177, 166, 1); assertEquals("herederos", text(v, R.id.word)); assertEquals("2 to go", text(v, R.id.left)); assertFalse(seen(v, R.id.english)); assertFalse(seen(v, R.id.undo));
        send(v, R.id.show); v = draw("open", 177, 166, 1); assertEquals("heirs", text(v, R.id.mean)); assertTrue(seen(v, R.id.english)); assertTrue(seen(v, R.id.s5)); assertFalse(seen(v, R.id.show));
        assertEquals("10m", text(v, R.id.s1)); assertEquals("1d", text(v, R.id.s3)); assertEquals("7d", text(v, R.id.s5));
        long now = System.currentTimeMillis(); send(v, R.id.s5); JSONObject a = s.cards().getJSONObject("a");
        assertEquals(7, a.getDouble("days"), 0); assertTrue(a.getLong("due") > now + 6 * Rules.DAY); assertEquals("n", a.getString("note"));
        new MemoWidget().onReceive(c, last); assertEquals(a.toString(), s.cards().getJSONObject("a").toString());   // a second tap changes nothing
        v = draw("next", 177, 166, 1); assertEquals("voluntad / testamento / deseo", text(v, R.id.word)); assertTrue(seen(v, R.id.undo));
        s.write("cards", "a", s.cards().getJSONObject("a").put("en", "heirs!"));
        send(v, R.id.undo); a = s.cards().getJSONObject("a"); assertFalse(a.has("due")); assertEquals("heirs!", a.getString("en")); assertEquals("herederos", text(draw("undone", 177, 166, 1), R.id.word));
    }
    @Test public void everyWordCanBeRated() throws Exception {
        s.write("cards", "e", new JSONObject().put("es", "tercero").put("en", "third").put("deck", "d").put("at", 1));
        long now = System.currentTimeMillis(); int n = 0;
        for (String i : new String[]{"b", "e", "a"}) s.write("cards", i, Rules.graded(s.cards().getJSONObject(i), 1, now - 5000 + n++ * 1000));
        View v = draw("practice", 180, 211, 1); assertEquals("All done", text(v, R.id.left)); assertEquals("voluntad / testamento / deseo", text(v, R.id.word)); assertFalse(seen(v, R.id.english)); assertFalse(seen(v, R.id.more));
        send(v, R.id.show); v = draw("practiceopen", 180, 211, 1); assertEquals("Practice", text(v, R.id.count)); assertTrue(seen(v, R.id.s1) && seen(v, R.id.s5)); assertEquals("1d", text(v, R.id.s3)); assertEquals("7d", text(v, R.id.s5));
        send(v, R.id.s5); JSONObject b = s.cards().getJSONObject("b"); assertEquals(7, b.getDouble("days"), 0); assertEquals(2.68, b.getDouble("ease"), .001);   // easy again at once: no longer gap
        v = draw("practice2", 180, 211, 1); assertEquals("tercero", text(v, R.id.word)); assertFalse(seen(v, R.id.english)); send(v, R.id.show); send(draw("p", 180, 211, 1), R.id.s1);
        assertTrue(s.cards().getJSONObject("e").getLong("due") < now + Rules.HOUR); assertEquals("herederos", text(draw("practice3", 180, 211, 1), R.id.word));
    }
    @Test public void fiveMoreNewWords() throws Exception {
        for (int i = 0; i < 10; i++) s.write("cards", "s" + i, Rules.graded(new JSONObject().put("es", "x" + i).put("en", "y").put("deck", "d"), 1, System.currentTimeMillis()));
        View v = draw("limit", 180, 211, 1); assertEquals("All done", text(v, R.id.left)); assertTrue(seen(v, R.id.more)); send(v, R.id.more);
        v = draw("limit2", 180, 211, 1); assertEquals("2 to go", text(v, R.id.left)); assertFalse(seen(v, R.id.more));
    }
    /** The whole text can be read, with the larger letters of the user's phone too. */
    @Test public void longTextFits() throws Exception {
        String[][] all = {{"derrotar / quitarle el sentido a algo", "defeat"}, {"poner en marcha / hacer despegar", "get off the ground"}, {"lo que mejor me venga", "whatever works best for me"}, {"voluntad / testamento / deseo", "will"}, {"currárselo más", "put in the extra work"}};
        for (float size : new float[]{1, 1.3f}) for (int[] z : new int[][]{{180, 211}, {177, 166}, {360, 200}}) for (int k = 0; k < all.length; k++) for (boolean open : new boolean[]{false, true}) {
            RuntimeEnvironment.setFontScale(size); s.write("cards", "a", new JSONObject().put("es", all[k][0]).put("en", all[k][1]).put("deck", "d").put("at", 9));
            android.content.SharedPreferences.Editor e = c.getSharedPreferences("widget", 0).edit().clear().putString("undo", "{}"); if (open) e.putString("open", "a").putLong("at", System.currentTimeMillis()); e.commit();
            View v = draw("fit" + k + (open ? "o" : "c") + size, z[0], z[1], size);
            for (int id : open ? new int[]{R.id.word, R.id.mean, R.id.s1, R.id.count} : new int[]{R.id.word, R.id.left}) {
                TextView t = v.findViewById(id); if (!seen(v, id)) continue; String at = size + " " + z[0] + "x" + z[1] + " " + t.getText(); android.text.Layout l = t.getLayout();
                assertTrue("cut: " + at, l.getHeight() <= t.getHeight() + 1); assertEquals("dots: " + at, 0, l.getEllipsisCount(l.getLineCount() - 1)); assertEquals("end: " + at, t.getText().length(), l.getLineEnd(l.getLineCount() - 1));
            }
        }
    }
    /** The Home screen keeps the old picture and only changes it: nothing of the last state may stay. */
    @Test public void redrawnInPlace() throws Exception {
        FrameLayout host = new FrameLayout(c); float d = c.getResources().getDisplayMetrics().density; int w = Math.round(180 * d), h = Math.round(211 * d); View v = null;
        for (int turn = 0; turn < 8; turn++) {
            boolean open = turn % 2 == 1; if (turn == 4) for (String i : new String[]{"a", "b"}) s.write("cards", i, Rules.graded(s.cards().getJSONObject(i), 1, System.currentTimeMillis()));
            android.content.SharedPreferences.Editor e = c.getSharedPreferences("widget", 0).edit().remove("open"); if (open) e.putString("open", "a").putLong("at", System.currentTimeMillis()); e.commit();
            RemoteViews r = MemoWidget.draw(c, MemoWidget.look(c, System.currentTimeMillis()), 100, 185);
            if (v == null) v = r.apply(c, host); else r.reapply(c, v);
            for (int k = 0; k < 2; k++) { v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); }
            assertEquals("turn " + turn, open, seen(v, R.id.english)); assertEquals("turn " + turn, open, seen(v, R.id.s1)); assertEquals("turn " + turn, !open, seen(v, R.id.show));
            if (open) { View bar = (View) v.findViewById(R.id.s1).getParent(); android.graphics.Rect b = new android.graphics.Rect(0, 0, bar.getWidth(), bar.getHeight()); ((ViewGroup) v).offsetDescendantRectToMyCoords(bar, b); assertTrue(turn + " " + b, b.height() > 30 * d && b.bottom <= h); }
        }
    }
    @Test public void sizes() throws Exception {
        for (int[] z : new int[][]{{130, 120}, {177, 215}, {360, 120}, {360, 200}}) { draw("closed", z[0], z[1], 1); c.getSharedPreferences("widget", 0).edit().putString("open", "b").putLong("at", System.currentTimeMillis()).commit(); draw("open", z[0], z[1], 1); c.getSharedPreferences("widget", 0).edit().clear().commit(); }
    }
    @Test @Config(qualifiers = "+night") public void night() throws Exception { draw("night", 177, 166, 1); c.getSharedPreferences("widget", 0).edit().putString("open", "b").putLong("at", System.currentTimeMillis()).commit(); draw("nightopen", 177, 166, 1); }
    @Test public void notConnected() throws Exception { s.disconnect(); View v = draw("connect", 177, 166, 1); assertEquals("Connect your cards", text(v, R.id.word)); assertFalse(seen(v, R.id.meter)); }
    @Test public void soundOpensNothingVisibleAndEnds() throws Exception {
        View v = draw("closed", 177, 166, 1); send(v, R.id.show); v = draw("open", 177, 166, 1); assertTrue(v.findViewById(R.id.english).performClick()); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        java.lang.reflect.Method m = MemoWidget.class.getDeclaredMethod("hear", Context.class, String.class); m.setAccessible(true);
        org.robolectric.shadows.ShadowPendingIntent tap = Shadows.shadowOf((android.app.PendingIntent) m.invoke(null, c, "a")); assertTrue(tap.isActivityIntent() && tap.isImmutable()); Intent i = tap.getSavedIntent();
        Intent began = Shadows.shadowOf((android.app.Application) c).getNextStartedActivity(); assertEquals(SpeakActivity.class.getName(), began.getComponent().getClassName()); assertEquals(i.getData(), began.getData()); assertEquals(SpeakActivity.class.getName(), i.getComponent().getClassName());
        c.getSystemService(android.media.AudioManager.class).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 5, 0);
        org.robolectric.shadows.ShadowTextToSpeech.addLanguageAvailability(java.util.Locale.US); org.robolectric.shadows.ShadowTextToSpeech.addLanguageAvailability(java.util.Locale.UK);
        SpeakActivity a = Robolectric.buildActivity(SpeakActivity.class, i).setup().get(); assertEquals(1, a.getWindow().getAttributes().width);
        java.lang.reflect.Field f = Voice.class.getDeclaredField("tts"); f.setAccessible(true); android.speech.tts.TextToSpeech t = (android.speech.tts.TextToSpeech) f.get(null); org.robolectric.shadows.ShadowTextToSpeech w = Shadows.shadowOf(t);
        if (w.getOnInitListener() != null) w.getOnInitListener().onInit(0); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals("heirs", w.getSpokenTextList().get(0)); assertEquals(java.util.Locale.US, w.getCurrentLanguage()); assertTrue(a.isFinishing());
        c.getSystemService(android.media.AudioManager.class).setStreamVolume(android.media.AudioManager.STREAM_MUSIC, 0, 0);
        a = Robolectric.buildActivity(SpeakActivity.class, i).setup().get(); assertTrue(a.isFinishing()); assertTrue(org.robolectric.shadows.ShadowToast.getTextOfLatestToast().contains("volume"));
    }
    @Test public void everyVisibleButtonDoesSomething() throws Exception {
        int[] all = {R.id.word, R.id.english, R.id.show, R.id.add, R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5, R.id.undo, R.id.more};
        c.getSharedPreferences("widget", 0).edit().putString("undo", "{}").commit();
        for (int turn = 0; turn < 4; turn++) {   // closed, open, all done, all done and open
            if (turn == 1) c.getSharedPreferences("widget", 0).edit().putString("open", "a").putLong("at", System.currentTimeMillis()).commit();
            if (turn == 2) { c.getSharedPreferences("widget", 0).edit().remove("open").commit(); for (String i : new String[]{"a", "b"}) s.write("cards", i, Rules.graded(s.cards().getJSONObject(i), 1, System.currentTimeMillis())); }
            if (turn == 3) c.getSharedPreferences("widget", 0).edit().putString("open", "a").putLong("at", System.currentTimeMillis()).commit();
            for (int[] z : new int[][]{{140, 120}, {177, 166}, {177, 215}, {360, 120}, {360, 200}}) { View v = draw("tap", z[0], z[1], 1); int n = 0; for (int k : all) if (seen(v, k)) { n++; assertTrue(turn + " " + z[0] + "x" + z[1] + " " + c.getResources().getResourceEntryName(k), v.findViewById(k).hasOnClickListeners()); } assertTrue(n >= 3); }
        }
    }
    @Test public void addWindow() throws Exception {
        AddActivity a = Robolectric.buildActivity(AddActivity.class).setup().get(); java.util.ArrayList<View> f = new java.util.ArrayList<>(); a.getWindow().getDecorView().findViewsWithText(f, "Spanish", View.FIND_VIEWS_WITH_TEXT);
        LinearLayout box = (LinearLayout) ((ScrollView) ((ViewGroup) a.findViewById(android.R.id.content)).getChildAt(0)).getChildAt(0);
        ((EditText) box.getChildAt(1)).setText("  casa "); ((EditText) box.getChildAt(2)).setText("house"); box.getChildAt(5).performClick(); assertTrue(a.isFinishing());
        JSONObject all = s.cards(), n = null; for (java.util.Iterator<String> i = all.keys(); i.hasNext(); ) { String k = i.next(); if (k.startsWith("house-")) n = all.getJSONObject(k); }
        assertEquals("casa", n.getString("es")); assertEquals("d", n.getString("deck")); assertEquals("me", n.getString("by")); assertFalse(n.has("due"));
    }
}
