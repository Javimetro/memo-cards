package io.github.javimetro.memocards;

import static org.junit.Assert.*;
import android.content.Context;
import okhttp3.mockwebserver.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Saving, against a pretend GitHub. */
@RunWith(RobolectricTestRunner.class)
public class SyncTest {
    private MockWebServer web; private String file = "{\"decks\":{\"d\":{\"name\":\"D\",\"at\":1}},\"cards\":{\"a\":{\"es\":\"año\",\"en\":\"year\",\"deck\":\"d\",\"at\":1}}}"; private int sha = 1, fail; private final List<String> said = new ArrayList<>(); private Runnable during; private Store s;
    @Before public void start() throws Exception {
        web = new MockWebServer();
        web.setDispatcher(new Dispatcher() { @Override public MockResponse dispatch(RecordedRequest x) {
            String in = x.getBody().readUtf8(), out = "{}"; int code = 200;
            try {
                if (!"Bearer k".equals(x.getHeader("Authorization"))) code = 401;
                else if (fail != 0) code = fail;
                else if (x.getMethod().equals("GET")) out = new JSONObject().put("sha", "" + sha).put("content", Base64.getMimeEncoder().encodeToString(file.getBytes(StandardCharsets.UTF_8))).toString();
                else {
                    JSONObject j = new JSONObject(in); if (during != null) { Runnable r = during; during = null; r.run(); }
                    if (!j.getString("sha").equals("" + sha)) code = 409; else { file = new String(Base64.getDecoder().decode(j.getString("content")), StandardCharsets.UTF_8); sha++; said.add(j.getString("message")); }
                }
            } catch (JSONException e) { code = 500; }
            return new MockResponse().setResponseCode(code).setBody(out);
        } });
        web.start(); Store.file = "http://127.0.0.1:" + web.getPort() + "/cards.json";
        Context c = RuntimeEnvironment.getApplication(); c.getSharedPreferences("memo", 0).edit().clear().commit();
        java.lang.reflect.Field f = Store.class.getDeclaredField("one"); f.setAccessible(true); f.set(null, null); s = Store.get(c);
    }
    @After public void stop() throws Exception { web.shutdown(); }
    private JSONObject card(String es, String en) throws JSONException { return new JSONObject().put("es", es).put("en", en).put("deck", "d"); }

    @Test public void readsAndSends() throws Exception {
        s.round("k"); assertEquals("año", s.cards().getJSONObject("a").getString("es")); assertTrue(said.isEmpty());
        s.write("cards", "b", card("niño", "child")); s.round("k");
        assertEquals("[Add card: niño = child]", said.toString()); assertEquals("niño", new JSONObject(file).getJSONObject("cards").getJSONObject("b").getString("es")); assertEquals(0, s.waiting());
        s.write("cards", "b", null); s.round("k"); assertFalse(new JSONObject(file).getJSONObject("cards").has("b")); assertEquals("Update cards (1 change)", said.get(1));
    }
    @Test public void keepsBothSides() throws Exception {
        s.round("k"); s.write("cards", "b", card("dos", "two"));
        during = () -> { file = file.replace("\"cards\":{", "\"cards\":{\"z\":{\"es\":\"otro\",\"en\":\"other\",\"deck\":\"d\"},"); sha++; };   // Claude adds a card at the same moment
        try { s.round("k"); fail("no conflict"); } catch (Store.Refused e) { assertEquals(409, e.code); }
        assertEquals(1, s.waiting()); s.round("k"); JSONObject c = new JSONObject(file).getJSONObject("cards"); assertTrue(c.has("a") && c.has("b") && c.has("z")); assertTrue(s.cards().has("z"));
    }
    @Test public void aChangeWhileSendingWaits() throws Exception {
        s.round("k"); s.write("cards", "b", card("dos", "two"));
        during = () -> { try { s.write("cards", "b", card("dos", "TWO")); } catch (JSONException e) { throw new RuntimeException(e); } };
        s.round("k"); assertEquals(1, s.waiting()); assertEquals("TWO", s.cards().getJSONObject("b").getString("en")); s.round("k"); assertTrue(file.contains("TWO")); assertEquals(0, s.waiting());
    }
    @Test public void nothingIsLostWithoutGitHub() throws Exception {
        s.round("k"); s.write("cards", "b", card("dos", "two")); fail = 503;
        try { s.round("k"); fail("no error"); } catch (Store.Refused e) { assertEquals(503, e.code); }
        assertTrue(s.cards().has("b")); assertEquals(1, s.waiting()); fail = 0; s.round("k"); assertTrue(file.contains("two"));
    }
}
