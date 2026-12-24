package io.github.javimetro.memocards;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import org.json.*;
import java.util.*;

/** The widget always shows a word. Its place in the queue is its own; the cards and the progress are the app's. */
public class MemoWidget extends AppWidgetProvider {
    private static final int[] STEPS = {R.id.s1, R.id.s2, R.id.s3, R.id.s4, R.id.s5};
    private static final String SHOW = "show", GRADE = "grade", UNDO = "undo", MORE = "more", NEXT = "next", TICK = "tick";

    private static SharedPreferences state(Context c) { return c.getSharedPreferences("widget", Context.MODE_PRIVATE); }
    static long midnight() { Calendar d = Calendar.getInstance(); d.set(Calendar.HOUR_OF_DAY, 0); d.set(Calendar.MINUTE, 0); d.set(Calendar.SECOND, 0); d.set(Calendar.MILLISECOND, 0); return d.getTimeInMillis(); }

    /** What the widget shows now. */
    static final class Look { String id; JSONObject card; boolean open, done, peek; Rules.Queue q; }
    static Look look(Context c, long now) {
        SharedPreferences s = state(c); JSONObject cards = Store.get(c).cards(); Look v = new Look();
        long mid = midnight(), at = s.getLong("at", 0);
        v.q = Rules.queue(cards, now, mid, s.getLong("day", 0) == mid ? s.getInt("extra", 0) : 0);
        String open = s.getString("open", null);
        v.open = open != null && cards.has(open) && now - at < Rules.HOUR;
        v.peek = v.open && s.getBoolean("peek", false);   // an old word, only to practice: looking at it changes no progress
        v.done = v.q.ids.isEmpty();
        List<String> pool = v.q.ids;
        if (v.done) {   // the hardest words, but not the one that was answered a moment ago
            pool = new ArrayList<>(v.q.later); String last = null;
            try { last = new JSONObject(s.getString("undo", "{}")).optString("id"); } catch (JSONException e) { /* none */ }
            if (pool.size() > 1) pool.remove(last);
            pool = pool.subList(0, Math.min(12, pool.size()));
        }
        if (v.open) v.id = open;
        else if (!pool.isEmpty()) v.id = pool.get((int) (((at == 0 ? 0 : Math.max(0, (now - at) / Rules.HOUR)) + (v.done ? s.getInt("skip", 0) : 0)) % pool.size()));   // another word each hour
        v.card = v.id == null ? null : cards.optJSONObject(v.id);
        return v;
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { refresh(c); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle b) { refresh(c); }

    @Override public void onReceive(Context c, Intent i) {
        String act = i.getAction() == null ? "" : i.getAction(); Store store = Store.get(c); SharedPreferences s = state(c); long now = System.currentTimeMillis();
        Uri u = i.getData(); String id = u == null ? null : u.getQueryParameter("id"); JSONObject cards, card;
        switch (act) {
            case SHOW: s.edit().putString("open", id).putBoolean("peek", !look(c, now).q.ids.contains(id)).putLong("at", now).commit(); refresh(c); break;
            case NEXT: s.edit().remove("open").putInt("skip", (s.getInt("skip", 0) + 1) % 5040).putLong("at", now).commit(); refresh(c); break;
            case GRADE: {
                // A second tap on an old picture of the widget must not grade the card twice.
                card = store.cards().optJSONObject(id); if (card == null || !id.equals(s.getString("open", null)) || s.getBoolean("peek", false)) { refresh(c); break; }
                try {
                    JSONObject next = Rules.graded(card, Double.parseDouble(u.getQueryParameter("g")), now);
                    s.edit().remove("open").putLong("at", now).putString("undo", new JSONObject().put("id", id).put("card", card).put("last", now).toString()).commit();
                    store.write("cards", id, next);
                } catch (JSONException e) { refresh(c); }
                break;
            }
            case UNDO: {
                try {
                    JSONObject o = new JSONObject(s.getString("undo", "")); id = o.getString("id"); card = store.cards().optJSONObject(id);
                    s.edit().remove("undo").commit();
                    if (card == null || card.optLong("last") != o.getLong("last")) { refresh(c); break; }   // reviewed again or deleted since then
                    JSONObject old = o.getJSONObject("card");
                    for (String k : new String[]{"first", "last", "due", "days", "ease"}) { if (old.has(k)) card.put(k, old.get(k)); else card.remove(k); }   // only the progress: a new text stays
                    s.edit().putString("open", id).putBoolean("peek", false).putLong("at", now).commit(); store.write("cards", id, card);
                } catch (JSONException e) { refresh(c); }
                break;
            }
            case MORE: {   // 5 more new words, or with none left the 5 hardest again
                cards = store.cards(); Look v = look(c, now); long mid = midnight();
                SharedPreferences.Editor e = s.edit().remove("undo").remove("open").putLong("at", now);
                if (v.q.fresh > 0) { e.putLong("day", mid).putInt("extra", Math.max(0, v.q.started - Rules.NEW_PER_DAY) + 5).commit(); refresh(c); }
                else { e.commit(); try { for (String k : v.q.later.subList(0, Math.min(5, v.q.later.size()))) store.write("cards", k, cards.getJSONObject(k).put("due", now)); } catch (JSONException x) { refresh(c); } }
                break;
            }
            case TICK: refresh(c); break;
            default: super.onReceive(c, i);
        }
    }

    private static PendingIntent tap(Context c, String act, String id, String g) {
        Uri.Builder u = new Uri.Builder().scheme("memo").authority(act); if (id != null) u.appendQueryParameter("id", id); if (g != null) u.appendQueryParameter("g", g);
        return PendingIntent.getBroadcast(c, 0, new Intent(c, MemoWidget.class).setAction(act).setData(u.build()).addFlags(Intent.FLAG_RECEIVER_FOREGROUND), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
    private static PendingIntent page(Context c, Class<?> to, String hash) {
        return PendingIntent.getActivity(c, 0, new Intent(c, to).setData(Uri.parse("memo://open#" + hash)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static PendingIntent hear(Context c, String id) {
        return PendingIntent.getActivity(c, 0, new Intent(c, SpeakActivity.class).setData(new Uri.Builder().scheme("memo").authority("hear").appendQueryParameter("id", id).build()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c); int[] ids = m.getAppWidgetIds(new ComponentName(c, MemoWidget.class));
        if (ids.length == 0) return;
        long now = System.currentTimeMillis(); Look v = look(c, now);
        for (int id : ids) m.updateAppWidget(id, views(c, v, m.getAppWidgetOptions(id)));
        // Be there when the next card is due, or for the next word of the hour.
        long at = state(c).getLong("at", now), turn = at + ((now - at) / Rules.HOUR + 1) * Rules.HOUR, when = Math.max(now + 60000, Math.min(turn, v.q.next));
        c.getSystemService(AlarmManager.class).set(AlarmManager.RTC, when + 1000, tap(c, TICK, null, null));
    }
    static RemoteViews views(Context c, Look v, Bundle o) {
        if (Build.VERSION.SDK_INT >= 31) {
            Map<SizeF, RemoteViews> all = new HashMap<>();
            for (float w : new float[]{100, 220}) for (float h : new float[]{80, 150, 185}) all.put(new SizeF(w, h), draw(c, v, w, h));
            return new RemoteViews(all);
        }
        return draw(c, v, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 140), o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 140));
    }
    static RemoteViews draw(Context c, Look v, float w, float h) {
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget); Store store = Store.get(c);
        boolean told = v.card != null && v.open, wide = w >= 220; int left = v.q.ids.size();
        show(r, R.id.head, h >= (told ? 185 : 150)); show(r, R.id.word, !told || h >= 150); show(r, R.id.english, told); show(r, R.id.closed, !v.open); show(r, R.id.open, v.open && !v.peek); show(r, R.id.peek, v.peek); show(r, R.id.ends, h >= 185); show(r, R.id.meter, !told && v.card != null && h >= 150);
        r.setOnClickPendingIntent(R.id.add, page(c, store.ready() ? AddActivity.class : MainActivity.class, "add"));
        if (v.card == null) {
            r.setTextViewText(R.id.left, "Memo Cards"); show(r, R.id.undo, false);
            r.setTextViewText(R.id.word, store.ready() ? "No cards yet" : "Connect your cards"); r.setTextViewText(R.id.show, "Open");
            PendingIntent go = page(c, MainActivity.class, "review"); r.setOnClickPendingIntent(R.id.show, go); r.setOnClickPendingIntent(R.id.word, go);
            return r;
        }
        r.setTextViewText(R.id.left, store.keyProblem() ? "Key problem" : v.done ? "All done" : left + " to go");
        show(r, R.id.undo, state(c).contains("undo")); r.setOnClickPendingIntent(R.id.undo, tap(c, UNDO, null, null));
        r.setTextViewText(R.id.word, v.card.optString("es")); r.setOnClickPendingIntent(R.id.word, page(c, MainActivity.class, "card-" + v.id));
        r.setProgressBar(R.id.meter, 100, Rules.known(v.card), false);
        r.setTextViewText(R.id.mean, (h < 150 ? v.card.optString("es").split(" / ")[0] + " → " : "") + v.card.optString("en"));   // too low for 2 lines
        r.setOnClickPendingIntent(R.id.english, hear(c, v.id));
        r.setTextViewText(R.id.show, wide ? "Show English" : "Show"); r.setOnClickPendingIntent(R.id.show, tap(c, SHOW, v.id, null));
        r.setOnClickPendingIntent(R.id.next, tap(c, NEXT, null, null)); r.setTextViewText(R.id.more, wide ? "5 more words" : "5 more"); r.setOnClickPendingIntent(R.id.more, tap(c, MORE, null, null));
        for (int i = 0; i < STEPS.length; i++) {
            double g = i / (STEPS.length - 1d); String back = Rules.brief(Rules.plan(v.card, g).back);
            r.setTextViewText(STEPS[i], back); r.setContentDescription(STEPS[i], (i == 0 ? "Hard, " : i == STEPS.length - 1 ? "Easy, " : "") + "back in " + back);
            r.setOnClickPendingIntent(STEPS[i], tap(c, GRADE, v.id, "" + g));
        }
        return r;
    }
    private static void show(RemoteViews r, int id, boolean yes) { r.setViewVisibility(id, yes ? View.VISIBLE : View.GONE); }
}
