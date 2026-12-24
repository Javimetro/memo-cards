package io.github.javimetro.memocards;

import org.json.*;
import java.text.Normalizer;
import java.util.*;

/** When a card comes back, and which card is next. The same rules as plan() and queue() in app.js: change both together. */
final class Rules {
    static final long HOUR = 3600000L, DAY = 86400000L;
    static final int NEW_PER_DAY = 10;

    static final class Plan { double back, ease, days, wait; }

    /** g: from 0 (hardest) to 1 (easiest). */
    static Plan plan(JSONObject c, double g, long now) {
        // Rated before it is due: only the time since the last answer counts, and easy never brings it back sooner than its old gap.
        double old = c.optDouble("days", 0); boolean early = c.optLong("due", 0) > now;
        double days = early ? Math.min(old, Math.max(0, now - c.optLong("last", 0)) / (double) DAY) : old, ease = c.optDouble("ease", 2.5), least = 1 / 144d;
        double mid = Math.min(300, days < 1 ? 1 : Math.max(days + 1, days * 1.4)), most = Math.min(365, Math.max(7, Math.max(days * ease * 1.3, early ? old : 0)));
        double t = g < .5 ? least * Math.pow(mid / least, g * 2) : mid * Math.pow(most / mid, g * 2 - 1);
        Plan p = new Plan();
        p.back = t < .95 ? t : Math.round(t);
        p.ease = Math.round(100 * Math.min(3, Math.max(1.3, ease + (early ? Math.min(0, g - .5) : g - .5) * .35))) / 100d;
        p.days = Math.round(100 * (g < .5 ? Math.max(p.back, old * (.3 + .8 * g)) : p.back)) / 100d;
        p.wait = p.back < 1 ? p.back * DAY : p.back * DAY - 4 * HOUR;
        return p;
    }

    static JSONObject graded(JSONObject c, double g, long now) throws JSONException {
        Plan p = plan(c, g, now);
        JSONObject n = new JSONObject(c.toString());
        if (!n.has("first")) n.put("first", now);
        return n.put("last", now).put("due", Math.round(now + p.wait)).put("days", p.days).put("ease", p.ease);
    }

    /** Short enough for one step of the widget's bar. */
    static String brief(double d) {
        double h = d * 24;
        return h < .95 ? Math.max(1, Math.round(h * 6)) * 10 + "m" : d < .95 ? Math.round(h) + "h" : d < 60 ? Math.round(d) + "d" : d < 345 ? Math.round(d / 30) + "mo" : "1y";
    }

    static final class Queue { List<String> ids = new ArrayList<>(), later = new ArrayList<>(); int fresh, started; long next = Long.MAX_VALUE; }

    static Queue queue(JSONObject cards, long now, long midnight, int extra) {
        Queue q = new Queue();
        List<String> due = new ArrayList<>(), fresh = new ArrayList<>();
        for (Iterator<String> it = cards.keys(); it.hasNext(); ) {
            String id = it.next(); JSONObject c = cards.optJSONObject(id);
            if (c == null) continue;
            long first = c.optLong("first", 0);
            if (first >= midnight && first > 0) q.started++;
            if (first == 0) fresh.add(id);
            else if (c.optLong("due") <= now) due.add(id);
            else { q.later.add(id); q.next = Math.min(q.next, c.optLong("due")); }
        }
        due.sort(Comparator.comparingDouble((String i) -> cards.optJSONObject(i).optDouble("days", 0)).thenComparing(i -> i));
        fresh.sort(Comparator.comparingLong((String i) -> -cards.optJSONObject(i).optLong("at")).thenComparing(i -> i));
        q.later.sort(Comparator.comparingLong((String i) -> cards.optJSONObject(i).optLong("last")).thenComparing(i -> i));   // to practice: the one not seen for longest first
        q.fresh = fresh.size();
        q.ids.addAll(due);
        q.ids.addAll(fresh.subList(0, Math.min(fresh.size(), Math.max(0, NEW_PER_DAY + extra - q.started))));
        return q;
    }

    /** 0: a new word. 100: it comes back after about 2 months. */
    static int known(JSONObject c) { return c.optLong("first", 0) == 0 ? 0 : (int) Math.round(100 * Math.min(1, .08 + Math.log(1 + c.optDouble("days", 0)) / Math.log(2) / 6)); }

    static String fold(String s) { return Normalizer.normalize(s == null ? "" : s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("[\\u0300-\\u036f]", "").trim(); }

    static String newId(String text, long now) {
        String s = fold(text).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", ""), t = Long.toString(now, 36);
        if (s.length() > 24) s = s.substring(0, 24);
        return (s.isEmpty() ? "x" : s) + "-" + t.substring(Math.max(0, t.length() - 6));
    }

    /** The waiting changes on top of the file. */
    static JSONObject lay(JSONObject base, JSONArray ops) throws JSONException {
        JSONObject out = new JSONObject(base.toString());
        for (int i = 0; i < ops.length(); i++) {
            JSONObject o = ops.getJSONObject(i), part = out.getJSONObject(o.getString("c"));
            if (o.isNull("v")) part.remove(o.getString("id")); else part.put(o.getString("id"), new JSONObject(o.getJSONObject("v").toString()));
        }
        return out;
    }

    /** cards.json as the web page writes it: one card per line. */
    static String text(JSONObject d) throws JSONException {
        return "{\n  \"decks\": {\n" + part(d.getJSONObject("decks")) + "\n  },\n  \"cards\": {\n" + part(d.getJSONObject("cards")) + "\n  }\n}\n";
    }
    private static String part(JSONObject o) throws JSONException {
        StringBuilder b = new StringBuilder();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            if (b.length() > 0) b.append(",\n");
            b.append("    ").append(JSONObject.quote(k)).append(": ").append(o.getJSONObject(k));
        }
        return b.toString().replace("\\/", "/");   // org.json escapes each slash, the web page doesn't
    }

    static boolean good(JSONObject d) { return d.optJSONObject("cards") != null && d.optJSONObject("decks") != null; }
}
