package acup.ntmarms;

/**
 * How much a turret has taken, without the game: NTM's have no health, a bullet does nothing to them and any blast that
 * breaks their block takes them whole. Here each stands as much of NTM's damage as the balance's table says
 * ({@code turrethp}); one the table does not name (the artillery, the HIMARS) has none and stays NTM's.
 *
 * <p>What is kept is what it has lost, not what is left: the table may change between two loads of a world. It neither
 * mends nor wears by itself, with power or without.
 *
 * @param whole what a sound one stands, in NTM's damage
 * @param lost what it has taken since it was sound
 * @param hitAt the game tick of the last hit, {@link #NEVER}: none
 */
public record TurretHealth(double whole, double lost, long hitAt) {
    public static final long NEVER = Long.MIN_VALUE;

    /** What strikes it. */
    public enum How {
        /** a bullet, a pellet, a beam, a HEAT round's jet; any other round that blows up brings its blast alone */
        SHOT,
        /** a blow of the hand or of what it holds */
        BLOW,
        /** a blast, by what NTM's brings at the turret's nearest point */
        BLAST
    }

    /** what the state looks like from afar */
    public enum Look {
        SOUND, SMOKING, SPARKING
    }

    // the steel of its housing, NTM's threshold and resistance: the balance's fights were counted with these
    private static final double THRESHOLD = 2, RESISTANCE = 0.2;
    /** a bullet too weak for the housing still brings this share, as on a mob */
    private static final double LEAST = 0.2;
    /** a sword is made for flesh */
    private static final double BLOW = 0.3;

    /** a HEAT round's jet, in the round's damages: as NTM has it on a creature it hits; NTM's own never strikes a block */
    public static final double JET = 3;

    /** the share of the whole one mending gives back */
    private static final double MENDED = 0.25;
    /** the plates of steel one mending takes */
    public static final int PLATES = 4;
    /** the ticks without a hit before it can be mended: under fire one with a torch would hold it for ever */
    public static final int QUIET = 200;

    public TurretHealth {
        if (!(whole > 0) || !(lost >= 0)) throw new IllegalArgumentException("a turret of " + whole + " that lost " + lost);
        lost = Math.min(lost, whole);
    }

    /** What a sound {@code turret} stands (NTM's name of it), 0: the balance gives it no health. A ruin has a line of its own. */
    public static double whole(HurtNumbers numbers, String turret) {
        if (!TurretNames.known(turret)) return 0;
        double[] row = numbers.row("turrethp", TurretNames.block(turret));
        return row == null || row.length == 0 || !(row[0] > 0) ? 0 : row[0];
    }

    public static TurretHealth sound(double whole) {
        return new TurretHealth(whole, 0, NEVER);
    }

    /**
     * One read from a world or an item. It stands there, so something is left of it, however little the table gives it
     * now; what cannot be read is no damage.
     */
    public static TurretHealth standing(double whole, double lost, long hitAt) {
        return new TurretHealth(whole, lost > 0 ? Math.min(lost, whole * 0.99) : 0, hitAt);
    }

    /**
     * What a hit of {@code damage} (NTM's) takes. The round's piercing is not asked: the balance's fights were counted
     * without it, and an armour-piercing round is ahead by its damage already.
     */
    public static double taken(How how, double damage) {
        if (!(damage > 0)) return 0;
        return switch (how) {
            case BLOW -> damage * BLOW;
            case BLAST -> damage;
            case SHOT -> Math.max(LEAST * damage, (damage - THRESHOLD) * (1 - RESISTANCE));
        };
    }

    /** after a hit that took {@code taken} at the game tick {@code now} */
    public TurretHealth hit(double taken, long now) {
        return taken > 0 ? new TurretHealth(whole, lost + taken, now) : this;
    }

    public boolean broken() {
        return lost >= whole;
    }

    public boolean hurt() {
        return lost > 0;
    }

    /** the ticks still to pass before it can be mended, 0: none */
    public int quiet(long now) {
        // a hit from the future is another world's clock: the turret came with a structure or a copied save
        if (hitAt == NEVER || hitAt > now) return 0;
        return (int) Math.max(0, QUIET - (now - hitAt));
    }

    /** whether {@code turret} can be mended at all: a ruin stands as it was found */
    public static boolean mends(String turret) {
        return !TurretNames.ruin(turret);
    }

    public boolean mendable(long now) {
        return hurt() && !broken() && quiet(now) == 0;
    }

    public TurretHealth mend() {
        double left = lost - whole * MENDED;
        // the last quarter's rounding is no damage
        return new TurretHealth(whole, left > whole * 1e-6 ? left : 0, hitAt);
    }

    /** as told to a player: one that stands never shows 0, one that is hurt never shows the whole */
    public int shownLeft() {
        if (broken()) return 0;
        int left = (int) Math.ceil(whole - lost), all = shownWhole();
        return Math.max(1, hurt() ? Math.min(left, all - 1) : all);
    }

    public int shownWhole() {
        return (int) Math.max(1, Math.round(whole));
    }

    public Look look() {
        double left = 1 - lost / whole;
        return left > 0.5 ? Look.SOUND : left > 0.25 ? Look.SMOKING : Look.SPARKING;
    }
}
