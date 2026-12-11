package acup.gunfeel.compat;

import java.util.List;

import org.apache.maven.artifact.versioning.ArtifactVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.Restriction;
import org.apache.maven.artifact.versioning.VersionRange;

// The tested NTM versions as NeoForge reads a range (Maven's), for Compat: core has no Maven.
public final class CompatRange {
    private CompatRange() {
    }

    // ---------------------------------------------------------------- versions (NeoForge compares them the same way)

    // a range that does not parse counts as no range: nothing is turned off for a typo. The build after '+' is left
    // out (NTM's jar is 1.0.3+1b8c6c2d, which Maven would not count as 1.0.3 in [1.0.3])
    public static boolean inRange(String version, String range) {
        if (range == null || range.isBlank()) return true;
        int plus = version.indexOf('+');
        if (plus > 0) version = version.substring(0, plus);
        try {
            return VersionRange.createFromVersionSpec(range.trim()).containsVersion(new DefaultArtifactVersion(version));
        } catch (InvalidVersionSpecificationException e) {
            return true;
        }
    }

    // the newest version the range names: its top bound, or its bottom one when it has none
    public static String lastSupported(String range) {
        try {
            VersionRange r = VersionRange.createFromVersionSpec(range.trim());
            if (r.getRecommendedVersion() != null) return r.getRecommendedVersion().toString();
            List<Restriction> rs = r.getRestrictions();
            if (rs.isEmpty()) return range;
            Restriction last = rs.get(rs.size() - 1);
            ArtifactVersion v = last.getUpperBound() != null ? last.getUpperBound() : last.getLowerBound();
            return v == null ? range : v.toString();
        } catch (InvalidVersionSpecificationException | RuntimeException e) {
            return range;
        }
    }
}
