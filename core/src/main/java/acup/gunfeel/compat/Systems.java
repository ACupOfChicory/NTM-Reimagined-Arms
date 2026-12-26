package acup.gunfeel.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * What each system consists of in one version of the mod: Feature's lists, which are 26.2's, and what that version has
 * besides. 1.21.1's NTM is another one, so the mod has mixins there that 26.2 has no need of (1.21.1's VersionSystems).
 */
public record Systems(Map<Feature, List<String>> moreMixins, Map<Feature, List<String>> moreClasses) {
    public static final Systems SHARED = new Systems(Map.of(), Map.of());

    /** left out of the game when the system is off, by simple name */
    public List<String> mixins(Feature f) {
        return join(f.mixins, moreMixins.get(f));
    }

    /** the mod's classes that call NTM for the system, by simple name */
    public List<String> classes(Feature f) {
        return join(f.classes, moreClasses.get(f));
    }

    public boolean has(String mixin) {
        for (Feature f : Feature.values()) if (mixins(f).contains(mixin)) return true;
        return false;
    }

    private static List<String> join(List<String> a, List<String> b) {
        if (b == null) return a;
        List<String> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }
}
