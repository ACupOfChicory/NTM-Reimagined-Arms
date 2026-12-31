package acup.ntmarms.host;

/**
 * NTM's grenades as the AI reads them: the shell a grenade launcher in the hand fires, the frag's throw, and a live
 * grenade's numbers in flight. A version without them, and core's own tests, get {@link #NONE}: no grenade.
 */
public interface NtmGrenades {
    /**
     * 26.2: AiGrenadier.shell in the main hand, its velocity, gravity and expires into {@code into}; false with no
     * grenade, {@code into} left as it was.
     */
    boolean grenadeShell(Body holder, Shell into);

    /** 26.2: EnumGrenadeShell.FRAG.getYeetForce. */
    double fragForce();

    /** 26.2: EnumGrenadeShell.FRAG.getBounce. */
    double fragBounce();

    /**
     * How a grenade leaves a block it hits. False (26.2): it goes on that tick by the speed it came with. True (NTM
     * 1.7.10, EntityThrowableNT): by the speed the bounce gave it, its box stopped by the blocks round it.
     */
    default boolean reflects() { return false; }

    /** Live flight families, independent of whether the AI runs from them. */
    int OTHER = 0, BOUNCY = 1, MK4 = 2, UNIVERSAL = 3;
    int FUZE_S3 = 0, FUZE_S7 = 1, FUZE_S15 = 2, FUZE_IMPACT = 3;

    int liveKind(Body p);
    int grenadeMaxTimer(Body p);
    double grenadeBounce(Body p);
    /** Unknown fuze: -1, handled by the flight's default branch. */
    int grenadeFuze(Body p);
    int grenadeTimer(Body p);
    boolean grenadeGlue(Body p);
    /** False for null config, leaving into untouched. */
    boolean mk4Config(Body p, Shell into);
    double mk4Accel(Body p);

    /** No grenades. */
    NtmGrenades NONE = new NtmGrenades() {
        @Override
        public boolean grenadeShell(Body holder, Shell into) {
            return false;
        }

        @Override public double fragForce() { return 0; }
        @Override public double fragBounce() { return 0; }
        @Override public int liveKind(Body p) { return OTHER; }
        @Override public int grenadeMaxTimer(Body p) { return 0; }
        @Override public double grenadeBounce(Body p) { return 0; }
        @Override public int grenadeFuze(Body p) { return -1; }
        @Override public int grenadeTimer(Body p) { return 0; }
        @Override public boolean grenadeGlue(Body p) { return false; }
        @Override public boolean mk4Config(Body p, Shell into) { return false; }
        @Override public double mk4Accel(Body p) { return 0; }
    };
}
