package acup.ntmarms;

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

    /** What goes into the file, in bytes. */
    private interface Bytes {
        void write(java.io.OutputStream out) throws IOException;
    }

    public static void write(Path file, Content content) throws IOException {
        whole(file, out -> {
            Writer w = new java.io.OutputStreamWriter(out, StandardCharsets.UTF_8.newEncoder());
            java.io.BufferedWriter b = new java.io.BufferedWriter(w);
            content.write(b);
            b.flush();
        });
    }

    /** the same with the bytes themselves, whatever letters they are */
    public static void write(Path file, byte[] content) throws IOException {
        whole(file, out -> out.write(content));
    }

    private static void whole(Path file, Bytes content) throws IOException {
        // a link to settings kept elsewhere stays a link: the file it leads to is replaced
        Path to = Files.exists(file) ? file.toRealPath() : file.toAbsolutePath();
        // not Files.createTempFile: that makes the file its owner's only, and the settings would become so
        Path temp = to.resolveSibling("." + to.getFileName() + "." + Long.toHexString(System.nanoTime()) + ".tmp");
        try {
            try (java.io.OutputStream out = Files.newOutputStream(temp, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                content.write(out);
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
