package acup.gunfeel;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.HurtDoorBase.Strike;
import acup.gunfeel.HurtNumbers.ArmorSet;
import acup.gunfeel.HurtNumbers.Blade;
import acup.gunfeel.HurtNumbers.Facts;
import acup.gunfeel.HurtNumbers.Force;
import acup.gunfeel.HurtNumbers.Guard;
import acup.gunfeel.HurtNumbers.Once;
import acup.gunfeel.HurtNumbers.Part;
import acup.gunfeel.HurtNumbers.Shot;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.Hurts;

/**
 * The balance's rule at the one door: what a player was hurt with ({@link HurtWhat}) gets its line of the table
 * ({@link HurtNumbers}), what they wear is a set of the table, and {@link HurtRule} gives the health.
 *
 * <p>NTM's damage that came is only a share of the line's: a pellet of a press, what a wall or the distance to a blast's
 * middle left. How much of the press it is, is all it says; the health a press takes is the table's.
 */
final class HurtDoorRule implements HurtDoorBase.Rule {
    /** One piece worn: its item's name without the namespace, and what the game says of it (for a set of no line). */
    record Piece(String item, Guard guard) {
    }

    /**
     * What a player wears against a hurt. {@code whole}: NTM's own check has the pieces as one set, its charge aside;
     * {@code on}: nothing worn wants a charge it has not; {@code protection} and the three after it: the levels of the
     * enchantment on the four pieces together.
     */
    record Worn(@Nullable Piece head, @Nullable Piece chest, @Nullable Piece legs, @Nullable Piece feet, boolean whole, boolean on, boolean flying,
            int protection, int projectile, int blast, int fire, List<String> inserts) {
        static final Worn NOTHING = new Worn(null, null, null, null, false, true, false, 0, 0, 0, 0, List.of());
    }

    /** the version's side of it: each read is of the hurt under way */
    interface Reads {
        HurtWhat.Clues clues(Object hurt, float arrived);

        /** Hurts' questions */
        boolean is(Object hurt, int what);

        /** blocks from the one behind the hurt to {@code target}; 0 for nobody */
        double blocks(Body target, Object hurt);

        /** how far the striker's hand is ready for a full blow, 0..1; 1 when it is no blow of a player's hand */
        double swing(Object hurt);

        /** whether the item dealing the hurt has its charge; true for one that needs none */
        boolean powered(Object hurt);

        /** the player behind the hurt, or null */
        @Nullable Body owner(Object hurt);

        Worn worn(Body player);

        /** an electric shock holds {@code player}'s set now (SuitStates) */
        boolean shocked(Body player);

        /** the acid's corrosion of what {@code target} wears, 0 to GasRules.ACID_K_MAX */
        double corrosion(Body target);

        /** {@code target} has lost something to a hurt: {@code shocks} its set, {@code attack}: by one who strikes */
        void struck(Body target, boolean shocks, boolean attack);

        /** the bullet or the beam that hurts or is going off, or null */
        @Nullable Object round(Object hurt);

        /** what the cover of {@code target} leaves of the blast under way, where NTM's damage of it does not say so; else 1 */
        double uncovered(Body target);

        /** what is left of a fall by the inserts made against falls alone (NTM's pads) */
        float pads(Body target, Object hurt);
    }

    private final Reads reads;
    private final Supplier<HurtNumbers> numbers;

    HurtDoorRule(Reads reads, HurtNumbers numbers) {
        this(reads, () -> numbers);
    }

    /** {@code numbers}: asked at each hit, a server's may change (HurtNumbers.get) */
    HurtDoorRule(Reads reads, Supplier<HurtNumbers> numbers) {
        this.reads = reads;
        this.numbers = numbers;
    }

    /** What a hurt brings: {@code share} of {@code force}; {@code world}: nobody's, its force is what has come. */
    private record Brought(Force force, double share, boolean world) {
        static final Brought NOTHING = new Brought(new Force(0, 0, 0, 1, HurtKind.ALL), 0, false);

        static Brought of(Force force, double share) {
            return new Brought(force, share, false);
        }
    }

    @Override
    public float health(Body target, Object hurt, float arrived, Part part, @Nullable Strike strike) {
        if (!(arrived > 0F)) return 0F;
        HurtNumbers n = numbers.get();
        HurtWhat.Clues clues = reads.clues(hurt, arrived);
        Brought b = brought(HurtWhat.of(clues, strike), clues, target, hurt, arrived, part, strike);
        if (!(b.share > 0) || !(b.force.hp() > 0)) return 0F;
        HurtKind kind = b.force.kind();
        Worn worn = reads.worn(target);
        ArmorSet set = set(n, worn);
        int own = switch (kind) {
            case BULLET -> worn.projectile();
            case BLAST -> worn.blast();
            case FIRE -> worn.fire();
            default -> 0;
        };
        double extra = HurtRule.extra(n, set, kind, worn.protection(), own, target.effectAmplifier(Body.EFFECT_RESISTANCE) + 1, worn.inserts());
        boolean shocked = reads.shocked(target);
        double uncovered = reads.uncovered(target), left = HurtRule.uncorroded(n, set, reads.corrosion(target));
        if (b.world) {
            double hp = HurtRule.world(n, kind, b.force.hp() * uncovered, set, worn.on(), shocked, left, extra);
            return (float) (kind == HurtKind.FALL ? hp * reads.pads(target, hurt) : hp);
        }
        return (float) HurtRule.hurt(n, b.force, b.share * uncovered, set, worn.on(), worn.flying(), shocked, left, extra);
    }

    /** the share of its protection {@code player}'s set has lost to corrosion {@code k} */
    double corroded(Body player, double k) {
        HurtNumbers n = numbers.get();
        return 1 - HurtRule.uncorroded(n, set(n, reads.worn(player)), k);
    }

    @Override
    public HurtCapRule.@Nullable Cap own(Body target) {
        Worn worn = reads.worn(target);
        var apex = worn.whole() && worn.on() && !reads.shocked(target) ? set(numbers.get(), worn).apex() : null;
        return apex == null ? null : new HurtCapRule.Cap(apex.capHp(), apex.capTicks());
    }

    @Override
    public HurtWhat what(Object hurt, @Nullable Strike strike) {
        return HurtWhat.of(reads.clues(hurt, 0F), strike);
    }

    @Override
    public boolean powered(Object hurt) {
        return reads.powered(hurt);
    }

    @Override
    public void struck(Body target, boolean shocks, boolean attack) {
        reads.struck(target, shocks, attack);
    }

    private Brought brought(HurtWhat what, HurtWhat.Clues clues, Body target, Object hurt, float arrived, Part part, @Nullable Strike strike) {
        HurtNumbers n = numbers.get();
        Facts facts = new Facts(null, arrived, 0);
        switch (what.of()) {
            case SHOT -> {
                Shot shot = n.shot(what.name(), what.ammo(), facts);
                double share = shotShare(shot, what, arrived, reads.blocks(target, hurt), n.part(part));
                if (!what.blast() && what.name().equals("gl54")) share = HurtBurst.left(target, share);
                // the line is a hit in the body: the part a shell has met counts on what is left of it
                if (what.name().equals(SHEDS)) {
                    double body = shotShare(shot, what, arrived, reads.blocks(target, hurt), 1);
                    share = body > 0 ? share / body * HurtBurst.left(reads.round(hurt), target, body) : 0;
                }
                if (what.mob()) share *= n.gunMob();
                else share *= boost(n, hurt, false);
                return Brought.of(force(shot, what, arrived), share);
            }
            case TURRET -> {
                // a turret aims at the body and shoots as far as it sees
                Shot shot = n.turret(what.name(), what.ammo(), facts);
                float counted = TurretNames.counted(n, what.name(), arrived);
                return Brought.of(force(shot, what, counted), shotShare(shot, what, counted, 0, 1));
            }
            case BLADE -> {
                if (SECOND.contains(String.valueOf(clues.type()))) return Brought.NOTHING;
                Blade blade = n.blade(what.name(), facts);
                return Brought.of(blade.force(), blow(n, blade, clues.type(), arrived, reads.swing(hurt)) * boost(n, hurt, true));
            }
            case ONCE -> {
                Once once = n.once(what.name(), facts);
                return Brought.of(once.force(), what.blast() ? blastShare(once, arrived) : once.force().share(arrived));
            }
            case MAGIC -> {
                Force f = n.magic(what.name(), facts);
                return Brought.of(f, f.share(arrived));
            }
            case BURN -> {
                return Brought.of(n.burn(what.name()), strike == null ? 1 : strike.share());
            }
            case MOB -> {
                return Brought.of(n.mob(what.name()).force(arrived, mobKind(hurt, clues, what)), 1);
            }
            case WORLD -> {
                // a blast nobody owns up to may be a bomb the table has: the log says which to name
                if (what.untold()) HurtMisses.note("not told", what, clues);
                return new Brought(new Force(arrived, arrived, 0, 1, kind(hurt, clues.type(), HurtKind.MELEE)), 1, true);
            }
            default -> {
                HurtMisses.note("not told", what, clues);
                // the thing of the table nearest to it by damage, whole
                if (what.blast()) return Brought.of(n.once("untold " + what.name(), facts).force(), 1);
                Shot near = n.shot("untold " + what.name(), "-", facts);
                return Brought.of(near.hit() != null ? near.hit() : near.blast(), 1);
            }
        }
    }

    // ---------------------------------------------------------------- shares

    /** the gun whose beam lets shells out: the two are one shot (HurtBurst) */
    private static final String SHEDS = "autoshotgun_shredder";

    // NTM's damage in the middle of the blast alone, of those whose line has the fragments or bomblets with it
    private static final Map<String, Double> ALONE = Map.of("grenade_frag", 25.0, "grenade_cluster", 15.0, "grenade_cluster_heavy", 15.0, "mine_shrap", 7.5);

    static double blastShare(Once once, double arrived) {
        double whole = once.force().ntm(), alone = ALONE.getOrDefault(once.item(), whole);
        // the same place in the blast by its own damage, and of the line its own part
        return whole > 0 ? once.blastShare(Math.min(1, arrived / alone) * whole) * alone / whole : once.blastShare(arrived);
    }

    /**
     * a shaped charge's jet: NTM hurts the one it has met with it by the same type as the blast, three times as strong. The
     * blast itself never brings more than its middle, a gun's mods included
     */
    private static boolean jet(Shot shot, HurtWhat what, float arrived) {
        return what.blast() && shot.hit() != null && shot.blast() != null && shot.hit().kind() == HurtKind.BLAST
                && arrived * shot.blasts() > 2 * shot.blast().ntm();
    }

    private static Force force(Shot shot, HurtWhat what, float arrived) {
        if (jet(shot, what, arrived)) return shot.hit();
        if (what.blast()) return shot.blast() != null ? shot.blast() : shot.hit();
        return shot.hit() != null ? shot.hit() : shot.blast();
    }

    private static double shotShare(Shot shot, HurtWhat what, float arrived, double blocks, double part) {
        // a Tesla Cannon's bolt is a blast by its shape alone: it grows weaker on its way like a bullet
        boolean bolt = shot.blast() != null && shot.blast().kind() == HurtKind.SHOCK;
        if (jet(shot, what, arrived)) return Math.min(1, shot.hit().share(arrived)) * shot.reach(blocks);
        if (what.blast() && shot.blast() != null) return shot.blastShare(arrived) * (shot.shell() || bolt ? shot.reach(blocks) : 1);
        if (shot.hit() != null) return shot.hit().share(arrived) * shot.reach(blocks) * (what.blast() ? 1 : part);
        // The round's strength is its blast's. A fragment of a grenade is a piece of it, and so is the bolt that springs from
        // the Tesla Cannon's target to the next one; the body of a shell or a rocket is not
        if (bolt) return shot.blast().share(arrived) * shot.reach(blocks);
        return what.name().equals("gl54") ? shot.blast().share(arrived) : 0;
    }

    /** NTM's second hurt of the same blow (its Vampire, Halve, Instant Kill, Gavel): the table's blow has it all */
    private static final Set<String> SECOND = Set.of("hbm:health_drain");

    // the share of a full blow
    static double blow(HurtNumbers n, Blade blade, @Nullable String type, float arrived, double swing) {
        // the mace counts its fall and the spear its charge: no more blows than the table lets them
        if (blade.most() > 1 || "minecraft:spear".equals(type)) return blade.share(arrived);
        if ("minecraft:trident".equals(type)) return Math.min(1, blade.share(arrived));
        // the game's own share of a blow struck too soon; what has come above it is a critical, Sharpness and Strength
        double s = Math.max(0, Math.min(1, swing)), weak = 0.2 + 0.8 * s * s, full = blade.force().ntm();
        return full > 0 ? weak * HurtRule.strong(n, arrived / (full * weak)) : weak;
    }

    private double boost(HurtNumbers n, Object hurt, boolean blade) {
        Body owner = reads.owner(hurt);
        if (owner == null) return 1;
        Worn worn = reads.worn(owner);
        return worn.whole() ? HurtRule.boost(set(n, worn), worn.on(), reads.shocked(owner), blade) : 1;
    }

    // ---------------------------------------------------------------- kinds

    private static final Set<String> SHOCKS = Set.of("hbm:electric", "hbm:electricity", "hbm:electrified", "minecraft:lightning_bolt");
    private static final Set<String> BEAMS = Set.of("hbm:laser", "hbm:plasma", "hbm:subatomic", "hbm:microwave", "hbm:tau", "hbm:combine", "hbm:ams", "hbm:ams_core");
    // what burns or pricks without the game's tag of a fire
    private static final Set<String> FIRES = Set.of("hbm:flamethrower", "minecraft:cactus", "minecraft:sweet_berry_bush", "minecraft:freeze", "hbm:ice", "hbm:boil");
    private static final Set<String> BULLETS = Set.of("minecraft:arrow", "minecraft:mob_projectile", "minecraft:spit", "minecraft:thrown", "minecraft:trident",
            "hbm:physical", "hbm:revolver_bullet", "hbm:shrapnel", "hbm:lethal_projectile", "hbm:emplacer",
            // the RAD Beast's strike from afar: any other radiation is PAST the door
            "hbm:radiation");
    // no armour is made against these: its middle
    private static final Set<String> INSIDE = Set.of("minecraft:magic", "minecraft:indirect_magic", "minecraft:wither", "minecraft:dragon_breath",
            "minecraft:sonic_boom", "minecraft:wither_skull", "hbm:taint", "hbm:euthanized", "hbm:acid", "hbm:acid_player", "hbm:mud_poisoning", "hbm:blackhole",
            "hbm:suicide", "hbm:bang", "hbm:tau_blast", "hbm:euthanized_self", "hbm:euthanized_self_2");

    /** the column of the armour a hurt of no weapon's meets; {@code other}: of a type nothing is known of */
    private HurtKind kind(Object hurt, @Nullable String type, HurtKind other) {
        if (reads.is(hurt, Hurts.FALL)) return HurtKind.FALL;
        if (type != null && INSIDE.contains(type)) return HurtKind.ALL;
        if (reads.is(hurt, Hurts.EXPLOSION)) return HurtKind.BLAST;
        if (reads.is(hurt, Hurts.FIRE)) return HurtKind.FIRE;
        if (type == null) return other;
        return SHOCKS.contains(type) ? HurtKind.SHOCK : BEAMS.contains(type) ? HurtKind.BEAM : FIRES.contains(type) ? HurtKind.FIRE
                : BULLETS.contains(type) ? HurtKind.BULLET : other;
    }

    private HurtKind mobKind(Object hurt, HurtWhat.Clues clues, HurtWhat what) {
        if (what.blast()) return HurtKind.BLAST;
        HurtKind kind = kind(hurt, clues.type(), HurtKind.MELEE);
        // a mob does not strike with a fall
        return kind == HurtKind.FALL ? HurtKind.MELEE : kind;
    }

    // ---------------------------------------------------------------- the set worn

    // NTM's and the game's names of a piece; the Black Jack plate with its jetpack is of the same set
    /** the table's set for what is worn */
    static ArmorSet set(HurtNumbers n, Worn w) {
        String head = name(w.head()), chest = name(w.chest()), legs = name(w.legs()), feet = name(w.feet());
        // NTM's own check knows sets of three pieces and pieces that stand for another's
        if (chest != null && (w.whole() || chest.equals(head) && chest.equals(legs) && chest.equals(feet))) return n.set(chest, w.chest().guard());
        return n.mixed(piece(n, head, w.head()), piece(n, chest, w.chest()), piece(n, legs, w.legs()), piece(n, feet, w.feet()));
    }

    // null for a hat, a gas mask, a jetpack: no name of a set and no armour of its own
    private static @Nullable String name(@Nullable Piece p) {
        if (p == null) return null;
        String set = HurtNumbers.setName(p.item());
        if (set != null) return set;
        Guard g = p.guard();
        return g.points() > 0 || g.toughness() > 0 || g.dt() > 0 || g.dr() > 0 ? p.item() : null;
    }

    private static @Nullable ArmorSet piece(HurtNumbers n, @Nullable String set, @Nullable Piece p) {
        return set == null || p == null ? null : n.set(set, p.guard());
    }
}
