package acup.ntmarms.ai.pack;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import acup.ntmarms.OldName;

/**
 * An author's files before they are read as records: by kind and id, the text of each. They come from the data packs (the
 * version puts them in: a mod's jar, a data pack, KubeJS's) and from the folder {@link #FOLDER} of the game, which has
 * the same tree and is put in last, so a file there takes the place of the one of that id in a pack.
 */
public final class PackFiles {
    /** the folder of the game an author may use without a data pack of his own: data/&lt;namespace&gt;/ntmarms/&lt;kind&gt;/&lt;name&gt;.json in it */
    public static final String FOLDER = "config/ntmarms/pack";
    /** the mod's folder in a namespace's data */
    public static final String MOD = "ntmarms";

    /** the kinds of records, each its own folder */
    public enum Kind {
        TIER("bot_tier"), FACTION("bot_faction"), GROUP("bot_group"), RAID("bot_raid"), TAKEOVER("bot_takeover"), BALANCE("balance");

        public final String folder;

        Kind(String folder) {
            this.folder = folder;
        }

        static List<String> folders() {
            List<String> out = new ArrayList<>();
            for (Kind k : values()) out.add(k.folder);
            return out;
        }
    }

    record Source(String file, String text) {
    }

    final Map<Kind, TreeMap<String, Source>> files = new EnumMap<>(Kind.class);
    /** what was wrong with the folder itself: a file in the wrong place */
    final List<PackProblem> problems = new ArrayList<>();

    public PackFiles() {
        for (Kind k : Kind.values()) files.put(k, new TreeMap<>());
    }

    /** file: what the author knows it by, for the problems */
    public void put(Kind kind, String id, String file, String text) {
        files.get(kind).put(OldName.text(id), new Source(file, OldName.text(text)));
    }

    /** whether a file's own conditions ("neoforge:conditions": a mod loaded) let it in; what it throws is told as the file's mistake */
    public interface Gate {
        boolean in(JsonObject json) throws Exception;
    }

    static final String CONDITIONS = "neoforge:conditions";

    /** the files whose own conditions do not hold taken out: asked while the packs load, for the game answers only then */
    public void leaveOut(Gate gate) {
        for (TreeMap<String, Source> of : files.values()) of.values().removeIf(f -> {
            if (!f.text.contains(CONDITIONS)) return false;
            try {
                JsonElement json = new JsonParser().parse(f.text);
                return json.isJsonObject() && !gate.in(json.getAsJsonObject());
            } catch (JsonParseException e) {
                // no JSON at all: told as it is read
                return false;
            } catch (Exception e) {
                problems.add(new PackProblem(f.file, CONDITIONS, true, String.valueOf(e.getMessage())));
                return true;
            }
        });
    }

    public boolean isEmpty() {
        return files.values().stream().allMatch(Map::isEmpty);
    }

    /** every file of the game's folder; no such folder: none */
    public void readFolder(Path gameDir) {
        Path data = gameDir.resolve(FOLDER).resolve("data");
        if (!Files.isDirectory(data)) return;
        for (Path ns : children(data)) {
            if (!Files.isDirectory(ns)) {
                misplaced(gameDir, ns, "a file here is not read: files go in data/<namespace>/" + MOD + "/<" + String.join("|", Kind.folders()) + ">/");
                continue;
            }
            for (Path in : children(ns)) {
                String name = in.getFileName().toString();
                if (Kind.folders().contains(name)) misplaced(gameDir, in, "not read: it belongs in data/" + ns.getFileName() + "/" + MOD + "/" + name);
                if (!name.equals(MOD) && !name.equals(OldName.MOD) || !Files.isDirectory(in)) continue;
                for (Path kind : children(in)) kind(gameDir, ns.getFileName().toString(), kind);
            }
        }
    }

    private void kind(Path gameDir, String ns, Path dir) {
        String name = dir.getFileName().toString();
        Kind kind = null;
        for (Kind k : Kind.values()) if (k.folder.equals(name)) kind = k;
        if (kind == null) {
            misplaced(gameDir, dir, "not read: the folders here are " + String.join(", ", Kind.folders()) + PackReader.maybe(name, Kind.folders()));
            return;
        }
        List<Path> found;
        try (Stream<Path> all = Files.walk(dir)) {
            found = all.filter(Files::isRegularFile).sorted().toList();
        } catch (IOException | java.io.UncheckedIOException e) {
            misplaced(gameDir, dir, "cannot be read: " + e);
            return;
        }
        for (Path f : found) {
            String rel = dir.relativize(f).toString().replace('\\', '/');
            if (!rel.endsWith(".json")) {
                if (rel.contains(".json")) misplaced(gameDir, f, "not read: its name must end in .json");
                continue;
            }
            String id = ns + ":" + rel.substring(0, rel.length() - ".json".length());
            if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                misplaced(gameDir, f, "not read: folders and names take small letters, digits, _ - and . only");
                continue;
            }
            try {
                put(kind, id, shown(gameDir, f), Files.readString(f, StandardCharsets.UTF_8));
            } catch (IOException e) {
                misplaced(gameDir, f, "cannot be read (is it saved as UTF-8?): " + e);
            }
        }
    }

    private void misplaced(Path gameDir, Path f, String message) {
        problems.add(new PackProblem(shown(gameDir, f), "", false, message));
    }

    private static String shown(Path gameDir, Path f) {
        return gameDir.relativize(f).toString().replace('\\', '/');
    }

    private static Collection<Path> children(Path dir) {
        try (Stream<Path> all = Files.list(dir)) {
            return all.sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** the JSON of a file, or null with the problem told: Gson's words with the line and the column in them */
    static @Nullable JsonElement parse(PackReader.Sink sink, String text) {
        try {
            JsonElement e = new JsonParser().parse(text);
            if (e.isJsonObject()) return e;
            sink.error("", "expected a JSON object { … }, got " + PackReader.shown(e));
        } catch (JsonParseException e) {
            String why = e.getCause() != null && e.getCause().getMessage() != null ? e.getCause().getMessage() : String.valueOf(e.getMessage());
            int more = why.indexOf("\nSee ");
            sink.error("", "is no JSON: " + (more < 0 ? why : why.substring(0, more)));
        }
        return null;
    }
}
