package acup.gunfeel;

import java.util.Map;

public class ArmorAbilitiesBase {
    protected ArmorAbilitiesBase() {}
    /** the sets' tier (balance-by-progression.md section 3), by NTM's suit; a suit not here is not cut by the tier */
    static final Map<String, Integer> TIER = Map.ofEntries(
            Map.entry("STEEL", 1), Map.entry("COBALT", 1), Map.entry("ALLOY", 1), Map.entry("TITANIUM", 1), Map.entry("TAURUN", 1),
            Map.entry("DIESEL", 3), Map.entry("T51", 3), Map.entry("DESH", 4), Map.entry("HEV", 4), Map.entry("AJR", 4), Map.entry("AJRO", 4),
            Map.entry("SECURITY", 4), Map.entry("ENVSUIT", 4), Map.entry("TRENCHMASTER", 6), Map.entry("BJ", 6), Map.entry("NCRPA", 6),
            Map.entry("BISMUTH", 6), Map.entry("SCHRABIDIUM", 7), Map.entry("CMB", 7), Map.entry("RPA", 7), Map.entry("DIGAMMA", 8),
            Map.entry("DNS", 8), Map.entry("EUPHEMIUM", 9));
    /** bismuth's abilities (owner, 2026-11-09): the highest level of each, as an amplifier (level − 1) */
    static final Map<String, Integer> BISMUTH = Map.of("speed", 2, "jump_boost", 1, "regeneration", 0);
    static final int BISMUTH_DASHES = 2;

    /** the settings, read at once */
    record Keys(boolean mobility, int strength, boolean bismuth) {
    }

    static Keys keys() {
        return new Keys(ReaimTimes.flag("abilities.mobilityCap", true), Math.round(ReaimTimes.number("abilities.strengthCap", 2F)),
                ReaimTimes.flag("abilities.bismuth", true));
    }

    static int tier(String suit) {
        return TIER.getOrDefault(suit, 0);
    }

    /**
     * the amplifier the set gives for an effect (vanilla's path: speed, jump_boost, strength, ...) instead of NTM's
     * {@code amp}
     */
    static int amplifier(String suit, String effect, int amp, Keys k) {
        if (suit.equals("BISMUTH")) {
            if (!k.bismuth()) return amp;
            Integer most = BISMUTH.get(effect);
            if (most != null) amp = Math.min(amp, most);
        } else if (k.mobility() && tier(suit) > 0) {
            boolean high = tier(suit) >= 7;
            if (effect.equals("speed")) amp = Math.min(amp, high ? 2 : 1);
            if (effect.equals("jump_boost")) amp = Math.min(amp, high ? 1 : 0);
        }
        if (k.strength() > 0 && effect.equals("strength")) amp = Math.min(amp, k.strength() - 1);
        return amp;
    }

    /** the most every boost of a set's wearer makes their pace together, times their own */
    static final double PACE = 1.35;

    /**
     * What the pace is multiplied by to leave the boosts together at {@link #PACE}: {@code added} to {@code base},
     * {@code byBase} of the game's "multiplied base" ones, {@code byTotal} the product of its "multiplied total" ones.
     * Only the boosts: whatever slows is not asked, and slows still.
     */
    static double paceCut(double base, double added, double byBase, double byTotal) {
        if (!(base > 0)) return 1;
        double pace = (1 + added / base) * (1 + byBase) * byTotal;
        return pace > PACE ? PACE / pace : 1;
    }

    static int dashes(String suit, int ntm, Keys k) {
        return suit.equals("BISMUTH") && k.bismuth() ? Math.min(ntm, BISMUTH_DASHES) : ntm;
    }

    /** a gun's thermal sight sees players as this tier's sets do */
    public static final int GUN_SIGHT_TIER = 8;

    /** the thermal vision of a set of {@code tier} shows a player {@code dist} blocks away it {@code sees} or not */
    public static boolean thermalShows(String mode, int tier, double dist, double range, boolean sees) {
        if (mode.equals("all")) return true;
        if (mode.equals("off")) return false;
        return tier >= 8 && dist <= range && sees;
    }

    /** VATS shows players' health bars only as in NTM */
    public static boolean vatsShows(String mode) {
        return mode.equals("all");
    }

    public interface Sight<V, E> {
        boolean player(E entity);
        double distance(V viewer, E entity);
        boolean sees(V viewer, E entity);
    }

    public static <V, E> boolean thermalKeeps(String mode, double range, int tier, V viewer, E ent, Sight<V, E> sight) {
        if (!sight.player(ent) || mode.equals("all")) return true;
        if (mode.equals("off") || tier < 8) return false;
        double dist = sight.distance(viewer, ent);
        return thermalShows(mode, tier, dist, range, dist <= range && sight.sees(viewer, ent));
    }

    public static String espModeNow() {
        return ReaimTimes.text("abilities.esp.players", "tier8").trim().toLowerCase(java.util.Locale.ROOT);
    }

    public static double espRangeNow() {
        return ReaimTimes.number("abilities.esp.playerRange", 16F);
    }

}
