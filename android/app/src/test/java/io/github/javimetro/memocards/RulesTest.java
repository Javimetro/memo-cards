package io.github.javimetro.memocards;

import static org.junit.Assert.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import java.nio.charset.StandardCharsets;

@RunWith(RobolectricTestRunner.class)
public class RulesTest {
    @Test public void samePlanAsTheWebPage() throws Exception {
        JSONArray all = new JSONArray(new String(getClass().getResourceAsStream("/plan.json").readAllBytes(), StandardCharsets.UTF_8));
        assertEquals(99, all.length());
        for (int i = 0; i < all.length(); i++) {
            JSONObject e = all.getJSONObject(i); Rules.Plan p = Rules.plan(e.getJSONObject("c"), e.getDouble("g"), 1798100000000L);
            for (Object[] x : new Object[][]{{"back", p.back}, {"ease", p.ease}, {"days", p.days}, {"wait", p.wait}}) assertEquals(e + " " + x[0], e.getDouble((String) x[0]), (double) x[1], 1e-6 * Math.max(1, Math.abs((double) x[1])));
        }
    }
    @Test public void fileKeepsItsForm() throws Exception {
        String f = "{\n  \"decks\": {\n    \"d\": {\"name\":\"D\",\"at\":1}\n  },\n  \"cards\": {\n    \"a\": {\"es\":\"furia / cólera\",\"en\":\"ra\\\"ge\",\"note\":\"a\\\\/b\",\"deck\":\"d\",\"days\":2.35,\"ease\":2.5,\"at\":1798062000000},\n    \"b\": {\"es\":\"¿no podemos…?\",\"en\":\"can't we…?\",\"deck\":\"d\",\"at\":2}\n  }\n}\n";
        assertEquals(f, Rules.text(new JSONObject(f)));
        JSONObject o = Rules.lay(new JSONObject(f), new JSONArray("[{c:cards,id:a,v:null},{c:cards,id:z,v:{es:x}}]"));
        assertFalse(o.getJSONObject("cards").has("a")); assertTrue(o.getJSONObject("cards").has("z")); assertTrue(o.getJSONObject("cards").has("b"));
    }
    @Test public void queueOrder() throws Exception {
        JSONObject c = new JSONObject("{new1:{at:1},new2:{at:2},due1:{first:5,due:50,days:3},due2:{first:5,due:60,days:1},later:{first:5,due:900,days:9}}");
        Rules.Queue q = Rules.queue(c, 100, 90, 0);
        assertEquals("[due2, due1, new2, new1]", q.ids.toString()); assertEquals("[later]", q.later.toString()); assertEquals(900, q.next);
        for (int i = 0; i < 10; i++) c.put("s" + i, new JSONObject().put("first", 95).put("due", 999));
        assertEquals("[due2, due1]", Rules.queue(c, 100, 90, 0).ids.toString()); assertEquals(3, Rules.queue(c, 100, 90, 1).ids.size());
    }
    @Test public void ids() { assertTrue(Rules.newId("¡Darse cuenta!", 1798062000000L).matches("darse-cuenta-[a-z0-9]{6}")); }
}
