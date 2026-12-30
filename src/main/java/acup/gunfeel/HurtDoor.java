package acup.gunfeel;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.Hurts;
import acup.gunfeel.host.NtmBullets;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The one door (HurtDoorBase) in the game. A player's hurt is counted in LivingIncomingDamageEvent, last: whatever else
 * changes or calls off damage by the event has had its say. From there the damage is the health it takes, so the half
 * second of invulnerability compares health with health.
 *
 * <p>The mark is kept by the hurt's DamageContainer, a new one for every hurt: thorns or a second blast inside the first
 * have their own. What lessens a hurt after the event asks for the mark: NTM's accepted damage and its early refusal
 * (MixinHurtDoor), a helmet under an anvil (MixinHurtDoorHelmet), the part's multiplier (HeadDamage) and the older cap
 * (DamageCap); the game's armour, enchantments and effects are the container's own reductions.
 */
public final class HurtDoor extends HurtDoorBase {
    private HurtDoor() {
    }

    // DamageContainer compares by identity; a hurt called off after the event leaves its mark to the collector
    private static final Map<DamageContainer, Mark> MARKS = Collections.synchronizedMap(new WeakHashMap<>());

    private static volatile Rule rule = ARRIVED;

    /** {@code reads}: the version's; the version that calls it has all of the door's hooks */
    static void register(HurtDoorRule.Reads reads) {
        rule = new HurtDoorRule(reads, HurtNumbers::get);
        soldiers(b -> acup.gunfeel.ai.AiBots.get((net.minecraft.world.entity.Entity) EntityBody.entity(b)) != null);
        open(BalanceOn.ON);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingIncomingDamageEvent.class, HurtDoor::incoming);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Pre.class, HurtDoor::damage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Post.class, HurtDoor::over);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent.class, HurtDoor::joined);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
            if (e.getServer().getTickCount() % 200 == 0) sweepLedgers(e.getServer().overworld().getGameTime());
        });
        // another world in the same game starts its ticks anew
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.server.ServerStoppingEvent.class, e -> forgetLedgers());
    }

    /** a player or a soldier of the mob AI: both are hurt by the one rule */
    public static boolean person(LivingEntity e) {
        return e instanceof Player || person(EntityBody.of(e));
    }

    /** the hurt goes through the door: asked before it is marked (NTM's early refusal) */
    public static boolean takes(LivingEntity target, DamageSource source) {
        return !target.level().isClientSide() && on() && person(target) && wayOf(target, source) != Way.PAST;
    }

    /** everybody's burning is NTM's own, a mob's too: no flamer pair's burning in its place */
    public static boolean ntmBurns() {
        return on();
    }

    /** each hurt of {@code target}'s burning goes through the door and has its longest time: a person's, not a mob's */
    public static boolean burns(LivingEntity target) {
        return on() && person(target);
    }

    /** a hit that took something off {@code target} and shocks a set, not told so by its weapon's name (the shock shell's) */
    public static void shocked(LivingEntity target) {
        if (burns(target)) rule.struck(EntityBody.of(target), true, true);
    }

    /** the longest NTM's burning lasts on a player, ticks */
    public static int burnTicks() {
        double[] v = HurtNumbers.get().row("rule", "BURN_TICKS");
        return v == null ? 120 : (int) v[0];
    }

    /** NTM's euphemium lets nothing in, with the door too */
    public static boolean refuses(LivingEntity target) {
        return EuphImmunity.Reads.fullSet(target, acup.gunfeel.host.ArmorSuits.EUPHEMIUM);
    }

    private static Way wayOf(LivingEntity target, DamageSource source) {
        return way(new Source(source, 0F), EntityBody.of(target), strikeBy(source.getDirectEntity()));
    }

    /** the hurt's mark, or null: not the door's */
    static @Nullable Mark mark(DamageContainer hurt) {
        return MARKS.isEmpty() ? null : MARKS.get(hurt);
    }

    /** {@code target}'s hurt under way went through the door */
    public static boolean marked(LivingEntity target) {
        return markNow(target) != null;
    }

    private static @Nullable Mark markNow(LivingEntity target) {
        DamageContainer hurt = MARKS.isEmpty() ? null : hurtNow(target);
        return hurt == null ? null : mark(hurt);
    }

    private static @Nullable DamageContainer hurtNow(LivingEntity target) {
        var hurts = ((acup.gunfeel.mixin.mc.LivingEntityAccess) target).gunfeel$hurts();
        return hurts == null || hurts.isEmpty() ? null : hurts.peek();
    }

    /** NTM's shield has left {@code after} of {@code before} of {@code target}'s marked hurt under way */
    public static void shielded(LivingEntity target, float before, float after) {
        Mark mark = markNow(target);
        if (mark != null) mark.shielded(before, after);
    }

    private static void incoming(LivingIncomingDamageEvent e) {
        LivingEntity target = e.getEntity();
        if (!(target.level() instanceof ServerLevel) || !on() || !person(target)) return;
        DamageSource source = e.getSource();
        Way way = wayOf(target, source);
        if (way == Way.PAST) return;
        var in = enter(way, rule, EntityBody.of(target), source, e.getAmount(), HeadDamage.part(target), strikeBy(source.getDirectEntity()));
        if (in == null) return;
        MARKS.put(e.getContainer(), in.mark());
        // a burning is no new touch: whoever has lit it, once
        if (way == Way.CAPPED && (in.mark().what == null || in.mark().what.of() != HurtWhat.Of.BURN)) touch(target, behind(in.mark(), new Source(source, 0F)));
        e.setAmount(in.health());
        // the rule has counted all three; of a fall it knows the set alone, Feather Falling is the game's still
        e.addReductionModifier(DamageContainer.Reduction.ARMOR, (hurt, taken) -> 0F);
        if (!source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) e.addReductionModifier(DamageContainer.Reduction.ENCHANTMENTS, (hurt, taken) -> 0F);
        e.addReductionModifier(DamageContainer.Reduction.MOB_EFFECTS, (hurt, taken) -> 0F);
    }

    private static HurtFires.Behind behind(Mark mark, Source hurt) {
        if (hurt.turret()) return HurtFires.Behind.TURRET;
        Body striker = hurt.strikerBody();
        return striker != null ? HurtFires.Behind.of(striker) : mark.behind != null ? mark.behind : HurtFires.Behind.THING;
    }

    private static void damage(LivingDamageEvent.Pre e) {
        Mark mark = mark(e.getContainer());
        LivingEntity target = e.getEntity();
        if (mark == null || !(target.level() instanceof ServerLevel level)) return;
        float damage = e.getNewDamage();
        var cut = leave(mark, target.getUUID(), mark.capped ? rule.own(EntityBody.of(target)) : null, level.getGameTime(), damage);
        if (cut.damage() < damage) e.setNewDamage(cut.damage());
        if (cut.shield() > 0F && target instanceof Player) CapPort.CAP.withShield(EntityBody.of(target), (props, shield) -> new acup.gunfeel.host.CapNow.ShieldBack<>(null, true, cut.shield()));
        // after the cap: the hurt that shocks still meets the whole set
        if (damage > 0F) rule.struck(EntityBody.of(target), mark.shocks, mark.capped);
    }

    private static void over(LivingDamageEvent.Post e) {
        LivingEntity target = e.getEntity();
        if (MARKS.isEmpty()) return;
        // the event's own names for the numbers differ by version; the hurt is still on top here
        DamageContainer hurt = hurtNow(target);
        Mark mark = hurt == null ? null : mark(hurt);
        if (mark != null) lost(mark, new Source(e.getSource(), 0F), EntityBody.of(target), hurt.getNewDamage(), hurt.getReduction(DamageContainer.Reduction.ABSORPTION));
    }

    /**
     * NTM's burning of one kind (its Burn: FIRE, PHOSPHORUS, BALEFIRE, BLACK_FIRE) hurts within {@code hurt}, once in
     * {@code period} ticks: its source is the game's own fire, all four the same. What lit it is a weapon's.
     */
    public static void burning(LivingEntity target, String kind, int period, Runnable hurt) {
        String fire = kind.toLowerCase(java.util.Locale.ROOT);
        var lit = HurtFires.lit(target.getUUID(), BURNS.indexOf(kind));
        during(new Strike(HurtWhat.burn(fire.equals("black_fire") ? "black" : fire), lit != null, period / 20.0, null, lit), hurt);
    }

    private static final java.util.List<String> BURNS = java.util.List.of("FIRE", "PHOSPHORUS", "BALEFIRE", "BLACK_FIRE");

    private static int[] left(com.hbm.extprop.LivingHazards props) {
        return new int[] {props.fire, props.phosphorus, props.balefire, props.blackFire};
    }

    /** NTM is about to deal {@code target}'s burnings: what has grown since the last time has been lit by whoever struck last */
    public static void beforeBurns(LivingEntity target, com.hbm.extprop.LivingHazards props) {
        if (burns(target)) HurtFires.before(target.getUUID(), left(props), target.level().getGameTime());
    }

    public static void afterBurns(LivingEntity target, com.hbm.extprop.LivingHazards props) {
        HurtFires.after(target.getUUID(), left(props), target.level().getGameTime());
    }

    private static void touch(LivingEntity target, HurtFires.@Nullable Behind who) {
        if (who != null && target.level() instanceof ServerLevel level && burns(target)) HurtFires.touch(target.getUUID(), who, level.getGameTime());
    }

    /** {@code bullet} has hit {@code target}: it may set them on fire */
    public static void touched(LivingEntity target, com.hbm.entity.projectile.BulletBaseMK4Entity bullet) {
        touch(target, behind(bullet));
    }

    /** {@code target} is in a flame of the one of the id {@code shooter}, below 0: a turret's */
    public static void inFlame(LivingEntity target, int shooter) {
        touch(target, behind(target.level(), shooter));
    }

    /** {@code target} is in a fire on the ground: nobody's lights them for nobody */
    public static void inPuddle(LivingEntity target, net.minecraft.world.entity.Entity fire) {
        touch(target, HurtFires.puddleOf(fire));
    }

    /** the fire on the ground is of the one of the id {@code shooter}, below 0: a turret's */
    public static void puddle(net.minecraft.world.entity.Entity fire, int shooter) {
        if (on()) HurtFires.puddle(fire, behind(fire.level(), shooter));
    }

    private static HurtFires.Behind behind(net.minecraft.world.level.Level level, int shooter) {
        var who = shooter < 0 ? null : level.getEntity(shooter);
        return shooter < 0 ? HurtFires.Behind.TURRET : who instanceof LivingEntity ? HurtFires.Behind.of(EntityBody.of(who)) : HurtFires.Behind.THING;
    }

    private static HurtFires.Behind behind(Object bullet) {
        if (BalanceFinalBase.turretsNow(bullet)) return HurtFires.Behind.TURRET;
        Strike strike = strikeOf(bullet);
        if (strike != null && strike.behind() != null) return strike.behind();
        Body striker = CapPort.BULLETS.shooter(bullet);
        return striker == null ? HurtFires.Behind.THING : HurtFires.Behind.of(striker);
    }

    /** whoever's shot or blast is under way, or null */
    private static HurtFires.@Nullable Behind behindNow() {
        Strike strike = strikeNow();
        if (strike != null) return strike.behind() != null ? strike.behind() : strike.attack() ? HurtFires.Behind.THING : null;
        Object bullet = ExplosiveDamageBase.bulletNow();
        if (bullet != null) return behind(bullet);
        return BalanceFinalBase.turretsNow(null) ? HurtFires.Behind.TURRET : null;
    }

    /** {@code item} goes off: all its blast hurts and all it lets out is its own, and the cap holds it whoever has set it */
    public static void goesOff(String item, Runnable blast) {
        goesOff(HurtWhat.once(item), null, blast);
    }

    private static void goesOff(HurtWhat what, net.minecraft.world.entity.@Nullable Entity by, Runnable blast) {
        if (on()) during(new Strike(what, true, 1, null, by instanceof LivingEntity ? HurtFires.Behind.of(EntityBody.of(by)) : null), blast);
        else blast.run();
    }

    /** {@code mob} goes off or throws what hurts later, and NTM's source of it names nobody */
    public static void ofMob(LivingEntity mob, Runnable act) {
        goesOff(HurtWhat.mobBlast(type(mob)), mob, act);
    }

    /** {@code mob} hurts by itself, no blast, and NTM's source of it names nobody */
    public static void ofMobsHit(LivingEntity mob, Runnable hurts) {
        goesOff(HurtWhat.mob(type(mob)), mob, hurts);
    }

    private static String type(LivingEntity mob) {
        return net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
    }

    /** a rocket has left the NCRPA suit */
    public static void shoulderFired(@Nullable LivingEntity owner) {
        if (owner != null && on()) HurtPause.shoulderFired(owner.getUUID(), owner.level().getGameTime());
    }

    /** the least pause of a press of {@code gun} with the round it has now, by the table; 0: none known */
    public static int pressPause(net.minecraft.world.item.ItemStack gun, @Nullable LivingEntity owner, Object round) {
        if (!(owner instanceof Player) || owner.level().isClientSide() || !on() || !(round instanceof com.hbm.items.weapon.sedna.BulletConfig ammo)) return 0;
        String name = StackRows.name(gun, BalanceFinal.gunName(gun.getItem())), pair = name == null ? null : BalanceFinal.ammoName(ammo);
        return pair == null ? 0 : HurtNumbers.get().shot(name, pair, null).delay();
    }

    /** the press has to wait for the one-press gun fired before it */
    public static boolean pressHeld(LivingEntity owner, int pause) {
        return pause > 0 && HurtPause.held(owner.getUUID(), pause, owner.level().getGameTime());
    }

    public static void pressed(LivingEntity owner, int pause) {
        if (pause > 0) HurtPause.fired(owner.getUUID(), pause, owner.level().getGameTime());
    }

    public static void shoulderRocket(@Nullable LivingEntity owner, Runnable shot) {
        if (owner != null && on() && HurtPause.shoulderHeld(owner.getUUID(), owner.level().getGameTime())) return;
        goesOff(HurtWhat.once(HurtWhat.SHOULDER_ROCKET), owner, shot);
    }

    /** a grenade of {@code by}'s goes off: its bomblets and its fire name nobody by themselves */
    public static void grenade(String filling, boolean sleeve, net.minecraft.world.entity.@Nullable Entity by, Runnable blast) {
        goesOff(HurtWhat.grenade(filling, sleeve), by, blast);
    }

    /** {@code item} of {@code by}'s goes off by itself, no gun and no grenade; {@code by} may be the one it hurts */
    public static void goesOff(String item, net.minecraft.world.entity.@Nullable Entity by, Runnable blast) {
        goesOff(HurtWhat.once(item), by, blast);
    }

    private static final HurtDoorRule WORN = new HurtDoorRule(new HurtDoorReads(), HurtNumbers::get);

    /** The share of its protection the armour of {@code e} has lost to the acid's corrosion {@code k}; {@code k} itself while NTM's rules hold. */
    public static float corroded(LivingEntity e, float k) {
        return k > 0F && HurtDoorBase.on() ? (float) WORN.corroded(EntityBody.of(e), k) : k;
    }

    /** a grenade's sleeve lets its fragments out */
    public static void sleeve(net.minecraft.world.entity.@Nullable Entity by, Runnable fragments) {
        goesOff(HurtWhat.once(HurtWhat.SLEEVE), by, fragments);
    }

    /** {@code thing}, let out by a strike, hurts from its own code: the source it makes names nobody */
    public static void ofLetOut(net.minecraft.world.entity.Entity thing, Runnable hurts) {
        Strike strike = strikeOf(thing);
        if (strike == null) hurts.run();
        else during(strike, hurts);
    }

    /** what a strike under way puts into the world: fragments and bomblets fly, a wave stays and hurts every tick */
    private static void joined(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide() || !on()) return;
        var thing = e.getEntity();
        Object beam = BEAM.get();
        if (beam != null && thing instanceof com.hbm.entity.projectile.BulletBaseMK4Entity) HurtBurst.sheds(beam, thing);
        if (thing instanceof com.hbm.entity.effect.FireLingeringEntity) HurtFires.puddle(thing, behindNow());
        boolean wave = thing instanceof com.hbm.entity.logic.NukeExplosionMK3Entity || thing instanceof com.hbm.entity.logic.NukeExplosionMK5Entity;
        if (strikeNow() == null) {
            // the shell of a Fat Man or a Folly has no hurt of its own, only the wave it leaves
            Strike round = wave ? roundNow() : null;
            if (round != null) during(round, () -> letOut(thing, true));
            return;
        }
        if (wave || thing instanceof com.hbm.entity.projectile.BulletBaseMK4Entity || thing instanceof net.minecraft.world.entity.projectile.Projectile) letOut(thing, wave);
    }

    /** the blast of the gun's round whose impact is being dealt, or null: none is, a turret's, or of no gun known */
    private static @Nullable Strike roundNow() {
        Object bullet = ExplosiveDamageBase.bulletNow();
        if (bullet == null || BalanceFinalBase.turretsNow(bullet)) return null;
        String pair = BalanceFinalBase.pairOf(bullet);
        if (pair == null) return null;
        Body shooter = CapPort.BULLETS.shooter(bullet);
        return new Strike(HurtWhat.shot(pair, true, shooter != null && !shooter.player()), true, 1, null, behind(bullet));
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

    /** the bullet or the beam behind the hurt, or whose impact it is of: a blast names the shooter alone; null for none */
    static @Nullable Object roundOf(DamageSource source) {
        var direct = source.getDirectEntity();
        if (direct instanceof com.hbm.entity.projectile.BulletBaseMK4Entity || direct instanceof com.hbm.entity.projectile.BulletBeamBaseEntity) return direct;
        Object bullet = ExplosiveDamageBase.bulletNow();
        return bullet != null ? bullet : BEAM.get();
    }

    /** a DamageSource as the way and the finder ask it */
    record Source(DamageSource source, float arrived) implements Asked, HurtWhat.Clues {
        @Override public @Nullable String type() {
            return BalanceArmorBase.HurtPort.HURTS.typeName(source);
        }

        @Override public boolean gas() {
            return acup.gunfeel.gas.GasServer.gasNow();
        }

        @Override public boolean turret() {
            return BalanceFinalBase.turretStrikes(source);
        }

        @Override public boolean blast() {
            // a Tesla Cannon's is a blast by its shape, its type is the electric one
            return BalanceArmorBase.HurtPort.HURTS.is(source, Hurts.EXPLOSION) || BalanceFinalBase.ShotsPort.READS.vnt();
        }

        @Override public @Nullable String turretRound() {
            return BalanceFinalBase.turretFiredAs(source, BalanceFinalBase.ShotsPort.READS);
        }

        @Override public @Nullable String shot() {
            String pair = BalanceFinalBase.firedAs(source, BalanceFinalBase.ShotsPort.READS);
            return pair == null && BalanceFinalBase.ShotsPort.READS.vnt() ? BalanceFinalBase.pairOf(BEAM.get()) : pair;
        }

        @Override public @Nullable String grenade() {
            return BalanceFinalBase.grenadeNow(BalanceFinalBase.ShotsPort.READS);
        }

        @Override public @Nullable Boolean byPlayer() {
            Body by = strikerBody();
            return by == null ? null : by.player();
        }

        @Override public @Nullable String striker() {
            return name(strikerBody());
        }

        @Override public @Nullable String direct() {
            return name(directBody());
        }

        @Override public @Nullable String weapon() {
            var item = source.getWeaponItem();
            return item == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
        }

        private static @Nullable String name(@Nullable Body body) {
            return body == null ? null : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(EntityBody.entity(body).getType()).getPath();
        }

        @Override public @Nullable Body directBody() {
            return BalanceArmorBase.HurtPort.HURTS.direct(source);
        }

        @Override public @Nullable Body strikerBody() {
            Body by = CapPort.BULLETS.shooter(source.getEntity());
            if (by == null) by = CapPort.BULLETS.shooter(source.getDirectEntity());
            if (by == null && source.getEntity() == null && source.getDirectEntity() == null) {
                // a round's wave hurts long after its impact
                Strike strike = strikeNow();
                if (strike != null && strike.behind() != null && strike.what() != null && strike.what().of() == HurtWhat.Of.SHOT) return strike.behind().body();
            }
            // the nuclear .50's blast, as a mine's, names nobody, but it is of the bullet going off
            Object bullet = by == null && source.getEntity() == null && source.getDirectEntity() == null ? ExplosiveDamageBase.bulletNow() : null;
            return bullet != null && blast() ? CapPort.BULLETS.shooter(bullet) : by;
        }
    }

    private static final class CapPort {
        static final acup.gunfeel.host.CapNow CAP = CoreServices.load(acup.gunfeel.host.CapNow.class, acup.gunfeel.host.CapNow.MISSING);
        static final NtmBullets BULLETS = CoreServices.load(NtmBullets.class, NtmBullets.MISSING);
    }
}
