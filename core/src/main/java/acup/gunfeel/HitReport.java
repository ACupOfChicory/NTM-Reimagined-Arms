package acup.gunfeel;

import java.util.List;

/**
 * What a player's client tells the server its own bullets met (ClientHitsBase, HitReportsBase): for each bullet how far
 * its path is tested, in ticks from its start (+∞: done), and the mobs it hit since the last report. The version's
 * packet (26.2: HitReportPayload) carries these as they are.
 */
public final class HitReport {
    /** a report's bullets and a bullet's hits, at most */
    public static final int MAX_ENTRIES = 64, MAX_CLAIMS = 16;

    private HitReport() {
    }

    /** a hit: the mob, the bullet's age at it (ticks from its start), the point, the part (ClientHitRules' zones) */
    public record Claim(int entity, float age, Vec3d point, byte zone) {
    }

    /** a bullet: tested up to {@code tested} ticks (+∞ done, NaN: not followed there, the server decides) */
    public record Entry(int bullet, float tested, List<Claim> claims) {
    }
}
