package acup.ntmarms.moreguns;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem.GunState;
import com.hbm.items.weapon.sedna.GunBaseNTItem.LambdaContext;
import com.hbm.handler.threading.TargetPoint;
import com.hbm.packet.PacketWire;
//? if >=26 {
import com.hbm.packet.layout.MuzzleFlashLayout;
//?} else {
/*import com.hbm.packet.toclient.MuzzleFlashPayload;
*///?}
import com.hbm.particle.casing.Casing;
import com.hbm.particle.helper.CasingCreator;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.sound.ModSounds;
//? if >=26 {
import com.hbm.util.EntityTargeting;
//?} else {
/*import com.hbm.util.EntityDamageUtil;
*///?}

import acup.ntmarms.MeleeHits;
import acup.ntmarms.NtmApi;
import acup.ntmarms.shock.ShockServer;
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
    private GunStrikes() {
    }

    /** the key goes down: the server has the gun busy till the blow is over */
    static void strike(ItemStack stack, LambdaContext ctx) {
        int i = ctx.configIndex();
        if (GunBaseNTItem.getState(stack, i) != GunState.IDLE) return;
        GunBaseNTItem.setIsAiming(stack, false);
        GunBaseNTItem.setState(stack, i, GunState.DRAWING);
        GunBaseNTItem.setTimer(stack, i, OwnGunCues.blow(OwnGuns.name(stack)));
        GunBaseNTItem.playAnimation(ctx.getPlayer(), stack, GunAnimation.ALT_CYCLE, i);
    }

    private static void play(LivingEntity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    static void orchestra(String gun, ItemStack stack, LambdaContext ctx) {
        LivingEntity holder = ctx.entity();
        if (holder.level().isClientSide()) return;
        GunAnimation type = GunBaseNTItem.getLastAnim(stack, ctx.configIndex());
        if (type == null) return;
        OwnGunCues.Cue cue = OwnGunCues.at(gun, type.name(), GunBaseNTItem.getAnimTimer(stack, ctx.configIndex()));
        if (cue == null) return;
        if (cue.sound() != null) play(holder, sound(cue.sound()), cue.volume(), cue.pitch());
        else switch (cue.act()) {
            case FLASH -> flash(holder);
            case CASE -> casing(stack, ctx);
            case BLOW -> {
                if (ctx.getPlayer() != null) land(ctx.getPlayer(), stack, gun.equals(GunMoves.MANDRAKE));
            }
        }
    }

    private static SoundEvent sound(OwnGunCues.Sound sound) {
        return switch (sound) {
            case LATCH -> ModSounds.GUN_LATCH_OPEN.get();
            case DRY -> ModSounds.GUN_DRY_FIRE.get();
            case DRUM_OUT -> ModSounds.GUN_MAG_REMOVE.get();
            case DRUM_IN -> ModSounds.GUN_MAG_INSERT.get();
            case BOLT -> ModSounds.GUN_RIFLE_COCK.get();
            case BIOMASS -> SoundEvents.SLIME_BLOCK_PLACE;
            case CLEAR -> ModSounds.GUN_PISTOL_COCK.get();
            case SWING -> SoundEvents.PLAYER_ATTACK_SWEEP;
        };
    }

    private static void flash(LivingEntity e) {
        //? if >=26 {
        var flash = MuzzleFlashLayout.encode(e.getId());
        //?} else {
        /*var flash = new MuzzleFlashPayload(e);
        *///?}
        PacketWire.sendToAllAround(flash, new TargetPoint((ServerLevel) e.level(), e.getX(), e.getY(), e.getZ(), 100D));
    }

    private static void casing(ItemStack stack, LambdaContext ctx) {
        Casing casing = NtmApi.receivers(ctx.config(), stack)[0].getMagazine(stack).getCasing(stack, ctx.inventory());
        if (casing == null) return;
        LivingEntity e = ctx.entity();
        boolean aiming = GunBaseNTItem.getIsAiming(stack);
        CasingCreator.composeEffect(e.level(), e, 0.5, aiming ? 0 : -0.125, aiming ? -0.0625 : -0.25D, 0, 0.18, -0.12, 0.01, -2.5F + (float) e.getRandom().nextGaussian() * 5F,
                10F + e.getRandom().nextFloat() * 15F, name(casing));
    }

    private static boolean hurt(Entity victim, Player by, float hp) {
        //? if >=26 {
        return by.level() instanceof ServerLevel level && victim.hurtServer(level, by.damageSources().playerAttack(by), hp);
        //?} else {
        /*return victim.hurt(by.damageSources().playerAttack(by), hp);
        *///?}
    }

    private static String name(Casing casing) {
        //? if >=26 {
        return casing.name();
        //?} else {
        /*return casing.getName();
        *///?}
    }

    private static void land(Player holder, ItemStack stack, boolean butt) {
        //? if >=26 {
        HitResult hit = EntityTargeting.getMouseOver(holder, OwnGunNumbers.REACH);
        //?} else {
        /*HitResult hit = EntityDamageUtil.getMouseOver(holder, OwnGunNumbers.REACH);
        *///?}
        if (hit instanceof EntityHitResult struck) {
            Entity victim = struck.getEntity();
            boolean hurt = MeleeHits.blow(butt ? OwnGunNumbers.BUTT : OwnGunNumbers.BAYONET, victim, () -> hurt(victim, holder, butt ? OwnGunNumbers.BUTT_DAMAGE : OwnGunNumbers.BAYONET_DAMAGE));
            if (hurt && butt && GunParts.on(stack, OwnGunParts.SHOCKER) && victim instanceof LivingEntity living) ShockServer.struck(living);
            victim.level().playSound(null, victim.getX(), victim.getY(), victim.getZ(), butt ? SoundEvents.PLAYER_ATTACK_STRONG : ModSounds.GUN_STAB.get(), SoundSource.PLAYERS, 1F,
                    0.9F + holder.getRandom().nextFloat() * 0.2F);
        } else if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK) {
            var state = holder.level().getBlockState(block.getBlockPos());
            holder.level().playSound(null, hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, state.getSoundType().getHitSound(), SoundSource.BLOCKS, 1.5F, 0.9F);
        }
    }
}
