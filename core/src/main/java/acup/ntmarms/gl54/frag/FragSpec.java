package acup.ntmarms.gl54.frag;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.gl54.GrenadeKind;

// What a fragment grenade throws when it goes off. No game classes here, so the numbers are tested without the game.
//   even: fragments thrown every way alike; ahead: those thrown besides inside a cone of `aheadDegrees` (the full angle)
//   round the flight, for the grenade flies forward as it bursts;
//   range: how far they fly, blocks;
//   full: as many of them in one creature do the whole damage; fewer a part of it, more no more;
//   damage: that whole damage, NTM's; threshold/piercing: NTM's armour threshold negation and armour piercing share of it;
//   igniteTicks: how long one fragment sets the creature it hits on fire;
//   near: how near an enemy the grenade goes off by itself, blocks (0: it does not);
//   shift: where the burst stands from the point the rangefinder found, blocks, before the wheel: on a block, on a creature.
// The fragments are counted, not flown one by one (FragSpread); RAYS of them fly for the blocks and the eye (FragPattern).
public record FragSpec(GrenadeKind kind, int even, int ahead, double aheadDegrees, double range, int full, float damage, float threshold,
        float piercing, int igniteTicks, double near, int shiftBlock, int shiftEntity) {
    // the fragments of a burst that fly for real: they wear blocks and leave holes, and the client draws them
    public static final int RAYS = 48;
    // the farthest any of them flies
    public static final double RANGE = 10.0;

    // airburst: every way alike, more of it ahead; poor against armour (the table's: there is HE for it)
    public static final FragSpec AIRBURST = new FragSpec(GrenadeKind.AIRBURST, 600, 200, 90.0, 6.0, 12, 23F, 0F, 0F, 0, 2.5, 1, 0);
    // armour-piercing airburst: a narrow far sheaf ahead and little else, so it bursts short of its target and never by
    // itself; NTM's 5.56 AP threshold negation and armour piercing
    public static final FragSpec AP = new FragSpec(GrenadeKind.AP, 100, 250, 40.0, 10.0, 16, 60F, 10F, 0.15F, 0, 0.0, -2, -2);
    // incendiary: as the airburst, weaker on a mob, and every fragment sets what it hits on fire for 4 s
    public static final FragSpec INCENDIARY = new FragSpec(GrenadeKind.INCENDIARY, 600, 200, 90.0, 6.0, 12, 15F, 0F, 0F, 80, 2.5, 1, 0);

    // the same grenade gone off by itself close to its shooter: all of it ahead, in the cone, and nothing back at them
    public FragSpec forward() {
        return new FragSpec(kind, 0, 2 * ahead, aheadDegrees, range, full, damage, threshold, piercing, igniteTicks, near, shiftBlock, shiftEntity);
    }

    public int fragments() {
        return even + ahead;
    }

    // the damage of one of the RAYS to a block it meets: together they wear as much as the whole burst is worth
    public float wear() {
        return 8 * damage / RAYS;
    }

    // what `hits` fragments in one creature do to it
    public float damage(int hits) {
        return damage * Math.min(1F, hits / (float) full);
    }

    public boolean armourPiercing() {
        return threshold > 0F || piercing > 0F;
    }

    // the wheel's armour line: a whole burst into the reference armour (AmmoStats.REF_DT/DR); NaN for the kinds without fragments
    public static float armored(@Nullable GrenadeKind kind) {
        FragSpec spec = of(kind);
        if (spec == null) return Float.NaN;
        return acup.ntmarms.AmmoStats.throughArmor(spec.damage, acup.ntmarms.AmmoStats.REF_DT, acup.ntmarms.AmmoStats.REF_DR,
                spec.threshold, spec.piercing);
    }

    // the spec of a fragment kind; null for the others (HE, smoke, the gases)
    public static @Nullable FragSpec of(@Nullable GrenadeKind kind) {
        if (kind == null) return null;
        return switch (kind) {
            case AIRBURST -> AIRBURST;
            case AP -> AP;
            case INCENDIARY -> INCENDIARY;
            default -> null;
        };
    }
}
