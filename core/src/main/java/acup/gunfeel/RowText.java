package acup.gunfeel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/** Lines of text by language, packed as {@link RowFile} is. */
final class RowText {
    private static final String SEALED = "/ntmgunfeel-row-text.bin";
    private static final byte @Nullable [] SEAL = bytes();

    private RowText() {
    }

    static Map<String, List<String>> of(List<String> things) {
        return SEAL == null ? Map.of() : of(SEAL, things);
    }

    static Map<String, List<String>> of(byte[] seal, List<String> things) {
        byte[] text = RowFile.plain(seal, RowFile.own(seal, things), RowFile.HEAD, seal.length - RowFile.HEAD);
        if (text == null) return Map.of();
        Map<String, List<String>> out = new LinkedHashMap<>();
        new String(text, StandardCharsets.UTF_8).lines().forEach(line -> {
            String[] c = line.split("\t", 2);
            if (c.length == 2) out.computeIfAbsent(c[0], k -> new ArrayList<>()).add(c[1]);
        });
        return out;
    }

    private static byte @Nullable [] bytes() {
        try (InputStream in = RowText.class.getResourceAsStream(SEALED)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("the mod's own " + SEALED, e);
        }
    }
}
