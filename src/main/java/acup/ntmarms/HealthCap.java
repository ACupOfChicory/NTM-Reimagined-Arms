package acup.ntmarms;

/** An attribute whose added points are held to a most (MixinHealthCap): hearts and the like, yellow hearts (HealFight). */
public interface HealthCap {
    /** all the points added to the base together are no more than {@code most}; NaN: as many as there are */
    void ntmarms$cap(double most);

    /** what {@code points} of them come to (HealRule) */
    static double eased(double points, double most) {
        return HealRule.eased(points, most);
    }
}
