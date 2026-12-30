package acup.gunfeel.moreguns;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.LambdaContext;
import com.hbm.handler.threading.TargetPoint;
import com.hbm.packet.PacketWire;
import com.hbm.packet.toclient.MuzzleFlashPayload;
import com.hbm.particle.SpentCasing;
import com.hbm.particle.helper.CasingCreator;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.sound.ModSounds;
import com.hbm.util.EntityDamageUtil;

import acup.gunfeel.MeleeHits;
import acup.gunfeel.shock.ShockServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

/** The second key of the Mandrake and the Self-Charger, a blow with the butt and with the plasma bayonet, and the sounds and cases of all three guns. */
public final class GunStrikes {
    /** the balance's names of the blows, and NTM's damage of them where its own numbers count */
    public static final String BUTT = "mandrake_butt", SHOCK = "mandrake_shock", BAYONET = "plasma_bayonet";
    private static final float BUTT_DAMAGE = 6F, SHOCK_DAMAGE = 8F, BAYONET_DAMAGE = 20F;
    private static final double REACH = 3D;

    private GunStrikes() {
    }

    /** the key goes down: the server has the gun busy till the blow is over */
    static void strike(ItemStack stack, LambdaContext ctx) {
        int i = ctx.configIndex();
        if (ItemGunBaseNT.getState(stack, i) != GunState.IDLE) return;
        ItemGunBaseNT.setIsAiming(stack, false);
        ItemGunBaseNT.setState(stack, i, GunState.DRAWING);
        ItemGunBaseNT.setTimer(stack, i, butt(stack) ? GunMoves.BUTT : GunMoves.STAB);
        ItemGunBaseNT.playAnimation(ctx.getPlayer(), stack, GunAnimation.ALT_CYCLE, i);
    }

    private static boolean butt(ItemStack stack) {
        return GunMoves.MANDRAKE.equals(OwnGuns.name(stack));
    }

    private static void play(LivingEntity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void orchestra(String gun, ItemStack stack, LambdaContext ctx) {
        LivingEntity holder = ctx.entity();
        if (holder.level().isClientSide()) return;
        GunAnimation type = ItemGunBaseNT.getLastAnim(stack, ctx.configIndex());
        int timer = ItemGunBaseNT.getAnimTimer(stack, ctx.configIndex());
        boolean mandrake = gun.equals(GunMoves.MANDRAKE), lumps = gun.equals(GunMoves.NAUSEATOR);
        switch (type) {
            case EQUIP -> {
                if (timer == 6) play(holder, ModSounds.GUN_LATCH_OPEN.get(), 1F, 1F);
            }
            case CYCLE -> {
                if (timer == 0 && mandrake) flash(holder);
                if (timer == 1 && mandrake) casing(stack, ctx);
            }
            case CYCLE_DRY -> {
                if (timer == 0) play(holder, ModSounds.GUN_DRY_FIRE.get(), 1F, 1F);
            }
            case RELOAD -> {
                if (mandrake) {
                    if (timer == GunMoves.DRUM_OUT) play(holder, ModSounds.GUN_MAG_REMOVE.get(), 1F, 0.85F);
                    if (timer == GunMoves.DRUM_IN - 4) play(holder, ModSounds.GUN_MAG_INSERT.get(), 1F, 0.85F);
                    if (timer == GunMoves.BOLT_BACK) play(holder, ModSounds.GUN_RIFLE_COCK.get(), 1F, 0.95F);
                } else if (lumps && timer == GunMoves.BIOMASS_IN) play(holder, SoundEvents.SLIME_BLOCK_PLACE, 1.5F, 0.7F);
            }
            case JAMMED -> {
                if (timer == 11 || timer == 18) play(holder, ModSounds.GUN_PISTOL_COCK.get(), 1F, 0.9F);
            }
            case ALT_CYCLE -> {
                if (timer == 3) play(holder, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6F, mandrake ? 0.8F : 1.2F);
                if (timer == (mandrake ? GunMoves.BUTT_HIT : GunMoves.STAB_HIT) && ctx.getPlayer() != null) land(ctx.getPlayer(), stack, mandrake);
            }
            default -> {
            }
        }
    }

    private static void flash(LivingEntity e) {
        PacketWire.sendToAllAround(new MuzzleFlashPayload(e), new TargetPoint((ServerLevel) e.level(), e.getX(), e.getY(), e.getZ(), 100D));
    }

    private static void casing(ItemStack stack, LambdaContext ctx) {
        SpentCasing casing = ctx.config().getReceivers(stack)[0].getMagazine(stack).getCasing(stack, ctx.inventory());
        if (casing == null) return;
        LivingEntity e = ctx.entity();
        boolean aiming = ItemGunBaseNT.getIsAiming(stack);
        CasingCreator.composeEffect(e.level(), e, 0.5, aiming ? 0 : -0.125, aiming ? -0.0625 : -0.25D, 0, 0.18, -0.12, 0.01, -2.5F + (float) e.getRandom().nextGaussian() * 5F,
                10F + e.getRandom().nextFloat() * 15F, casing.getName());
    }

    private static void land(Player holder, ItemStack stack, boolean butt) {
        HitResult hit = EntityDamageUtil.getMouseOver(holder, REACH);
        if (hit instanceof EntityHitResult struck) {
            Entity victim = struck.getEntity();
            boolean shocks = butt && GunParts.on(stack, GunParts.SHOCKER);
            float damage = shocks ? SHOCK_DAMAGE : butt ? BUTT_DAMAGE : BAYONET_DAMAGE;
            boolean hurt = MeleeHits.blow(shocks ? SHOCK : butt ? BUTT : BAYONET, victim, () -> victim.hurt(holder.damageSources().playerAttack(holder), damage));
            if (hurt && shocks && victim instanceof LivingEntity living) ShockServer.struck(living);
            victim.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(), butt ? SoundEvents.PLAYER_ATTACK_STRONG : ModSounds.GUN_STAB.get(), SoundSource.PLAYERS, 1F,
                    0.9F + holder.getRandom().nextFloat() * 0.2F);
        } else if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            var state = holder.level().getBlockState(block.getBlockPos());
            holder.level().playSound(null, hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, state.getSoundType().getHitSound(), SoundSource.BLOCKS, 1.5F, 0.9F);
        }
    }
}
