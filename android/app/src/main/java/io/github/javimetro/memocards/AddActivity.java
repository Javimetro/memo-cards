package io.github.javimetro.memocards;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import org.json.*;
import java.util.*;

/** The small window that + opens on top of the Home screen. */
public class AddActivity extends Activity {
    private EditText es, en, note; private Spinner deck; private final List<String> decks = new ArrayList<>();
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(20), dp(18), dp(20), dp(18));
        TextView title = new TextView(this); title.setText("New card"); title.setTextSize(22); title.setTextColor(getColor(R.color.ink)); title.setTypeface(null, android.graphics.Typeface.BOLD); box.addView(title);
        es = field(box, "Spanish", 120, "es", EditorInfo.IME_ACTION_NEXT); en = field(box, "English", 120, "en", EditorInfo.IME_ACTION_DONE); note = field(box, "Example or note (optional)", 300, "en", EditorInfo.IME_ACTION_DONE);
        for (EditText e : new EditText[]{en, note}) e.setOnEditorActionListener((v, a, k) -> { if (a != EditorInfo.IME_ACTION_DONE) return false; save(); return true; });
        JSONObject all = Store.get(this).decks(); for (Iterator<String> i = all.keys(); i.hasNext(); ) decks.add(i.next());
        decks.sort(Comparator.comparingLong(i -> all.optJSONObject(i).optLong("at")));
        List<String> names = new ArrayList<>(); for (String i : decks) names.add(all.optJSONObject(i).optString("name"));
        if (decks.isEmpty()) { decks.add(null); names.add("My words"); }
        deck = new Spinner(this); ArrayAdapter<String> a = new ArrayAdapter<>(this, R.layout.deck, names); deck.setAdapter(a); deck.setContentDescription("Deck");
        deck.setSelection(Math.max(0, decks.indexOf(getSharedPreferences("widget", MODE_PRIVATE).getString("deck", null))));
        add(box, deck, dp(48));
        Button ok = new Button(this); ok.setText("Add card"); ok.setAllCaps(false); ok.setTextSize(16); ok.setTextColor(getColor(R.color.on_accent)); ok.setBackgroundResource(R.drawable.pill); ok.setStateListAnimator(null); ok.setOnClickListener(v -> save());
        add(box, ok, dp(48));
        ScrollView s = new ScrollView(this); s.addView(box); setContentView(s); es.requestFocus();
    }
    private void add(LinearLayout box, View v, int high) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, high); p.topMargin = dp(12); box.addView(v, p); }
    private EditText field(LinearLayout box, String hint, int max, String lang, int ime) {
        EditText e = new EditText(this); e.setHint(hint); e.setTextSize(17); e.setTextColor(getColor(R.color.ink)); e.setHintTextColor(getColor(R.color.soft)); e.setBackgroundResource(R.drawable.field);
        e.setSingleLine(true); e.setInputType(InputType.TYPE_CLASS_TEXT); e.setImeOptions(ime); e.setImeHintLocales(new android.os.LocaleList(Locale.forLanguageTag(lang)));
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)}); add(box, e, ViewGroup.LayoutParams.WRAP_CONTENT); return e;
    }
    private void save() {
        String a = es.getText().toString().trim(), b = en.getText().toString().trim(), n = note.getText().toString().trim(); Store s = Store.get(this);
        if (a.isEmpty()) { es.requestFocus(); return; }
        if (b.isEmpty()) { en.requestFocus(); return; }
        JSONObject cards = s.cards();
        for (Iterator<String> i = cards.keys(); i.hasNext(); ) { JSONObject c = cards.optJSONObject(i.next()); if (Rules.fold(c.optString("es")).equals(Rules.fold(a)) && Rules.fold(c.optString("en")).equals(Rules.fold(b))) { Toast.makeText(this, "You already have this card.", Toast.LENGTH_SHORT).show(); return; } }
        try {
            long now = System.currentTimeMillis(); String d = decks.get(deck.getSelectedItemPosition());
            if (d == null) { d = Rules.newId("my words", now); s.write("decks", d, new JSONObject().put("name", "My words").put("at", now)); }
            JSONObject c = new JSONObject().put("es", a).put("en", b); if (!n.isEmpty()) c.put("note", n);
            s.write("cards", Rules.newId(b, now), c.put("deck", d).put("by", "me").put("at", now));
            getSharedPreferences("widget", MODE_PRIVATE).edit().putString("deck", d).apply();
            Toast.makeText(this, "Added: " + a + " = " + b, Toast.LENGTH_SHORT).show(); finish();
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }
}
