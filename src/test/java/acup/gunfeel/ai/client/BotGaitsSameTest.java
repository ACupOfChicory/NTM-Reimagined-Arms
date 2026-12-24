package acup.gunfeel.ai.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

/**
 * BotGaits and BotClips moved to core as they were (ModLog for GunFeel's logger, gson's calls 1.12.2 has): what they
 * read from the jar's files is the old copies' (ai.client.old), bit for bit — every clip's tracks, length and mode by
 * name, every gait variant in its order with its clips, paces, drops and its walk with the gun up.
 */
class BotGaitsSameTest {
    @Test
    void theClipsAreTheOldOnes() throws ReflectiveOperationException {
        Map<?, ?> now = (Map<?, ?>) call(BotClips.class, "load"), then = (Map<?, ?>) call(acup.gunfeel.ai.client.old.BotClips.class, "load");
        assertTrue(now.size() > 30, "clips read: " + now.size());
        assertEquals(dump(then), dump(now));
    }

    @Test
    void theGaitsAreTheOldOnes() throws ReflectiveOperationException {
        assertTrue(BotGaits.count() > 0, "no gait read");
        assertEquals(acup.gunfeel.ai.client.old.BotGaits.count(), BotGaits.count());
        for (int n = 0; n < BotGaits.count(); n++)
            assertEquals(dump(acup.gunfeel.ai.client.old.BotGaits.variant(n)), dump(BotGaits.variant(n)), "variant " + n);
        for (int entity = -500; entity < 5000; entity++)
            assertEquals(dump(acup.gunfeel.ai.client.old.BotGaits.own(entity)), dump(BotGaits.own(entity)), "entity " + entity);
    }

    private static Object call(Class<?> c, String name) throws ReflectiveOperationException {
        Method m = c.getDeclaredMethod(name);
        m.setAccessible(true);
        return m.invoke(null);
    }

    /** the object's fields by name, floats by their bits: the same text for the old class and the new */
    private static String dump(Object o) throws IllegalAccessException {
        StringBuilder b = new StringBuilder();
        dump(o, b);
        return b.toString();
    }

    private static void dump(Object o, StringBuilder b) throws IllegalAccessException {
        if (o == null) {
            b.append("null");
        } else if (o instanceof Float f) {
            b.append("f").append(Integer.toHexString(Float.floatToRawIntBits(f)));
        } else if (o instanceof Double d) {
            b.append("d").append(Long.toHexString(Double.doubleToRawLongBits(d)));
        } else if (o instanceof String || o instanceof Number || o instanceof Boolean || o instanceof Character) {
            b.append(o);
        } else if (o instanceof Enum<?> e) {
            b.append(e.name());
        } else if (o.getClass().isArray()) {
            b.append('[');
            for (int i = 0; i < Array.getLength(o); i++) {
                dump(Array.get(o, i), b);
                b.append(',');
            }
            b.append(']');
        } else if (o instanceof Map<?, ?> m) {
            Map<String, Object> sorted = new TreeMap<>();
            for (Map.Entry<?, ?> e : m.entrySet()) sorted.put(String.valueOf(e.getKey()), e.getValue());
            b.append('{');
            for (Map.Entry<String, Object> e : sorted.entrySet()) {
                b.append(e.getKey()).append('=');
                dump(e.getValue(), b);
                b.append(';');
            }
            b.append('}');
        } else {
            b.append('(');
            for (Class<?> c = o.getClass(); c != null && c != Object.class && c != Record.class; c = c.getSuperclass())
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) continue;
                    f.setAccessible(true);
                    // since the old ones, and nothing by default (Config.botStrafe): a clip's middle, the crouched ways
                    if (f.getName().equals("middle") && f.get(o) instanceof Float m && m.isNaN() || f.getName().equals("low") && f.get(o) == null) continue;
                    b.append(f.getName()).append('=');
                    dump(f.get(o), b);
                    b.append(';');
                }
            b.append(')');
        }
    }
}
