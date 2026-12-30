package acup.gunfeel;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

import org.jspecify.annotations.Nullable;

/** Rows for the balance's table and their names, packed. */
public final class RowFile {
    private static final String RESOURCE = "/ntmgunfeel-rows.tsv", SEALED = "/ntmgunfeel-rows.bin";
    private static final int SALT = 16, IV = 12, TAG_BITS = 128, KEY_BITS = 256;
    static final int HEAD = SALT + Integer.BYTES + 1, LOCK = IV + (KEY_BITS + TAG_BITS) / 8;

    public record Level(int number, @Nullable String item, String texture, int delay, float spread, int shells, boolean lasting, float damage) {
    }

    public record Row(String id, String name, String gun, int ntmDelay, int rounds, List<Level> levels) {
        public Level level(int number) {
            return levels.get(Math.clamp(number, 0, levels.size() - 1));
        }

        public String line(int number) {
            return id + "_" + level(number).number();
        }
    }

    public record Read(Map<String, Row> rows, List<String> shots, Map<String, String> by, Map<String, String> kept, Map<String, byte[]> pictures) {
    }

    private static final class Jar {
        static final Read OPEN = read();
        static final byte @Nullable [] SEAL = bytes();
    }

    private static volatile @Nullable Read opened;

    private RowFile() {
    }

    public static Read now() {
        Read read = opened;
        return read == null ? Jar.OPEN : read;
    }

    /** whether rows are looked for at that item: a cheap no for most */
    public static boolean reads(String item) {
        return (item.hashCode() & 7) == 0 && item.contains(":gun_");
    }

    public static byte @Nullable [] key(List<String> things) {
        return Jar.SEAL == null ? null : key(Jar.SEAL, things);
    }

    public static boolean open(byte[] key) {
        Read read = Jar.SEAL == null ? null : unsealed(Jar.SEAL, key);
        if (read != null) opened = read;
        return read != null;
    }

    public static void close() {
        opened = null;
    }

    static byte @Nullable [] key(byte[] seal, List<String> things) {
        byte[] own = own(seal, things);
        for (int i = 0, locks = locks(seal); i < locks; i++) {
            byte[] key = plain(seal, own, HEAD + i * LOCK, LOCK);
            if (key != null) return key;
        }
        return null;
    }

    static byte[] own(byte[] seal, List<String> things) {
        ByteBuffer in = ByteBuffer.wrap(seal);
        byte[] salt = new byte[SALT];
        in.get(salt);
        PBEKeySpec spec = new PBEKeySpec(String.join("\n", things.stream().sorted().toList()).toCharArray(), salt, in.getInt(), KEY_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int locks(byte[] seal) {
        return seal[HEAD - 1];
    }

    static byte @Nullable [] plain(byte[] seal, byte[] key, int at, int length) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, seal, at, IV));
            return cipher.doFinal(seal, at + IV, length - IV);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return null;
        }
    }

    static @Nullable Read unsealed(byte[] seal, byte[] key) {
        int at = HEAD + locks(seal) * LOCK;
        byte[] all = plain(seal, key, at, seal.length - at);
        if (all == null) return null;
        List<String> lines = new ArrayList<>();
        Map<String, byte[]> pictures = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(all))) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                byte[] file = zip.readAllBytes();
                if (e.getName().endsWith(".png")) pictures.put(e.getName(), file);
                else lines.addAll(new String(file, StandardCharsets.UTF_8).lines().toList());
            }
        } catch (IOException e) {
            throw new IllegalStateException("the mod's own " + SEALED, e);
        }
        Read read = parse(lines);
        return new Read(read.rows(), read.shots(), read.by(), read.kept(), Collections.unmodifiableMap(pictures));
    }

    private static byte @Nullable [] bytes() {
        try (InputStream in = RowFile.class.getResourceAsStream(SEALED)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("the mod's own " + SEALED, e);
        }
    }

    private static Read read() {
        try (InputStream in = RowFile.class.getResourceAsStream(RESOURCE)) {
            if (in == null) return parse(List.of());
            return parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)).lines().toList());
        } catch (IOException e) {
            throw new IllegalStateException("the mod's own " + RESOURCE, e);
        }
    }

    public static Read parse(List<String> lines) {
        Map<String, Row> rows = new LinkedHashMap<>();
        List<String> shots = new ArrayList<>();
        Map<String, String> by = new LinkedHashMap<>(), kept = new LinkedHashMap<>();
        for (String line : lines) {
            String[] c = line.split("\t");
            switch (c[0]) {
                case "row" -> rows.put(c[1], new Row(c[1], c[2], c[3], Integer.parseInt(c[4]), Integer.parseInt(c[5]), new ArrayList<>()));
                case "level" -> {
                    List<Level> levels = rows.get(c[1]).levels();
                    levels.add(new Level(levels.size(), c[2].equals("-") ? null : c[2], c[3], Integer.parseInt(c[4]), Float.parseFloat(c[5]),
                            Integer.parseInt(c[6]), c[7].equals("1"), Float.parseFloat(c[8])));
                }
                case "shot" -> shots.add(line);
                case "by" -> by.put(c[1], c[2]);
                case "at" -> kept.put(c[1], c[2]);
                default -> {
                }
            }
        }
        rows.values().removeIf(m -> m.levels().isEmpty());
        return new Read(Collections.unmodifiableMap(rows), List.copyOf(shots), Collections.unmodifiableMap(by), Collections.unmodifiableMap(kept), Map.of());
    }
}
