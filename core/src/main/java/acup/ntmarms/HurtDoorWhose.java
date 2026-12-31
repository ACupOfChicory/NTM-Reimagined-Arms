package acup.ntmarms;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.HurtFires.Behind;
import acup.ntmarms.host.Body;
import acup.ntmarms.host.CapNow;
import acup.ntmarms.host.NtmBullets;

/**
 * Whose a hurt at the door is where NTM's source of it does not say: who set off the blast, let the fragments out, lit
 * the fire. The version tells of the game's own things as they happen (a bullet strikes, a thing comes into the world, a
 * mob goes off) and asks nothing else of them than a {@link Body}.
 */
class HurtDoorWhose extends HurtDoorBase {
    HurtDoorWhose() {
    }

    private static volatile Rule rule = ARRIVED;

    /** the rule of the hurts at the door, by the version that has all of the door's hooks */
    static void ruled(Rule by) {
        rule = by;
    }

    static Rule rule() {
        return rule;
    }

    // ---------------------------------------------------------------- the hurt itself

    /**
     * The marked hurt of {@code target} is about to be taken: what it takes after the caps, which may be more than has come
     * (HurtCapRule.Cut); what the shield is spared is given back. {@code round}: the bullet or the beam behind it, or null.
     */
    static HurtCapRule.Cut taken(Mark mark, Body target, UUID id, long now, float damage, @Nullable Object round) {
        return taken(mark, target, id, now, damage, round, Port.CAP, Port.BULLETS);
    }

    static HurtCapRule.Cut taken(Mark mark, Body target, UUID id, long now, float damage, @Nullable Object round, CapNow cap, NtmBullets bullets) {
        var cut = leave(mark, id, mark.capped ? rule.own(target) : null, press(round, now, bullets), now, damage);
        if (cut.shield() > 0F && target.player()) cap.withShield(target, (props, shield) -> new CapNow.ShieldBack<>(null, true, cut.shield()));
        // after the cap: the hurt that shocks still meets the whole set
        if (damage > 0F) rule.struck(target, mark.shocks, mark.capped);
        return cut;
    }

    /** the press {@code round} is of; null: no round, or nobody known has fired it (a turret's shell is a strike of its own) */
    private static HurtCapRule.@Nullable Press press(@Nullable Object round, long now, NtmBullets bullets) {
        Body shooter = round == null ? null : bullets.shooter(round);
        if (shooter == null) return null;
        DamageCapBase.Shot shot = DamageCapBase.shotOf(round);
        // a beam strikes in the tick it is fired, before it has come into the world
        return new HurtCapRule.Press(shooter.uuid(), shot == null ? now : shot.tick());
    }

    /** the living one behind a hurt NTM's source names {@code by} and {@code direct} of; {@code blast}: it is one */
    static @Nullable Body striker(@Nullable Object by, @Nullable Object direct, BooleanSupplier blast) {
        return striker(by, direct, blast, Port.BULLETS);
    }

    static @Nullable Body striker(@Nullable Object by, @Nullable Object direct, BooleanSupplier blast, NtmBullets bullets) {
        Body body = bullets.shooter(by);
        if (body == null) body = bullets.shooter(direct);
        if (body != null || by != null || direct != null) return body;
        // a round's wave hurts long after its impact
        Strike strike = strikeNow();
        if (strike != null && strike.behind() != null && strike.what() != null && strike.what().of() == HurtWhat.Of.SHOT) return strike.behind().body();
        // the nuclear .50's blast, as a mine's, names nobody, but it is of the bullet going off
        Object bullet = ExplosiveDamageBase.bulletNow();
        return bullet != null && blast.getAsBoolean() ? bullets.shooter(bullet) : null;
    }

    /** the gun and the round of a hurt of NTM's {@code source}, or null; a Tesla Cannon's blast is of the beam that strikes */
    static @Nullable String shotOf(Object source) {
        return shotOf(source, BalanceFinalBase.ShotsPort.READS);
    }

    static @Nullable String shotOf(Object source, acup.ntmarms.host.FinalShots reads) {
        String pair = BalanceFinalBase.firedAs(source, reads);
        return pair == null && reads.vnt() ? BalanceFinalBase.pairOf(BEAM.get()) : pair;
    }

    // ---------------------------------------------------------------- who is behind it

    /** whoever is behind a hurt that has come through the door: of whom its fires are */
    static Behind behind(Mark mark, Asked hurt) {
        if (hurt.turret()) return Behind.TURRET;
        Body striker = hurt.strikerBody();
        return striker != null ? Behind.of(striker) : mark.behind != null ? mark.behind : Behind.THING;
    }

    /** a fire's or a flame's, told by the shooter's id alone: below 0 a turret's; {@code living}: the one of that id, or null */
    static Behind behind(int shooter, @Nullable Body living) {
        return shooter < 0 ? Behind.TURRET : living != null ? Behind.of(living) : Behind.THING;
    }

    /** whoever fired {@code bullet}, or has let it out */
    static Behind behind(Object bullet) {
        return behind(bullet, Port.BULLETS);
    }

    static Behind behind(Object bullet, NtmBullets bullets) {
        if (BalanceFinalBase.turretsNow(bullet)) return Behind.TURRET;
        Strike strike = strikeOf(bullet);
        if (strike != null && strike.behind() != null) return strike.behind();
        Body striker = bullets.shooter(bullet);
        return striker == null ? Behind.THING : Behind.of(striker);
    }

    /** whoever's shot or blast is under way, or null */
    static @Nullable Behind behindNow(NtmBullets bullets) {
        Strike strike = strikeNow();
        if (strike != null) return strike.behind() != null ? strike.behind() : strike.attack() ? Behind.THING : null;
        Object bullet = ExplosiveDamageBase.bulletNow();
        if (bullet != null) return behind(bullet, bullets);
        return BalanceFinalBase.turretsNow(null) ? Behind.TURRET : null;
    }

    // ---------------------------------------------------------------- what goes off, and what it lets out

    /** All the hurts of {@code blast} and all it lets out are {@code what}'s, {@code by} behind it or null; the cap holds it whoever has set it. */
    static void strikes(HurtWhat what, @Nullable Body by, Runnable blast) {
        if (on()) during(new Strike(what, true, 1, null, by == null ? null : Behind.of(by)), blast);
        else blast.run();
    }

    /** {@code item} goes off: all its blast hurts and all it lets out is its own, and the cap holds it whoever has set it */
    public static void goesOff(String item, Runnable blast) {
        strikes(HurtWhat.once(item), null, blast);
    }

    /** a rocket of the NCRPA suit of {@code owner}, or of nobody known, unless the last one has only just left it */
    static void shoulderRocket(@Nullable Body owner, long now, Runnable shot) {
        if (owner != null && on() && HurtPause.shoulderHeld(owner.uuid(), now)) return;
        strikes(HurtWhat.once(HurtWhat.SHOULDER_ROCKET), owner, shot);
    }

    /** {@code thing}, let out by a strike, hurts from its own code: the source it makes names nobody */
    public static void ofLetOut(Object thing, Runnable hurts) {
        Strike strike = strikeOf(thing);
        if (strike == null) hurts.run();
        else during(strike, hurts);
    }

    /**
     * {@code thing} has come into the world: of a strike under way, fragments and bomblets fly, a wave stays and hurts
     * every tick. {@code round}: NTM's bullet; {@code flies}: the game's own projectile; {@code wave}: a nuclear blast;
     * {@code fire}: one on the ground.
     */
    static void cameIn(Object thing, boolean round, boolean flies, boolean wave, boolean fire) {
        cameIn(thing, round, flies, wave, fire, Port.BULLETS);
    }

    static void cameIn(Object thing, boolean round, boolean flies, boolean wave, boolean fire, NtmBullets bullets) {
        if (!on()) return;
        Object beam = BEAM.get();
        if (beam != null && round) HurtBurst.sheds(beam, thing);
        if (fire) HurtFires.puddle(thing, behindNow(bullets));
        if (strikeNow() == null) {
            // the shell of a Fat Man or a Folly has no hurt of its own, only the wave it leaves
            Strike shell = wave ? roundNow(bullets) : null;
            if (shell != null) during(shell, () -> letOut(thing, true));
            return;
        }
        if (wave || round || flies) letOut(thing, wave);
    }

    /** the blast of the gun's round whose impact is being dealt, or null: none is, a turret's, or of no gun known */
    private static @Nullable Strike roundNow(NtmBullets bullets) {
        Object bullet = ExplosiveDamageBase.bulletNow();
        if (bullet == null || BalanceFinalBase.turretsNow(bullet)) return null;
        String pair = BalanceFinalBase.pairOf(bullet);
        if (pair == null) return null;
        Body shooter = bullets.shooter(bullet);
        return new Strike(HurtWhat.shot(pair, true, shooter != null && !shooter.player()), true, 1, null, behind(bullet, bullets));
    }

    // the beam whose impact is being dealt: a bullet's is ExplosiveDamageBase's
    private static final ThreadLocal<Object> BEAM = new ThreadLocal<>();

    /** {@code beam} strikes something, all it sets off there is its own: the blast NTM makes of it names the shooter alone */
    public static void beamStrikes(Object beam, Runnable impact) {
        Object was = BEAM.get();
        BEAM.set(beam);
        try {
            impact.run();
        } finally {
            if (was == null) BEAM.remove();
            else BEAM.set(was);
        }
    }

    /**
     * The bullet or the beam behind the hurt, or whose impact it is of: a blast names the shooter alone; null for none.
     * {@code direct}: NTM's bullet or beam that deals the hurt itself, or null.
     */
    static @Nullable Object roundBehind(@Nullable Object direct) {
        if (direct != null) return direct;
        Object bullet = ExplosiveDamageBase.bulletNow();
        return bullet != null ? bullet : BEAM.get();
    }

    // ---------------------------------------------------------------- burning

    /** everybody's burning is NTM's own, a mob's too: no flamer pair's burning in its place */
    public static boolean ntmBurns() {
        return on();
    }

    /** the longest NTM's burning lasts on a player, ticks */
    public static int burnTicks() {
        double[] v = HurtNumbers.get().row("rule", "BURN_TICKS");
        return v == null ? 120 : (int) v[0];
    }

    private static final List<String> BURNS = List.of("FIRE", "PHOSPHORUS", "BALEFIRE", "BLACK_FIRE");

    /**
     * NTM's burning of one kind (its Burn: FIRE, PHOSPHORUS, BALEFIRE, BLACK_FIRE) of the one of the id {@code target}
     * hurts within {@code hurt}, once in {@code period} ticks: its source is the game's own fire, all four the same. What
     * lit it is a weapon's.
     */
    static void burning(UUID target, String kind, int period, Runnable hurt) {
        String fire = kind.toLowerCase(Locale.ROOT);
        var lit = HurtFires.lit(target, BURNS.indexOf(kind));
        during(new Strike(HurtWhat.burn(fire.equals("black_fire") ? "black" : fire), lit != null, period / 20.0, null, lit), hurt);
    }

    // ---------------------------------------------------------------- the pause between presses

    /** the least pause of a press of {@code gun} with {@code round}, by the table's names; 0: none known */
    static int pause(@Nullable String gun, @Nullable String round) {
        return round == null ? 0 : HurtNumbers.get().shot(gun, round, null).delay();
    }

    private static final class Port {
        static final CapNow CAP = CoreServices.load(CapNow.class, CapNow.MISSING);
        static final NtmBullets BULLETS = CoreServices.load(NtmBullets.class, NtmBullets.MISSING);
    }
}
