package acup.gunfeel;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A pane painted on a model (the window of an iron door) and a hole in it (the gaps of a grate) are the same clear
 * pixels: the texture's name tells them apart, a word of it that says glass or window. NTM's machine models go by a list
 * of their own (MachineGlass), a block that is glass altogether by its material (Materials).
 */
final class WindowTextures {
    private WindowTextures() {
    }

    private static final Set<String> WORDS = Set.of("glass", "window", "windows", "windowed");
    private static final java.util.Map<String, Boolean> KNOWN = new ConcurrentHashMap<>();

    /** a word of the texture's path (its folders too) says glass: block/oak_window_top, not block/hourglass */
    static boolean named(String path) {
        return KNOWN.computeIfAbsent(path, WindowTextures::read);
    }

    private static boolean read(String path) {
        for (String word : path.split("[^a-z]+")) if (WORDS.contains(word)) return true;
        return false;
    }
}
