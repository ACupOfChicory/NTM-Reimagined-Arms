package acup.ntmarms;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Wire mesh painted on a model (the cage round NTM's framed pipes, a mesh fence): a face with gaps whose texture is named
 * so. Its wire costs a bullet what NTM's chain-link fence does (the rule of hbm:fence_metal), whatever the rest of the
 * block is made of, and the bullet flies on to what stands behind it in the same block.
 */
final class WireTextures {
    private WireTextures() {
    }

    // the fence's pierce= times its hardness, its keep=, and the wire's thickness, a pixel
    private static final double OFF = 1.5 * 15, KEEP = 0.8, PATH = 1 / 16.0;
    private static final Set<String> WORDS = Set.of("mesh", "chainlink", "netting");
    private static final Map<String, Boolean> KNOWN = new ConcurrentHashMap<>();

    /** a word of the texture's path says wire mesh: block/pipe_mesh, chain_link_fence/iron_chain_link */
    static boolean named(String path) {
        return KNOWN.computeIfAbsent(path, WireTextures::read);
    }

    private static boolean read(String path) {
        String last = "";
        for (String word : path.split("[^a-z]+")) {
            if (WORDS.contains(word) || word.equals("link") && last.equals("chain")) return true;
            last = word;
        }
        return false;
    }

    /** the damage left past a wire, -1 when it stops the bullet */
    static float left(float damage) {
        if (!(damage >= 1F)) return -1F;
        float left = (float) (damage * Math.pow(KEEP, PATH) - OFF * PATH);
        return left >= 1F ? left : -1F;
    }
}
