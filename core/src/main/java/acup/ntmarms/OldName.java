package acup.ntmarms;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * What the mod was called in the players' files before it was ntmarms, and what these files are read as now: the
 * settings' files and folders, a world's own files, the keys and ids saved in a world, the chosen keys of the keyboard,
 * the data packs' folders. The old name is in no other place of the mod.
 */
public final class OldName {
    public static final String NEW = "ntmarms";
    /** the mod's id and the namespace of all that was its own */
    public static final String MOD = "ntmgunfeel";
    private static final String FILES = "ntm-gunfeel", KEYS = "gunfeel_";

    private OldName() {
    }

    /** a saved key or a file's name */
    public static String name(String old) {
        if (old.startsWith(KEYS)) return NEW + "_" + old.substring(KEYS.length());
        return old.contains("gunfeel") ? old.replace(FILES, NEW).replace(MOD, NEW) : old;
    }

    /** a saved word or a text of an author's: only the ids in it */
    public static String text(String old) {
        return old.contains(MOD + ":") ? old.replace(MOD + ":", NEW + ":") : old;
    }

    /** the files and folders in this one under the old name, and all in these folders; one there already is left as it is */
    public static void files(Path folder) {
        for (Path p : children(folder)) {
            String was = p.getFileName().toString();
            if (!name(was).equals(was)) move(p, folder.resolve(name(was)));
        }
    }

    private static void move(Path from, Path to) {
        try {
            if (!Files.isDirectory(from, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                if (Files.exists(to)) ModLog.LOGGER.warn("{} is there already, {} is not read", to, from);
                else Files.move(from, to);
                return;
            }
            Files.createDirectories(to);
            for (Path p : children(from)) move(p, to.resolve(name(p.getFileName().toString())));
            if (children(from).isEmpty()) Files.delete(from);
            ModLog.LOGGER.info("{} is now {}", from, to);
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.error("Could not carry {} over to {}", from, to, e);
        }
    }

    private static List<Path> children(Path folder) {
        if (!Files.isDirectory(folder)) return new ArrayList<>();
        try (Stream<Path> all = Files.list(folder)) {
            return all.sorted().collect(Collectors.toList());
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.error("Could not look into {}", folder, e);
            return new ArrayList<>();
        }
    }

    /** the keys the player chose, in the game's options.txt: before the game reads it, and only once */
    public static void keys(Path options) {
        try {
            if (!Files.isRegularFile(options)) return;
            String all = new String(Files.readAllBytes(options), StandardCharsets.UTF_8);
            String old = "key_key." + MOD + ".", now = "key_key." + NEW + ".";
            if (!all.contains(old) || all.contains(now)) return;
            Files.write(options, all.replace(old, now).getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            ModLog.LOGGER.error("Could not carry the chosen keys over", e);
        }
    }
}
