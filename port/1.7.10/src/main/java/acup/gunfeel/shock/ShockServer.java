package acup.gunfeel.shock;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.WorldLog;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.World;

/**
 * The shock of the 12 gauge electroshock shell, decided on the server (26.2: ShockServer). A hit on a living one (a
 * player, an AI bot, any mob) shocks it: at full for shockSeconds, then it wears off smoothly over FADE_TICKS more
 * (envelope). Meanwhile whatever gun it fires spreads its shots wide (shockSpread, added to the shot's spread where NTM
 * works it out, so for players and AI bots alike) and it walks slower (SLOW off its speed: a modifier of its movement
 * speed, so a mob's and an AI bot's steps on their path slow as well). A player is told (ShockPayloads.Shock): its
 * client glitches and shakes the HUD, shakes the view a little and turns it about on its own. After a shock ends the one
 * shocked takes none for shockImmunity seconds: a stream of shells does not keep anyone shocked for good. The discharge
 * is heard where it hit.
 */
public final class ShockServer extends ShockServerBase {
    private static final UUID SLOW_ID = UUID.fromString("5f0c6d0e-6a0f-4a52-8f1c-1d2a5c7be102");

    private ShockServer() {
    }

    // ---- who is shocked

    // core's rules (ShockStates); every call under this class's lock
    private static final ShockStates<EntityLivingBase> S = new ShockStates<EntityLivingBase>() {
        @Override
        protected boolean client(@Nullable EntityLivingBase e) {
            return e == null || e.worldObj.isRemote;
        }

        @Override
        protected long time(EntityLivingBase e) {
            return e.worldObj.getTotalWorldTime();
        }

        @Override
        protected boolean live(EntityLivingBase e) {
            return e.isEntityAlive();
        }

        @Override
        protected void slow(EntityLivingBase e, float k) {
            ShockServer.slow(e, k);
        }
    };

    /** whether a shock holds {@code e} now (on the server) */
    public static synchronized boolean shocked(@Nullable EntityLivingBase e) {
        return S.shocked(e);
    }

    /** whether a hit on {@code e} now finds it shocked or immune (and shocks it no more): a repeated hit */
    public static synchronized boolean repeat(@Nullable EntityLivingBase e) {
        return S.repeat(e);
    }

    /** the shock's strength on {@code e} now (on the server), 0 to 1: envelope */
    public static synchronized float strength(@Nullable EntityLivingBase e) {
        return S.strength(e);
    }

    /** the spread a shot of {@code shooter}'s gets on top of its own (0 when not shocked; less as the shock wears off) */
    public static float spread(EntityLivingBase shooter, @Nullable BulletConfig config) {
        if (!on()) return 0F;
        float k = strength(shooter);
        if (k <= 0F) return 0F;
        float s = spread() * k;
        // a beam's spread is in degrees (EntityBulletBeamBase), a bullet's in NTM's heading units
        return config != null && config.pType == BulletConfig.ProjectileType.BEAM ? (float) Math.toDegrees(s) : s;
    }

    /**
     * The shell hit {@code target} (after NTM's damage); {@code before}: its health and absorption before that damage. A
     * hit that took nothing off shocks no one; with {@code shock} off the shell only does its damage.
     */
    static void hit(EntityLivingBase target, float before) {
        if (!on() || target.worldObj.isRemote || !(target.getHealth() + target.getAbsorptionAmount() < before)) return;
        zap(target);
        shock(target);
    }

    /**
     * Shocks {@code target} if it may be: on, alive, not a creative player, not shocked already and not in its immunity.
     * Whether it was.
     */
    public static synchronized boolean shock(EntityLivingBase target) {
        World level = target.worldObj;
        if (!on() || !target.isEntityAlive() || level.isRemote) return false;
        if (target instanceof EntityPlayer p && p.capabilities.isCreativeMode) return false;
        long now = level.getTotalWorldTime();
        // during a shock and in the immunity after it a hit adds nothing
        ShockStates.State s = S.immune(target, now);
        if (s != null) {
            log(level, target, "immune", s.until() - now, s.immuneUntil() - now);
            return false;
        }
        s = S.start(target, now);
        int ticks = s.full();
        slow(target, 1F);
        if (target instanceof EntityPlayerMP sp) ShockPayloads.Shock.KIND.to(sp, new ShockPayloads.Shock(ticks));
        log(level, target, "shock", ticks, s.immuneUntil() - now);
        return true;
    }

    /** the checks: {until, immuneUntil} in game ticks, or null */
    public static synchronized long @Nullable [] state(EntityLivingBase e) {
        return S.state(e);
    }

    /** the checks: no shock nor immunity left on anyone */
    public static synchronized void clear() {
        S.clear();
    }

    /** each server tick: the slowing follows the shock's strength, and goes when it ends (or the shock is turned off) */
    public static synchronized void tick() {
        S.tick();
    }

    // SLOW times k off the speed (a modifier the game does not save: a shock never outlives the entity's load)
    private static void slow(EntityLivingBase e, float k) {
        IAttributeInstance speed = e.getEntityAttribute(SharedMonsterAttributes.movementSpeed);
        if (speed == null) return;
        AttributeModifier now = speed.getModifier(SLOW_ID);
        double v = ShockStates.slowBy(k);
        if (k > 0F && now != null && !ShockStates.resets(now.getAmount(), v)) return;
        if (now != null) speed.removeModifier(now);
        if (k > 0F) speed.applyModifier(new AttributeModifier(SLOW_ID, "ntmgunfeel:shock_slow", v, 2).setSaved(false));
    }

    private static void log(World level, EntityLivingBase target, String what, long left, long immune) {
        if (WorldLog.on(level)) WorldLog.at(level, "shock", "what", what, "id", target.getEntityId(), "who", target.getCommandSenderName(), "left", left, "immune", immune);
    }

    // the discharge where it hit: NTM's Tesla zap, heard by everyone near
    private static void zap(EntityLivingBase target) {
        World level = target.worldObj;
        level.playSoundEffect(target.posX, target.posY + target.height * 0.5, target.posZ, "hbm:weapon.tesla", 1.2F, 1.3F + level.rand.nextFloat() * 0.3F);
    }
}
