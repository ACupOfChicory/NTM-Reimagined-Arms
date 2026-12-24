package acup.gunfeel;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/**
 * A settings file written whole or not at all: into a file beside it, moved into its place when it is done. A write that
 * breaks off (a full disk, the game gone) leaves the player's settings as they were.
 */
public final class SettingsFile {
    /** What goes into the file. */
    public interface Content {
        void write(Writer out) throws IOException;
    }

    private SettingsFile() {
    }

    public static void write(Path file, Content content) throws IOException {
        // a link to settings kept elsewhere stays a link: the file it leads to is replaced
        Path to = Files.exists(file) ? file.toRealPath() : file.toAbsolutePath();
        // not Files.createTempFile: that makes the file its owner's only, and the settings would become so
        Path temp = to.resolveSibling("." + to.getFileName() + "." + Long.toHexString(System.nanoTime()) + ".tmp");
        try {
            try (Writer w = Files.newBufferedWriter(temp, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                content.write(w);
            }
            try {
                Files.move(temp, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, to, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
