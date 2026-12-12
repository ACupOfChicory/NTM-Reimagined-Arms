package acup.gunfeel.compat;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import acup.gunfeel.GunFeel;
import acup.gunfeel.host.HostVersions;
import cpw.mods.fml.common.versioning.ArtifactVersion;
import cpw.mods.fml.common.versioning.DefaultArtifactVersion;
import cpw.mods.fml.common.versioning.InvalidVersionSpecificationException;
import cpw.mods.fml.common.versioning.Restriction;
import cpw.mods.fml.common.versioning.VersionRange;

/**
 * The tested NTM versions as Forge reads a range (Maven's), for Compat: core has no Maven. NTM 1.7.10 is always
 * "1.0.27 BETA (5894)": what tells its versions apart is the build, so the range is of builds.
 */
public final class CompatRange {
    /** the NTM builds the mod was tried with (26.2: ntmTested in neoforge.mods.toml) */
    public static final String TESTED = "[5894]";
    private static final Pattern BUILD = Pattern.compile("(?:\\(|X)(\\d+)\\)?\\s*$");

    private CompatRange() {
    }

    /** The versions for Compat: once Forge has listed the mods. */
    public static void init() {
        String ntm = HostVersions.get().ntm();
        Compat.setModVersion(HostVersions.get().mod());
        boolean fits = inRange(ntm, TESTED);
        Compat.setVersions(ntm, TESTED, fits);
        if (!fits) GunFeel.LOGGER.warn("NTM {} is not a tested version for NTM Reimagined Arms (tested: {})", ntm, TESTED);
    }

    /** NTM's build from its version ("1.0.27 BETA (5894)", "1.0.27_X5894"); null: none in it */
    static String build(String version) {
        Matcher m = BUILD.matcher(version);
        return m.find() ? m.group(1) : null;
    }

    /** a range or a version that does not parse counts as no range: nothing is said for a typo */
    public static boolean inRange(String version, String range) {
        String build = build(version);
        if (build == null || range == null || range.trim().isEmpty()) return true;
        try {
            return VersionRange.createFromVersionSpec(range.trim()).containsVersion(new DefaultArtifactVersion(build));
        } catch (InvalidVersionSpecificationException e) {
            return true;
        }
    }

    /** the newest version the range names: its top bound, or its bottom one when it has none */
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
