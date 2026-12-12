package acup.gunfeel.ammo;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.WorldLog;
import acup.gunfeel.ai.AiMob;
import acup.gunfeel.host.RubberActors;
import acup.gunfeel.mixins.early.PigZombieAngerAccess;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.EnumCreatureAttribute;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.RandomPositionGenerator;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.boss.IBossDisplayData;
import net.minecraft.entity.monster.EntityPigZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.MathHelper;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingSetAttackTargetEvent;

/**
 * What a rubber slug's hit does besides its damage, decided on the server (RubberRule's numbers; 26.2: RubberServer):
 * <ul>
 * <li>its damage never takes anyone's health below FLOOR (players, mobs, AI bots), last of the damage's changes
 * (MixinRubberFloor);
 * <li>the one hit is pushed back along the shot (less from afar; knockback resistance holds heavy ones, a golem not at all);
 * <li>a player is slowed for SLOW_TICKS and its controls are mixed up for CONFUSE_TICKS (RubberPayload: the client swaps
 * the actions, not the keys, RubberClient); an AI bot is slowed as well and its aim swings off for as long (drift);
 * <li>an undead (not a boss, not an AI bot) takes fright: it drops its target and runs from the shooter for FEAR_TICKS,
 * and after that cannot be frightened for FEAR_IMMUNE_TICKS.
 * </ul>
 * Nothing of it is saved: it never outlives the entity's load.
 */
public final class RubberServer extends RubberServerBase {
    private static final UUID SLOW_ID = UUID.fromString("5f0c6d0e-6a0f-4a52-8f1c-1d2a5c7be101");
    // the one a slug is doing its damage to now (the server's thread)
    private static @Nullable EntityLivingBase struck;

    private RubberServer() {
    }

    static void register() {
        Events e = new Events();
        FMLCommonHandler.instance().bus().register(e);
        MinecraftForge.EVENT_BUS.register(e);
    }

    /** the game's events the slug's rules are called from */
    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent e) {
            if (e.phase == TickEvent.Phase.END) RubberServer.tick();
        }

        // a frightened mob takes no target (1.7.10's event comes after it was set: taken off again)
        @SubscribeEvent
        public void target(LivingSetAttackTargetEvent e) {
            if (e.target != null && e.entityLiving instanceof EntityLiving m && !m.worldObj.isRemote && afraid(m)) m.setAttackTarget(null);
        }
    }

    // ---------------------------------------------------------------- the floor

    // a slug's hit on target: NTM's source names no bullet for a shot without a shooter, so the one struck is kept here
    static void struck(@Nullable EntityLivingBase target, Runnable hit) {
        EntityLivingBase was = struck;
        struck = target;
        try {
            hit.run();
        } finally {
            struck = was;
        }
    }

    /** the damage about to come off {@code target}'s health, after every change of it: the slug takes no one below the floor */
    public static float floor(EntityLivingBase target, float damage) {
        return target == struck ? RubberRule.floored(damage, target.getHealth()) : damage;
    }

    static void hit(EntityBulletBaseMK4 bullet, EntityLivingBase target) { RubberServerBase.hit(bullet, target); }
    public static float[] drift(EntityLivingBase bot) { return RubberServerBase.drift(bot); }
    public static boolean afraid(EntityLivingBase e) { return RubberServerBase.afraid(e); }

    /** 1.7.10's live rubber actors. */
    public static final class Reads implements RubberActors {
        @Override public Object level(Object e) { return ((EntityLivingBase) e).worldObj; }
        @Override public boolean serverLevel(Object level) { return level instanceof WorldServer; }
        @Override public boolean alive(Object e) { return ((EntityLivingBase) e).isEntityAlive(); }
        @Override public boolean player(@Nullable Object e) { return e instanceof EntityPlayer; }
        // (none in 1.7.10)
        @Override public boolean spectator(Object e) { return false; }
        @Override public boolean creative(Object e) { return ((EntityPlayer) e).capabilities.isCreativeMode; }
        @Override public @Nullable Object thrower(Object b) { return ((EntityBulletBaseMK4) b).getThrower(); }
        @Override public boolean mayHarm(Object shooter, Object target) { return ((EntityPlayer) shooter).canAttackPlayer((EntityPlayer) target); }
        @Override public long gameTime(Object level) { return ((World) level).getTotalWorldTime(); }
        @Override public boolean bot(Object e) { return e instanceof AiMob m && m.gunfeel$ai(); }
        @Override public float nextFloat(Object level) { return ((World) level).rand.nextFloat(); }
        @Override public boolean serverPlayer(Object e) { return e instanceof EntityPlayerMP; }
        @Override public void send(Object e, int ticks) { RubberPayload.KIND.to((EntityPlayerMP) e, new RubberPayload(ticks)); }

        @Override
        public Object position(Object actor) {
            EntityLivingBase e = (EntityLivingBase) actor;
            return Vec3.createVectorHelper(e.posX, e.posY, e.posZ);
        }

        @Override public boolean mob(Object e) { return e instanceof EntityLiving; }

        @Override
        public void clearTarget(Object e) {
            ((EntityLiving) e).setAttackTarget(null);
            // the old way of minding, kept by some of the game's and most mods' creatures
            if (e instanceof EntityCreature c) c.setTarget(null);
            // a zombie pigman finds its player again by its anger at once: the fright takes that
            if (e instanceof EntityPigZombie) ((PigZombieAngerAccess) e).gunfeel$anger(0);
        }

        @Override public boolean removed(Object e) { return ((EntityLivingBase) e).isDead; }

        @Override
        public @Nullable Object target(Object e) {
            Object t = ((EntityLiving) e).getAttackTarget();
            return t == null && e instanceof EntityCreature c ? c.getEntityToAttack() : t;
        }

        @Override public void slow(Object e, boolean on) { RubberServer.slow((EntityLivingBase) e, on); }

        @Override
        public void log(Object level, Object e, String what) {
            World w = (World) level;
            EntityLivingBase target = (EntityLivingBase) e;
            if (WorldLog.on(w)) WorldLog.at(w, "rubber", "what", what, "id", target.getEntityId(), "who", target.getCommandSenderName());
        }

        @Override
        public boolean undead(Object actor) {
            return ((EntityLivingBase) actor).getCreatureAttribute() == EnumCreatureAttribute.UNDEAD && !(actor instanceof IBossDisplayData);
        }

        // back along the shot, as 26.2's LivingEntity.knockback (the resistance holds a share of it; 1.7.10's own knock
        // is all or nothing by chance, and of one strength); a player's motion is sent to it
        @Override
        public void push(Object rawBullet, Object rawTarget, @Nullable Object rawShooter) {
            EntityBulletBaseMK4 bullet = (EntityBulletBaseMK4) rawBullet;
            EntityLivingBase target = (EntityLivingBase) rawTarget;
            double x = bullet.motionX, z = bullet.motionZ, l = x * x + z * z;
            if (l < 1e-8) return;
            double d = rawShooter == null ? 0 : ((EntityLivingBase) rawShooter).getDistanceToEntity(target);
            double by = RubberRule.knock(d) * (1 - target.getEntityAttribute(SharedMonsterAttributes.knockbackResistance).getAttributeValue());
            if (by <= 0) return;
            l = Math.sqrt(l);
            target.motionX = target.motionX / 2 + x / l * by;
            target.motionZ = target.motionZ / 2 + z / l * by;
            if (target.onGround) target.motionY = Math.min(0.4, target.motionY / 2 + by);
            target.isAirBorne = true;
            target.velocityChanged = true;
        }

        // a place away from the one it fears, and off it goes, a little faster than it walks
        @Override
        public void run(Object actor, @Nullable Object from) {
            if (!(actor instanceof EntityCreature m) || from == null) return;
            // (the search changes the point it is given: a copy)
            Vec3 f = (Vec3) from;
            Vec3 to = RandomPositionGenerator.findRandomTargetBlockAwayFrom(m, RubberRule.FEAR_RANGE, 7,
                    Vec3.createVectorHelper(f.xCoord, f.yCoord, f.zCoord));
            if (to == null) return;
            m.getNavigator().tryMoveToXYZ(to.xCoord, to.yCoord, to.zCoord, 1.3);
            // the old way of minding goes by a path of its own
            m.setPathToEntity(m.worldObj.getEntityPathToXYZ(m, MathHelper.floor_double(to.xCoord), MathHelper.floor_double(to.yCoord),
                    MathHelper.floor_double(to.zCoord), RubberRule.FEAR_RANGE, true, false, false, true));
        }
    }

    // SLOW off the speed (a modifier the game does not save)
    private static void slow(EntityLivingBase e, boolean on) {
        IAttributeInstance speed = e.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (speed == null) return;
        AttributeModifier now = speed.getModifier(SLOW_ID);
        if (on == (now != null)) return;
        if (on) speed.applyModifier(new AttributeModifier(SLOW_ID, "ntmgunfeel:rubber_slow", -RubberRule.SLOW, 2).setSaved(false));
        else speed.removeModifier(now);
    }
}
