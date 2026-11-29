package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.classfile.constantpool.PoolEntry;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/**
 * The calls 1.12.2 and 1.7.10 cannot make, so core makes none: core's jar is downgraded there to Java 8 (JvmDowngrader
 * has no stand-in for {@code Properties(int)}, Java 10's, and the failure is at run time only), and the game brings
 * gson 2.8.0 and fastutil 7.1.0. Only the calls core once made are looked for, not all that came since.
 */
class OldJavaCallsTest {
    /** why core may not call it, or null */
    static String why(String owner, String name, String type) {
        if (owner.equals("java/util/Properties") && name.equals("<init>") && type.equals("(I)V"))
            return "Properties(int) is Java 10's: new Properties()";
        if (owner.equals("com/google/gson/JsonParser") && name.startsWith("parse") && !name.equals("parse"))
            return "JsonParser." + name + " is gson 2.8.6's: new JsonParser().parse(...)";
        if (owner.equals("com/google/gson/JsonObject") && name.equals("keySet"))
            return "JsonObject.keySet is gson 2.8.1's: entrySet()";
        if (owner.startsWith("it/unimi/dsi/fastutil/") && name.equals("forEach") && type.matches("\\(L[\\w/]*/(Int|Long|Double)Consumer;\\)V"))
            return "forEach of a primitive consumer is fastutil 8's: its iterator";
        return null;
    }

    static List<String> problems(String file, byte[] bytes) {
        List<String> out = new ArrayList<>();
        for (PoolEntry e : ClassFile.of().parse(bytes).constantPool())
            if (e instanceof MemberRefEntry m) {
                String why = why(m.owner().asInternalName(), m.name().stringValue(), m.type().stringValue());
                if (why != null) out.add(file + ": " + why);
            }
        return out;
    }

    static int scanned;

    static void scan(Path root, List<String> bad) throws IOException {
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".class")).sorted().toList()) {
                bad.addAll(problems(f.toString(), Files.readAllBytes(f)));
                scanned++;
            }
        }
    }

    @Test
    void coreCallsNothingOldJavaLacks() throws Exception {
        // the classes of core as the tests run them: a folder, or core's jar (the fixtures' plugin puts the jar there)
        Path at = Path.of(Config.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<String> bad = new ArrayList<>();
        scanned = 0;
        if (Files.isDirectory(at)) scan(at, bad);
        else try (FileSystem jar = FileSystems.newFileSystem(at)) {
            scan(jar.getPath("/"), bad);
        }
        assertTrue(scanned > 300, scanned + " classes at " + at);
        assertTrue(bad.isEmpty(), "core runs on Java 8 with gson 2.8.0 and fastutil 7.1.0 on 1.12.2:\n" + String.join("\n", bad));
    }

    @Test
    void theScannerSeesEachCall() throws IOException {
        try (var in = Uses.class.getResourceAsStream("OldJavaCallsTest$Uses.class")) {
            List<String> seen = problems("Uses", in.readAllBytes());
            assertEquals(5, seen.size(), seen.toString());
        }
    }

    /** each call core may not make, for the scanner's own test */
    static final class Uses {
        static Object all(java.io.Reader r, JsonObject o, LongOpenHashSet s, java.util.function.LongConsumer c) {
            s.forEach(c);
            return List.of(new Properties(1), JsonParser.parseReader(r), JsonParser.parseString("{}"), o.keySet());
        }
    }
}
