package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

// The owner's fire (12-12, «да, запеки мои числа огня в код»): the fire's values with no tune file are the ones his
// file (config/ntmgunfeel-fire-tune.txt as he kept it 12-04 on F10, its copy in src/test/resources/fire) holds, every
// key of every line: so his game looks the same with the file and without it, and a player's game as his.
// The fire's classes are loaded afresh for it: other tests change the shared values (and put them back) as they run.
class OwnerFireTuneTest {
    static final Path OWNER = Path.of("src/test/resources/fire/owner-fire-tune.txt");

    @Test
    void defaultsAreTheOwnersFile() throws Exception {
        Map<String, Double> owner = keys(Files.readAllLines(OWNER, StandardCharsets.UTF_8));
        assertEquals(135, owner.size(), "the owner's file: 4 fuels × 25 keys and 7 LOD lines × 5");
        Map<String, Double> defaults = keys(defaultLines());
        assertEquals(owner, defaults, "the fire's values with no file are not the owner's file");
    }

    /** The lines the game would write with no file read: the tune screen's save() on fresh classes. */
    static List<String> defaultLines() throws Exception {
        ClassLoader fresh = new Fresh(OwnerFireTuneTest.class.getClassLoader());
        Class<?> file = Class.forName("acup.gunfeel.fire.FireTuneFile", true, fresh);
        Class<?> tune = Class.forName("acup.gunfeel.fire.FireTune", true, fresh);
        Class<?> sheet = Class.forName("acup.gunfeel.fire.FireTune$Sheet", true, fresh);
        Class<?> lod = Class.forName("acup.gunfeel.fire.FireLod", true, fresh);
        Method line = tune.getDeclaredMethod("line", sheet, int.class, boolean.class);
        line.setAccessible(true);
        Object fuels = get(file, "FUEL_LINES"), lods = get(file, "LOD_LINES");
        List<String> out = new ArrayList<>();
        for (int c = 0; c < ((int[]) get(file, "FUELS")).length; c++) out.add((String) line.invoke(null, fuels, c, false));
        for (int k = 0; k < ((String[]) get(lod, "NAMES")).length; k++) out.add((String) line.invoke(null, lods, k, true));
        return out;
    }

    static Object get(Class<?> c, String name) throws ReflectiveOperationException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(null);
    }

    /** «Дизель: width=0.000 ...» → «Дизель.width» = 0.0, every line's every key. */
    static Map<String, Double> keys(List<String> lines) {
        Map<String, Double> out = new TreeMap<>();
        for (String l : lines) {
            if (l.isBlank()) continue;
            int colon = l.indexOf(':');
            String name = l.substring(0, colon);
            for (String kv : l.substring(colon + 1).trim().split("\\s+")) {
                String[] p = kv.split("=", 2);
                if (out.put(name + "." + p[0], Double.parseDouble(p[1])) != null) throw new IllegalStateException("twice: " + name + "." + p[0]);
            }
        }
        return out;
    }

    /** The fire's own classes (acup.gunfeel.fire) defined anew from the same class files, the rest from the parent. */
    static final class Fresh extends ClassLoader {
        Fresh(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("acup.gunfeel.fire.") || name.startsWith("acup.gunfeel.fire.OwnerFireTuneTest")) return super.loadClass(name, resolve);
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null) throw new ClassNotFoundException(name);
                        byte[] b = in.readAllBytes();
                        c = defineClass(name, b, 0, b.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                if (resolve) resolveClass(c);
                return c;
            }
        }
    }
}
