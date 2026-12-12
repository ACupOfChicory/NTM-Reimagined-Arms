package acup.gunfeel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Which mixins go in, by part of the port: {@code ntmgunfeel-mixins-<part>.txt}, a line each
 * ({@code early|late common|client <class>}, # comments), so that each part edits a file of its own. Early ones are into
 * Minecraft and Forge ({@link EarlyMixins}), late ones into NTM and other mods ({@link LateMixins}); the classes are in
 * acup.gunfeel.mixins.early and .late. MixinListsTest holds the files against the classes there are.
 */
final class MixinLists {
    static final String[] PARTS = {"foxtrot", "golf", "hotel", "charlie", "delta", "alpha"};

    private MixinLists() {
    }

    static List<String> of(String phase, boolean client) {
        List<String> out = new ArrayList<>();
        for (String part : PARTS) {
            String file = "/ntmgunfeel-mixins-" + part + ".txt";
            try (InputStream in = MixinLists.class.getResourceAsStream(file)) {
                if (in == null) throw new IllegalStateException("no " + file + " in the jar");
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null;) {
                    int hash = line.indexOf('#');
                    line = (hash < 0 ? line : line.substring(0, hash)).trim();
                    if (line.isEmpty()) continue;
                    String[] w = line.split("\\s+");
                    if (w.length != 3 || !w[0].equals("early") && !w[0].equals("late") || !w[1].equals("common") && !w[1].equals("client"))
                        throw new IllegalStateException(file + ": not \"early|late common|client <class>\": " + line);
                    if (w[0].equals(phase) && (client || w[1].equals("common"))) out.add(w[2]);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(file, e);
            }
        }
        return out;
    }
}
