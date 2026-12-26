package acup.gunfeel;

/** What a hit on a player is to the one balance: the column of the armour it meets ({@link HurtRule}). */
public enum HurtKind {
    BULLET, BEAM, BLAST, FIRE, SHOCK, MELEE,
    /** poison, potions, magic: the armour's middle, none of its strong or weak sides */
    ALL,
    /** a fall: the set's own share of it and nothing else */
    FALL
}
