package acup.gunfeel.ammo;

import com.hbm.entity.projectile.BulletBaseMK4Entity;

import acup.gunfeel.ClientHits;
import acup.gunfeel.HeadDamage;
import acup.gunfeel.ModelHits;
import acup.gunfeel.Prone;
import acup.gunfeel.WorldLog;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.host.RubberActors;
import acup.gunfeel.ai.AiBots;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What a rubber slug's hit does besides its damage, decided on the server (RubberRule's numbers):
 * <ul>
 * <li>its damage never takes anyone's health below FLOOR (players, mobs, AI bots), last of the damage's changes;
 * <li>the one hit is pushed back along the shot (less from afar; knockback resistance holds heavy ones, a golem not at all);
 * <li>a player is slowed for SLOW_TICKS and its controls are mixed up for CONFUSE_TICKS (RubberPayload: the client swaps
 * the actions, not the keys, RubberClient); an AI bot is slowed as well and its aim swings off for as long (drift);
 * <li>either has its aim and its reload broken off (RubberGun), and one hit in the leg is thrown down for DOWN_TICKS
 * (Prone.knockDown, AiProne), not again for DOWN_IMMUNE_TICKS after it is up;
 * <li>an undead (not a boss, not an AI bot) takes fright: it runs from the shooter for FEAR_TICKS, then has forgotten
 * whom it was after; it may notice them anew;
 * <li>any other mob but a boss stands dazed for DAZE_TICKS (MixinRubberDaze) and does no harm by its touch.
 * </ul>
 * Nothing of it is saved: it never outlives the entity's load.
 */
public final class RubberServer extends RubberServerBase {
    private RubberServer() {
    }

    public static final Identifier SLOW_ID = Identifier.fromNamespaceAndPath("ntmgunfeel", "rubber_slow");

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Pre.class, RubberServer::floor);
        bus.addListener(LivingChangeTargetEvent.class, RubberServer::target);
        bus.addListener(LivingIncomingDamageEvent.class, RubberServer::touch);
        bus.addListener(net.neoforged.neoforge.event.tick.ServerTickEvent.Post.class, e -> tick());
        bus.addListener(net.neoforged.neoforge.event.entity.player.PlayerEvent.Clone.class, e -> slow(e.getEntity(), false));
    }

    // ---------------------------------------------------------------- the floor

    // after every change of the damage (armour, the head, the cap): the slug takes no one below the floor
    private static void floor(LivingDamageEvent.Pre e) {
        if (!(e.getSource().getDirectEntity() instanceof BulletBaseMK4Entity b) || !RubberSlug.is(b.config)) return;
        LivingEntity target = e.getEntity();
        float d = RubberRule.floored(e.getNewDamage(), target.getHealth());
        if (d < e.getNewDamage()) e.setNewDamage(d);
    }

    static void hit(BulletBaseMK4Entity bullet, LivingEntity target) { RubberServerBase.hit(bullet, target); }
    public static float[] drift(LivingEntity bot) { return RubberServerBase.drift(bot); }
    public static boolean afraid(LivingEntity e) { return RubberServerBase.afraid(e); }
    public static void tick() { RubberServerBase.tick(); }
    public static void clear() { RubberServerBase.clear(); }
    /** whether {@code e} takes fright: an undead, not a boss */
    static boolean undead(LivingEntity e) { return RubberServerBase.undead(e); }

    // a frightened mob takes no target
    private static void target(LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() != null && !e.getEntity().level().isClientSide() && afraid(e.getEntity())) e.setCanceled(true);
    }

    /** whether {@code e}, the server's, stands dazed */
    public static boolean dazed(LivingEntity e) { return RubberServerBase.dazed(e); }

    // a slime hurts by its touch, with no mind for it; what a mob had thrown before the hit still flies
    private static void touch(LivingIncomingDamageEvent e) {
        if (e.getSource().getDirectEntity() instanceof Mob m && dazed(m)) e.setCanceled(true);
    }

    /** 26.2's live rubber actors. */
    public static final class Reads implements RubberActors {
        @Override public Object level(Object e) { return ((LivingEntity) e).level(); }
        @Override public boolean serverLevel(Object level) { return level instanceof ServerLevel; }
        @Override public boolean alive(Object e) { return ((LivingEntity) e).isAlive(); }
        @Override public boolean player(Object e) { return e instanceof Player; }
        @Override public boolean spectator(Object e) { return ((Player) e).isSpectator(); }
        @Override public boolean creative(Object e) { return ((Player) e).isCreative(); }
        @Override public Object thrower(Object b) { return ((BulletBaseMK4Entity) b).getThrower(); }
        @Override public boolean mayHarm(Object shooter, Object target) { return ((Player) shooter).canHarmPlayer((Player) target); }
        @Override public long gameTime(Object level) { return ((net.minecraft.world.level.Level) level).getGameTime(); }
        @Override public boolean bot(Object e) { return AiBots.get((LivingEntity) e) != null; }
        @Override public float nextFloat(Object level) { return ((ServerLevel) level).getRandom().nextFloat(); }
        @Override public boolean serverPlayer(Object e) { return e instanceof ServerPlayer; }
        @Override public void send(Object e, int ticks) { PacketDistributor.sendToPlayer((ServerPlayer) e, new RubberPayload(ticks)); }
        @Override public Object position(Object e) { return ((LivingEntity) e).position(); }
        @Override public boolean mob(Object e) { return e instanceof Mob; }
        @Override
        public void clearTarget(Object e) {
            ((Mob) e).setTarget(null);
            // a mob with a brain (a zoglin) keeps its target there
            ((Mob) e).getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
        }
        @Override public boolean removed(Object e) { return ((LivingEntity) e).isRemoved(); }
        @Override public Object target(Object e) { return ((Mob) e).getTarget(); }
        @Override public void slow(Object e, boolean on) { RubberServer.slow((LivingEntity) e, on); }
        @Override public void log(Object level, Object e, String what) { RubberServer.log((ServerLevel) level, (LivingEntity) e, what); }
        @Override
        public boolean undead(Object actor) {
            LivingEntity e = (LivingEntity) actor;
            var h = e.getType().builtInRegistryHolder();
            return h.is(EntityTypeTags.UNDEAD) && !h.is(Tags.EntityTypes.BOSSES);
        }

        @Override
        public boolean leg(Object rawBullet, Object rawTarget) {
            BulletBaseMK4Entity bullet = (BulletBaseMK4Entity) rawBullet;
            LivingEntity target = (LivingEntity) rawTarget;
            Vec3 at = RubberSlug.hitAt();
            if (at == null || !RubberRule.leg(at.y - target.getY(), target.getBbHeight())) return false;
            // where the body's parts are known, a limb; where not, the height alone
            var part = HeadDamage.last(bullet, target, at);
            return !part.applied() || part.source().equals("limbs") || ClientHits.part(bullet, target) == null && !ModelHits.hasPose(target);
        }

        @Override
        public boolean fall(Object e, int ticks) {
            if (!Feature.PRONE.on()) return false;
            if (e instanceof ServerPlayer p) return Prone.knockDown(p, ticks);
            var bot = AiBots.get((LivingEntity) e);
            return bot != null && bot.prone.knockDown(ticks);
        }

        @Override public void interrupt(Object e) { RubberGun.interrupt((LivingEntity) e); }

        @Override
        public boolean dazes(Object e) {
            if (!(e instanceof Mob m)) return false;
            var h = m.getType().builtInRegistryHolder();
            return !h.is(EntityTypeTags.UNDEAD) && !h.is(Tags.EntityTypes.BOSSES);
        }

        @Override
        public void daze(Object e) {
            if (e instanceof Creeper c && !c.isIgnited()) c.setSwellDir(-1);
        }

        // on its way to where it is farther off than now: a shooter who has got ahead of it turns it at once
        @Override
        public boolean running(Object e, Object from) {
            if (!(e instanceof Mob m) || !m.getNavigation().isInProgress()) return false;
            var to = m.getNavigation().getTargetPos();
            return to != null && Vec3.atCenterOf(to).distanceToSqr((Vec3) from) > m.position().distanceToSqr((Vec3) from);
        }

        @Override
        public void forget(Object e) {
            if (!(e instanceof Mob m)) return;
            m.setLastHurtByMob(null);
            if (m instanceof NeutralMob n) n.stopBeingAngry();
            var brain = m.getBrain();
            brain.eraseMemory(MemoryModuleType.HURT_BY);
            brain.eraseMemory(MemoryModuleType.HURT_BY_ENTITY);
            brain.eraseMemory(MemoryModuleType.ANGRY_AT);
            brain.eraseMemory(MemoryModuleType.UNIVERSAL_ANGER);
        }

        // back along the shot, LivingEntity.knockback (its resistance counts)
        @Override
        public void push(Object rawBullet, Object rawTarget, Object rawShooter) {
            BulletBaseMK4Entity bullet = (BulletBaseMK4Entity) rawBullet;
            LivingEntity target = (LivingEntity) rawTarget, shooter = (LivingEntity) rawShooter;
            Vec3 v = bullet.getDeltaMovement();
            if (v.horizontalDistanceSqr() < 1e-8) return;
            double d = shooter == null ? 0 : shooter.distanceTo(target);
            Vec3 was = target.getDeltaMovement();
            //? if >=26 {
            target.knockback(RubberRule.knock(d), -v.x, -v.z, target.damageSources().generic(), 0F);
            //?} else {
            /*target.knockback(RubberRule.knock(d), -v.x, -v.z);
            *///?}
            // a gun's hit sends a player no motion (GunHit): the push has to be sent, or its client never moves; at once,
            // for the mark on the player (hurtMarked) sends it a tick later, half gone
            if (target instanceof ServerPlayer p && !was.equals(p.getDeltaMovement()))
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket(p));
        }

        // a place away from the one it fears, and off it goes, a little faster than it walks
        @Override
        public void run(Object actor, Object from) {
            if (!(actor instanceof PathfinderMob m) || from == null) return;
            // the farthest off of a few: one alone may be a step to the side
            Vec3 to = null;
            for (int i = 0; i < RubberRule.FEAR_TRIES; i++) {
                Vec3 at = LandRandomPos.getPosAway(m, RubberRule.FEAR_RANGE, 7, (Vec3) from);
                if (at != null && (to == null || at.distanceToSqr((Vec3) from) > to.distanceToSqr((Vec3) from))) to = at;
            }
            // a brain walks by its own memory of where to
            m.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            if (to != null) m.getNavigation().moveTo(to.x, to.y, to.z, 1.3);
        }
    }

    // SLOW off the speed (a modifier the game does not save)
    private static void slow(LivingEntity e, boolean on) {
        AttributeInstance speed = e.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (!on) {
            if (speed.getModifier(SLOW_ID) != null) speed.removeModifier(SLOW_ID);
            return;
        }
        speed.addOrUpdateTransientModifier(new AttributeModifier(SLOW_ID, -RubberRule.SLOW, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void log(ServerLevel level, LivingEntity target, String what) {
        //? if >=26 {
        if (WorldLog.on(level)) WorldLog.at(level, "rubber", "what", what, "id", target.getId(), "who", target.getPlainTextName());
        //?} else {
        /*if (WorldLog.on(level)) WorldLog.at(level, "rubber", "what", what, "id", target.getId(), "who", target.getName().getString());
        *///?}
    }
}
