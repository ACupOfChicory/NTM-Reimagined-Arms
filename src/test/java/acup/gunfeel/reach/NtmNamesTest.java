package acup.gunfeel.reach;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.JarURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.jar.JarFile;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;

/**
 * Every name of NTM's in the built classes and files (com.hbm.X, com/hbm/X: types, @At targets, reflection, lists) is in
 * the NTM this version is built against. The compiler sees only the types; a string left in the other version's names
 * would make a mixin or a lookup do nothing. Both versions' builds run this on their own output, so it also shows that
 * versions/1.21.1-de/renames.txt left no new name on 1.21.1 and no old one on 26.2.
 */
class NtmNamesTest {
    private static final Pattern NAME = Pattern.compile("(?<![a-z0-9_./])com[./]hbm((?:[./$][A-Za-z_0-9]+)+)");
    private static final Set<String> TEXT = Set.of("json", "txt", "toml", "properties", "cfg");
    private static final Path RENAMES = Path.of(System.getProperty("ntmgunfeel.root", "")).resolve("versions/1.21.1-de/renames.txt");

    @Test
    void everyNameIsInTheNtmBuiltAgainst() throws Exception {
        Ntm ntm = Ntm.open();
        Map<String, Set<String>> missing = new TreeMap<>();
        int[] seen = new int[2];
        Path classes = root("acup/gunfeel/GunFeelMod.class");
        for (Path f : files(classes.resolve("acup/gunfeel"))) {
            if (!f.toString().endsWith(".class")) continue;
            for (String s : strings(Files.readAllBytes(f))) seen[0] += look(ntm, s, classes.relativize(f).toString(), missing);
        }
        Path resources = root("ntmgunfeel-recoil.properties");
        // the list of NTM's names is in the build whose plugin reads it, 26.2's
        boolean list = Files.exists(resources.resolve("ntmgunfeel-ntm-api.txt"));
        assertEquals(Files.exists(resources.resolve("ntmgunfeel-hbm.mixins.json")), list, "the list of NTM's names");
        for (Path f : files(resources)) {
            String name = f.getFileName().toString();
            if (!TEXT.contains(name.substring(name.lastIndexOf('.') + 1))) continue;
            seen[1] += look(ntm, Files.readString(f), resources.relativize(f).toString(), missing);
        }
        assertTrue(seen[0] > 1000 && (seen[1] > 1000 || !list), "names read: " + seen[0] + " in classes, " + seen[1] + " in files");
        StringBuilder out = new StringBuilder();
        missing.forEach((n, where) -> out.append(n).append("  in ").append(where).append('\n'));
        assertEquals("", out.toString(), missing.size() + " names " + ntm.name + " does not have");
    }

    /** a line of the list with a slip in it would turn nothing, or into nothing */
    @Test
    void theListsNamesAreReal() throws Exception {
        Ntm ntm = Ntm.open();
        List<String[]> pairs = new ArrayList<>();
        for (String l : Files.readAllLines(RENAMES)) {
            String line = l.strip().startsWith("= ") ? l.strip().substring(2) : l.strip();
            if (line.startsWith("com.hbm.") && line.contains(" -> ")) pairs.add(line.split(" -> "));
        }
        assertTrue(pairs.size() > 100, "pairs: " + pairs.size());
        // the new names on 26.2, the old ones on 1.21.1; all of one side
        int side = ntm.classes.contains(pairs.getFirst()[0].replace('.', '/')) ? 0 : 1;
        for (String[] p : pairs) assertTrue(ntm.classes.contains(p[side].replace('.', '/')), ntm.name + " has no " + p[side]);
    }

    @Test
    void whatCountsAsMissing() {
        Ntm ntm = new Ntm("ntm", Set.of("com/hbm/a/B", "com/hbm/a/B$C"));
        Map<String, Set<String>> missing = new TreeMap<>();
        String text = "Lcom/hbm/a/B;run(Lcom/hbm/a/B$C;)V com.hbm.a.B.C com.hbm.a.B.member com.hbm.a com/hbm/a/Old \"com.hbm.a.B$D\" xcom.hbm.a.No";
        assertEquals(7, look(ntm, text, "here", missing));
        assertEquals(Set.of("com/hbm/a/Old", "com/hbm/a/B$D"), missing.keySet());
    }

    private static int look(Ntm ntm, String text, String where, Map<String, Set<String>> missing) {
        int n = 0;
        for (Matcher m = NAME.matcher(text); m.find(); n++) {
            String name = "com/hbm" + m.group(1).replace('.', '/');
            if (!ntm.has(name)) missing.computeIfAbsent(name, k -> new TreeSet<>()).add(where);
        }
        return n;
    }

    /** the text entries of the class's constant pool: names, descriptors, annotations' strings */
    private static List<String> strings(byte[] file) {
        ClassReader c = new ClassReader(file);
        List<String> out = new ArrayList<>();
        for (int i = 1; i < c.getItemCount(); i++) {
            int at = c.getItem(i);
            if (at > 0 && file[at - 1] == 1) out.add(new String(file, at + 2, c.readUnsignedShort(at), StandardCharsets.ISO_8859_1));
        }
        return out;
    }

    private static List<Path> files(Path dir) throws Exception {
        try (var s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).sorted().toList();
        }
    }

    private static Path root(String resource) throws Exception {
        URL url = NtmNamesTest.class.getClassLoader().getResource(resource);
        Path p = Path.of(url.toURI());
        for (int i = resource.split("/").length; i > 0; i--) p = p.getParent();
        return p;
    }

    private record Ntm(String name, Set<String> classes, Set<String> packages) {
        Ntm(String name, Set<String> classes) {
            this(name, classes, new HashSet<>());
            for (String c : classes) {
                for (int i = c.lastIndexOf('/'); i > 0; i = c.lastIndexOf('/', i - 1)) packages.add(c.substring(0, i));
            }
        }

        static Ntm open() throws Exception {
            URL url = NtmNamesTest.class.getClassLoader().getResource("com/hbm/items/ModItems.class");
            JarFile jar = ((JarURLConnection) url.openConnection()).getJarFile();
            Set<String> names = new HashSet<>();
            jar.stream().map(e -> e.getName()).filter(n -> n.startsWith("com/hbm/") && n.endsWith(".class"))
                    .forEach(n -> names.add(n.substring(0, n.length() - 6)));
            return new Ntm(Path.of(jar.getName()).getFileName().toString(), names);
        }

        /** a class (its nested ones after $ or a dot, then perhaps a member) or a package */
        boolean has(String name) {
            if (classes.contains(name) || packages.contains(name)) return true;
            int dollar = name.indexOf('$');
            if (dollar > 0) {
                int member = name.indexOf('/', dollar);
                return member > 0 && classes.contains(name.substring(0, member));
            }
            for (int i = name.lastIndexOf('/'); i > "com/hbm".length(); i = name.lastIndexOf('/', i - 1)) {
                if (classes.contains(name.substring(0, i))) return true;
            }
            return false;
        }
    }
}
