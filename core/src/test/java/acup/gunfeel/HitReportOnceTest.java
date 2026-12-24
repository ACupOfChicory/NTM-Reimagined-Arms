package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * A bullet that goes through creatures, its way tested a stretch at a time: one stretch ends inside a creature, the next
 * begins there and enters another part of it. The server takes a creature once a bullet (ClientHitsBase, "used") and
 * takes the rest of a bullet's way from a client that names it twice, so it is reported once.
 */
class HitReportOnceTest {
    @AfterEach
    void clear() {
        HitReportsBase.clear();
    }

    private static List<Integer> hits(List<HitReport.Entry> report, int bullet) {
        return report.stream().filter(e -> e.bullet() == bullet).flatMap(e -> e.claims().stream()).map(HitReport.Claim::entity).toList();
    }

    @Test
    void aCreatureIsReportedOnceABullet() {
        Vec3d p = new Vec3d(0, 0, 5);
        HitReportsBase.follow(1);
        HitReportsBase.follow(2);
        HitReportsBase.hit(1, 7, 0.4, p, ClientHitRules.BODY);
        HitReportsBase.hit(1, 7, 0.5, p, ClientHitRules.LIMB);
        HitReportsBase.hit(2, 7, 0.4, p, ClientHitRules.BODY);
        HitReportsBase.tested(1, 1);
        var first = HitReportsBase.tick();
        assertEquals(List.of(7), hits(first, 1));
        assertEquals(List.of(7), hits(first, 2));
        // the next stretch, in the next report
        HitReportsBase.hit(1, 7, 1.01, p, ClientHitRules.LIMB);
        HitReportsBase.hit(1, 8, 1.2, p, ClientHitRules.BODY);
        HitReportsBase.tested(1, 2);
        assertEquals(List.of(8), hits(HitReportsBase.tick(), 1));
    }
}
