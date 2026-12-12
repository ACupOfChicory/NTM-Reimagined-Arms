package acup.gunfeel.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Angelica sends every class's LWJGL calls to its GLStateManager by the method's name: an overload it does not have is
 * a NoSuchMethodError in the game (glGetTexImage with a FloatBuffer was). Each call of ours by a name it has is one of
 * its overloads (angelica-gl.txt); a name it does not have stays LWJGL's.
 */
class AngelicaGlTest {
    @Test
    void everyGlCallIsThereUnderAngelica() throws IOException {
        Map<String, Set<String>> has = new HashMap<>();
        try (var in = new BufferedReader(new InputStreamReader(
                AngelicaGlTest.class.getResourceAsStream("/angelica-gl.txt"), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) {
                if (line.startsWith("#")) continue;
                String[] words = line.split(" ");
                has.put(words[0], new HashSet<>(Arrays.asList(words).subList(1, words.length)));
            }
        }
        var called = new TreeSet<String>();
        var missing = new TreeSet<String>();
        try (Stream<Path> files = Files.walk(Path.of("port/1.7.10/build/classes/java/main"))) {
            for (Path file : (Iterable<Path>) files.filter(f -> f.toString().endsWith(".class"))::iterator) {
                for (String[] call : glCalls(file)) {
                    called.add(call[0] + call[1]);
                    Set<String> overloads = has.get(call[0]);
                    if (overloads != null && !overloads.contains(call[1]))
                        missing.add(call[0] + call[1] + " in " + file.getFileName() + ", there are " + new TreeSet<>(overloads));
                }
            }
        }
        assertFalse(called.isEmpty(), "no GL call read from the classes");
        assertEquals(new TreeSet<String>(), missing);
    }

    /** The methods of org.lwjgl.opengl the class's constant pool names: {name, descriptor}. */
    private static Set<String[]> glCalls(Path file) throws IOException {
        Set<String[]> out = new HashSet<>();
        try (InputStream bytes = Files.newInputStream(file);
                DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(bytes))) {
            in.readInt();
            in.readInt();
            int n = in.readUnsignedShort();
            String[] text = new String[n];
            int[] tag = new int[n], a = new int[n], b = new int[n];
            for (int i = 1; i < n; i++) {
                tag[i] = in.readUnsignedByte();
                switch (tag[i]) {
                    case 1 -> text[i] = in.readUTF();
                    case 3, 4 -> in.readInt();
                    case 5, 6 -> {
                        in.readLong();
                        i++; // takes two places
                    }
                    case 7, 8, 16, 19, 20 -> a[i] = in.readUnsignedShort();
                    case 9, 10, 11, 12, 17, 18 -> {
                        a[i] = in.readUnsignedShort();
                        b[i] = in.readUnsignedShort();
                    }
                    case 15 -> {
                        in.readUnsignedByte();
                        in.readUnsignedShort();
                    }
                    default -> throw new IOException(file + ": constant " + tag[i]);
                }
            }
            for (int i = 1; i < n; i++)
                if (tag[i] == 10 && text[a[a[i]]].startsWith("org/lwjgl/opengl/")) out.add(new String[] {text[a[b[i]]], text[b[b[i]]]});
        }
        return out;
    }
}
