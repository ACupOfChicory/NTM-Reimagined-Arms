package acup.ntmarms.heat;

import acup.ntmarms.NtmApi;

import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.sound.EntitySounds;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Server: the barrel's heat (Overheat) as NTM fires and ticks its guns. A shot adds its heat and may set a stoppage for
 * the next (MixinOverheat, on Lego.doStandardFire); a hot barrel wears faster and spreads more (the same mixin); a stoppage
 * set is played as NTM's own jam when its decider would fire again (MixinOverheatDecider); each tick of the gun
 * (MixinOverheatTick): water and rain cool it faster with a hiss and steam, a hot one hisses in hand, and the M2's round
 * left in a hot chamber goes off on its own.
 */
public final class OverheatServer {
    private OverheatServer() {
    }

    /** a shot has been fired (server): its heat added, a stoppage maybe set for the next */
    public static void shot(ItemStack stack, GunBaseNTItem.LambdaContext ctx) {
        LivingEntity shooter = ctx == null ? null : ctx.entity();
        if (shooter == null || ctx.config() == null || !(shooter.level() instanceof ServerLevel level) || !Overheat.on()) return;
        Overheat.Gun gun = Overheat.gun(stack);
        if (gun == null) return;
        float scale = Overheat.scale();
        if (scale <= 0F) return;
        long now = level.getGameTime();
        Receiver[] recs = NtmApi.receivers(ctx.config(), stack);
        int delay = Overheat.ownDelay(recs) ? gun.delay : recs[0].getDelayAfterFire(stack);
        float h = Overheat.afterShot(Overheat.heat(stack, now), gun, scale, delay);
        Overheat.set(stack, h, now);
        GunBaseNTItem.setValueInt(stack, Overheat.KEY_SHOT, Overheat.low(now));
        if (shooter.getRandom().nextFloat() < Overheat.jamChance(gun, h)) GunBaseNTItem.setValueInt(stack, Overheat.KEY_JAM, 1);
    }

    /** a shot's wear (NTM's: the gun's worn so far plus the round's) as the heat has it: the part the shot adds, times */
    public static float wear(ItemStack stack, int index, float wear, LivingEntity shooter) {
        if (shooter == null || shooter.level().isClientSide() || Overheat.gun(stack) == null) return wear;
        float before = GunBaseNTItem.getWear(stack, index);
        float mult = Overheat.wearMult(Overheat.heat(stack, shooter.level().getGameTime()));
        return Overheat.worn(before, wear, mult);
    }

    /** the spread a shot gets on top of the rest from the heat */
    public static float spread(ItemStack stack, Receiver primary, LivingEntity shooter) {
        if (shooter == null || primary == null || Overheat.gun(stack) == null) return 0F;
        return Overheat.spreadAdd(Overheat.heat(stack, shooter.level().getGameTime()), primary.getInnateSpread(stack));
    }

    /**
     * NTM's decider about to fire again after a shot's cooldown: a stoppage set by that shot instead (NTM's jam: its
     * animation, its time, then ready for a new pull). True: the decider is not to go on.
     */
    public static boolean jam(ItemStack stack, GunBaseNTItem.LambdaContext ctx, int recIndex, int gunIndex) {
        if (GunBaseNTItem.getValueInt(stack, Overheat.KEY_JAM) == 0) return false;
        GunBaseNTItem.setValueInt(stack, Overheat.KEY_JAM, 0);
        if (ctx == null || ctx.entity() == null || !Overheat.on() || Overheat.gun(stack) == null) return false;
        Receiver rec = NtmApi.receivers(ctx.config(), stack)[recIndex];
        int time = rec.getJamDuration(stack);
        if (time <= 0) return false;
        GunBaseNTItem.setState(stack, gunIndex, GunBaseNTItem.GunState.JAMMED);
        GunBaseNTItem.setTimer(stack, gunIndex, time);
        GunBaseNTItem.playAnimation(ctx.getPlayer(), stack, GunAnimation.JAMMED, gunIndex);
        return true;
    }

    // the ticks' decisions (core's): NTM's gun, the one holding it and its level through these
    private static final OverheatTicks<ItemStack, LivingEntity, ServerLevel> TICKS = new OverheatTicks<>() {
        @Override
        protected int value(ItemStack stack, String key) {
            return GunBaseNTItem.getValueInt(stack, key);
        }

        @Override
        protected void value(ItemStack stack, String key, int v) {
            GunBaseNTItem.setValueInt(stack, key, v);
        }

        @Override
        protected float stored(ItemStack stack) {
            return GunBaseNTItem.getValueFloat(stack, Overheat.KEY_HEAT);
        }

        @Override
        protected float heat(ItemStack stack, long now) {
            return Overheat.heat(stack, now);
        }

        @Override
        protected void set(ItemStack stack, float h, long now) {
            Overheat.set(stack, h, now);
        }

        @Override
        protected long time(ServerLevel level) {
            return level.getGameTime();
        }

        @Override
        protected boolean wet(LivingEntity living) {
            return living.isInWaterOrRain();
        }

        @Override
        protected int id(LivingEntity living) {
            return living.getId();
        }

        @Override
        protected void steam(ServerLevel level, LivingEntity living, float h) {
            Vec3 m = muzzle(living);
            level.playSound(null, m.x, m.y, m.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, Overheat.wetHissVolume(h), 1.6F);
            level.sendParticles(ParticleTypes.WHITE_SMOKE, m.x, m.y, m.z, Overheat.steamPuffs(h), 0.08, 0.04, 0.08, 0.01);
        }

        @Override
        protected void hiss(ServerLevel level, LivingEntity living, float h) {
            Vec3 m = muzzle(living);
            level.playSound(null, m.x, m.y, m.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, Overheat.hissVolume(h), 1.9F);
        }

        @Override
        protected boolean idleState(ItemStack stack) {
            return GunBaseNTItem.getState(stack, 0) == GunBaseNTItem.GunState.IDLE;
        }

        @Override
        protected boolean primary(ItemStack stack) {
            return GunBaseNTItem.getPrimary(stack, 0);
        }

        @Override
        protected float nextFloat(LivingEntity living) {
            return living.getRandom().nextFloat();
        }

        @Override
        protected int nextInt(LivingEntity living, int bound) {
            return living.getRandom().nextInt(bound);
        }

        @Override
        protected void fire(ItemStack stack, LivingEntity living) {
            cookFire(stack, living);
        }
    };

    /** NTM ticks the gun (server; slot null: in an inventory, not worn) */
    public static void tick(ItemStack stack, ServerLevel level, Entity entity, EquipmentSlot slot) {
        if (!Overheat.on()) return;
        Overheat.Gun gun = Overheat.gun(stack);
        if (gun == null || !(entity instanceof LivingEntity living)) return;
        TICKS.tick(stack, level, living, gun, slot == EquipmentSlot.MAINHAND);
    }

    /** the M2's round cooking off: fired as NTM's receiver fires it, its stop's own (no second roll for it) */
    private static void cookFire(ItemStack stack, LivingEntity living) {
        if (!(stack.getItem() instanceof GunBaseNTItem gun)) return;
        GunConfig cfg = gun.getConfig(stack, 0);
        Receiver rec = NtmApi.receivers(cfg, stack)[0];
        Player player = living instanceof Player p ? p : null;
        GunBaseNTItem.LambdaContext ctx = new GunBaseNTItem.LambdaContext(cfg, living, player != null ? player.getInventory() : null, 0);
        if (!rec.getCanFire(stack).apply(stack, ctx)) return;
        rec.getOnFire(stack).accept(stack, ctx);
        if (rec.getFireSound(stack) != null) EntitySounds.play(living, living.getX(), living.getY(), living.getZ(), rec.getFireSound(stack).get(),
                SoundSource.PLAYERS, rec.getFireVolume(stack), rec.getFirePitch(stack));
        GunBaseNTItem.setState(stack, 0, GunBaseNTItem.GunState.COOLDOWN);
        GunBaseNTItem.setTimer(stack, 0, rec.getDelayAfterFire(stack));
        // this shot is its stop's own: no second roll for it
        GunBaseNTItem.setValueInt(stack, Overheat.KEY_ROLLED, GunBaseNTItem.getValueInt(stack, Overheat.KEY_SHOT));
    }

    /** the stands: the gun's last shot at this tick (a trigger just let go) */
    public static void lastShot(ItemStack stack, long tick) {
        GunBaseNTItem.setValueInt(stack, Overheat.KEY_SHOT, Overheat.low(tick));
    }

    /** about where the muzzle is: along the look from the eyes, a little down and to the right */
    public static Vec3 muzzle(LivingEntity e) {
        Vec3 look = e.getViewVector(1F), eye = e.getEyePosition();
        return new Vec3(Overheat.muzzleX(eye.x, look.x, look.z), Overheat.muzzleY(eye.y, look.y, look.x, look.z), Overheat.muzzleZ(eye.z, look.x, look.z));
    }
}
