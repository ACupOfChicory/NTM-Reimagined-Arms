package acup.ntmarms;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.host.Body;
import acup.ntmarms.host.Hurts;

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
 * (DamageCap); the game's armour, enchantments and effects are the container's own reductions. Whose a hurt is where its
 * source does not say: HurtDoorWhose.
 */
public final class HurtDoor extends HurtDoorWhose {
    private HurtDoor() {
    }

    // DamageContainer compares by identity; a hurt called off after the event leaves its mark to the collector
    private static final Map<DamageContainer, Mark> MARKS = Collections.synchronizedMap(new WeakHashMap<>());

    /** {@code reads}: the version's; the version that calls it has all of the door's hooks */
    static void register(HurtDoorRule.Reads reads) {
        ruled(new HurtDoorRule(reads, HurtNumbers::get));
        soldiers(b -> acup.ntmarms.ai.AiBots.get((net.minecraft.world.entity.Entity) EntityBody.entity(b)) != null);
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

    /** each hurt of {@code target}'s burning goes through the door and has its longest time: a person's, not a mob's */
    public static boolean burns(LivingEntity target) {
        return on() && person(target);
    }

    /** a hit that took something off {@code target} and shocks a set, not told so by its weapon's name (the shock shell's) */
    public static void shocked(LivingEntity target) {
        if (burns(target)) rule().struck(EntityBody.of(target), true, true);
    }

    /** NTM's euphemium lets nothing in, with the door too */
    public static boolean refuses(LivingEntity target) {
        return EuphImmunity.Reads.fullSet(target, acup.ntmarms.host.ArmorSuits.EUPHEMIUM);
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
        var hurts = ((acup.ntmarms.mixin.mc.LivingEntityAccess) target).ntmarms$hurts();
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
        var in = enter(way, rule(), EntityBody.of(target), source, e.getAmount(), HeadDamage.part(target), strikeBy(source.getDirectEntity()));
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

    private static void damage(LivingDamageEvent.Pre e) {
        Mark mark = mark(e.getContainer());
        LivingEntity target = e.getEntity();
        if (mark == null || !(target.level() instanceof ServerLevel level)) return;
        float damage = e.getNewDamage();
        var cut = taken(mark, EntityBody.of(target), target.getUUID(), level.getGameTime(), damage, roundOf(e.getSource()));
        if (cut.damage() != damage) e.setNewDamage(cut.damage());
    }

    private static void over(LivingDamageEvent.Post e) {
        LivingEntity target = e.getEntity();
        if (MARKS.isEmpty()) return;
        // the event's own names for the numbers differ by version; the hurt is still on top here
        DamageContainer hurt = hurtNow(target);
        Mark mark = hurt == null ? null : mark(hurt);
        if (mark != null) lost(mark, new Source(e.getSource(), 0F), EntityBody.of(target), hurt.getNewDamage(), hurt.getReduction(DamageContainer.Reduction.ABSORPTION));
    }

    /** NTM's burning of one kind (its Burn's name) hurts {@code target} within {@code hurt}, once in {@code period} ticks */
    public static void burning(LivingEntity target, String kind, int period, Runnable hurt) {
        burning(target.getUUID(), kind, period, hurt);
    }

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
        return behind(shooter, shooter < 0 ? null : living(level.getEntity(shooter)));
    }

    private static @Nullable Body living(net.minecraft.world.entity.@Nullable Entity e) {
        return e instanceof LivingEntity ? EntityBody.of(e) : null;
    }

    /** {@code mob} goes off or throws what hurts later, and NTM's source of it names nobody */
    public static void ofMob(LivingEntity mob, Runnable act) {
        strikes(HurtWhat.mobBlast(type(mob)), EntityBody.of(mob), act);
    }

    /** {@code mob} hurts by itself, no blast, and NTM's source of it names nobody */
    public static void ofMobsHit(LivingEntity mob, Runnable hurts) {
        strikes(HurtWhat.mob(type(mob)), EntityBody.of(mob), hurts);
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
        String name = StackRows.name(gun, BalanceFinal.gunName(gun.getItem()));
        return pause(name, name == null ? null : BalanceFinal.ammoName(ammo));
    }

    /** the press has to wait for the one-press gun fired before it */
    public static boolean pressHeld(LivingEntity owner, int pause) {
        return pause > 0 && HurtPause.held(owner.getUUID(), pause, owner.level().getGameTime());
    }

    public static void pressed(LivingEntity owner, int pause) {
        if (pause > 0) HurtPause.fired(owner.getUUID(), pause, owner.level().getGameTime());
    }

    public static void shoulderRocket(@Nullable LivingEntity owner, Runnable shot) {
        shoulderRocket(living(owner), owner == null ? 0L : owner.level().getGameTime(), shot);
    }

    /** a grenade of {@code by}'s goes off: its bomblets and its fire name nobody by themselves */
    public static void grenade(String filling, boolean sleeve, net.minecraft.world.entity.@Nullable Entity by, Runnable blast) {
        strikes(HurtWhat.grenade(filling, sleeve), living(by), blast);
    }

    /** {@code item} of {@code by}'s goes off by itself, no gun and no grenade; {@code by} may be the one it hurts */
    public static void goesOff(String item, net.minecraft.world.entity.@Nullable Entity by, Runnable blast) {
        strikes(HurtWhat.once(item), living(by), blast);
    }

    private static final HurtDoorRule WORN = new HurtDoorRule(new HurtDoorReads(), HurtNumbers::get);

    /** The share of its protection the armour of {@code e} has lost to the acid's corrosion {@code k}; {@code k} itself while NTM's rules hold. */
    public static float corroded(LivingEntity e, float k) {
        return k > 0F && HurtDoorBase.on() ? (float) WORN.corroded(EntityBody.of(e), k) : k;
    }

    /** a grenade's sleeve lets its fragments out */
    public static void sleeve(net.minecraft.world.entity.@Nullable Entity by, Runnable fragments) {
        strikes(HurtWhat.once(HurtWhat.SLEEVE), living(by), fragments);
    }

    private static void joined(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) {
        if (e.getLevel().isClientSide()) return;
        var thing = e.getEntity();
        cameIn(thing, thing instanceof com.hbm.entity.projectile.BulletBaseMK4Entity, thing instanceof net.minecraft.world.entity.projectile.Projectile,
                thing instanceof com.hbm.entity.logic.NukeExplosionMK3Entity || thing instanceof com.hbm.entity.logic.NukeExplosionMK5Entity,
                thing instanceof com.hbm.entity.effect.FireLingeringEntity);
    }

    /** the bullet or the beam behind the hurt, or whose impact it is of; null for none */
    static @Nullable Object roundOf(DamageSource source) {
        var direct = source.getDirectEntity();
        return roundBehind(direct instanceof com.hbm.entity.projectile.BulletBaseMK4Entity || direct instanceof com.hbm.entity.projectile.BulletBeamBaseEntity ? direct : null);
    }

    /** a DamageSource as the way and the finder ask it */
    record Source(DamageSource source, float arrived) implements Asked, HurtWhat.Clues {
        @Override public @Nullable String type() {
            return BalanceArmorBase.HurtPort.HURTS.typeName(source);
        }

        @Override public boolean gas() {
            return acup.ntmarms.gas.GasServer.gasNow();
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
            return shotOf(source);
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
            return HurtDoorWhose.striker(source.getEntity(), source.getDirectEntity(), this::blast);
        }
    }
}
