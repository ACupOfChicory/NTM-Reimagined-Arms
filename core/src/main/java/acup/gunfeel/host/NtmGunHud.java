package acup.gunfeel.host;

/**
 * What the ammo menu and the corner HUD read of NTM's guns in a living body's hand, as {@link NtmGuns} reads it (the
 * stack in that hand now, the port keeps nothing). A version without them, and core's own tests, get {@link #NONE}: no
 * gun in any hand.
 */
public interface NtmGunHud {
    /**
     * The ammo menu's {@link NtmGuns#rounds}, its own read (AMMO_CHOICE's; the kit's is MOB_AI's): the same rounds of the first
     * magazine into {@code out}, how many; -1 with no gun or no magazine, {@link #ROUNDS_GL54} for the GL-54's (its
     * magazines hold the grenades, the menu's entries for them are 26.2's). Not caught, as the menu never caught it.
     */
    int menuRounds(Body holder, int hand, int[] out);

    /** {@link #menuRounds}'s answer for the GL-54's magazine */
    int ROUNDS_GL54 = -2;

    /**
     * Rounds of this one ({@link RoundTable} number) the holder carries (its inventory and its ammo bags; 0 for a
     * holder with no inventory, a mob), {@link #INFINITE_ROUNDS} where an infinite bag holds it.
     */
    int reserve(Body holder, int round);

    /** {@link #reserve}'s answer for an infinite bag */
    int INFINITE_ROUNDS = -1;

    /**
     * The type of its first magazine ({@link RoundTable} number) as NTM gives it with the holder's inventory (a
     * player's; none for a mob): the round loaded, or for a magazine not locked the first the inventory holds; 0 for
     * none, no magazine or a type that is no bullet. The magazine is found once. Not caught.
     */
    int loadedRound(Body holder, int hand);

    /** {@link #choiceStats}'s places, read in this order: the gun's wear and durability, the receiver's damage and split */
    int C_WEAR = 0, C_DURABILITY = 1, C_BASE_DAMAGE = 2, C_SPLIT = 3, C_COUNT = 4;

    /**
     * The gun's numbers for the ammo menu's figures into {@code out} ({@link #C_COUNT} long), config 0 and receiver 0
     * found once; false with no gun, one with no config, or where NTM threw on the way (out then as far as it got).
     */
    boolean choiceStats(Body holder, int hand, float[] out);

    /** {@link #roundStats}'s places */
    int S_DAMAGE_MULT = 0, S_PROJECTILES_MIN = 1, S_PROJECTILES_MAX = 2, S_HEADSHOT_MULT = 3, S_THRESHOLD_NEGATION = 4,
            S_ARMOR_PIERCING = 5, S_COUNT = 6;

    /** The round's numbers ({@link RoundTable} number) for the ammo menu's figures into {@code out} ({@link #S_COUNT} long). */
    void roundStats(int round, float[] out);

    /** {@link #hudBlocks}'s kinds of a block: the GL-54's, a magazine of single rounds of one type, a belt off an infinite bag, another */
    int HUD_GL54 = 0, HUD_SINGLE = 1, HUD_BELT_INFINITE = 2, HUD_OTHER = 3;

    /**
     * {@link #hudBlocks}'s places in a block: its ints (kind, rounds in it, its capacity, the rounds it may yet load or
     * {@link #INFINITE_ROUNDS}, the ammo lock 1 or 0), floats (the config's wear, its durability), objects (the icon, a
     * version's own; the GL-54's {@code acup.gunfeel.gl54.Gl54Hud.Model}) and its one text (NTM's own words for another)
     */
    int H_KIND = 0, H_AMOUNT = 1, H_CAPACITY = 2, H_RESERVE = 3, H_LOCKED = 4, H_INTS = 5;
    int H_WEAR = 0, H_DURABILITY = 1, H_FLOATS = 2;
    int H_ICON = 0, H_GL54 = 1, H_OBJECTS = 2;

    /**
     * The corner HUD's blocks, read once a frame: one per magazine, configs from the last down, each config's receivers
     * from the last down, a receiver with no magazine skipped (its magazine found once). Each is read in the HUD's own
     * order (wear, durability, the icon, its kind's numbers, the lock) into its places, block i at i x H_INTS, i x
     * H_FLOATS, i x H_OBJECTS and i of {@code texts}; what a kind has no number for is left as it was. Gives how many
     * blocks there are: more than {@code texts} holds are counted, not read past the magazine. Not caught.
     */
    int hudBlocks(Body holder, int hand, int[] ints, float[] floats, Object[] objects, String[] texts);

    /** No guns. */
    NtmGunHud NONE = new NtmGunHud() {
        @Override
        public int menuRounds(Body holder, int hand, int[] out) {
            return -1;
        }

        @Override
        public int hudBlocks(Body holder, int hand, int[] ints, float[] floats, Object[] objects, String[] texts) {
            return 0;
        }

        @Override
        public int reserve(Body holder, int round) {
            return 0;
        }

        @Override
        public int loadedRound(Body holder, int hand) {
            return 0;
        }

        @Override
        public boolean choiceStats(Body holder, int hand, float[] out) {
            return false;
        }

        @Override
        public void roundStats(int round, float[] out) {
            throw new IllegalStateException("no round");
        }
    };
}
