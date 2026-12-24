package acup.gunfeel.gl54;

import java.util.function.BiConsumer;

import com.hbm.handler.threading.TargetPoint;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.packet.PacketWire;
import com.hbm.packet.toclient.MuzzleFlashPayload;
import com.hbm.particle.SpentCasing;
import com.hbm.particle.helper.CasingCreator;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.sound.EntitySounds;
import com.hbm.sound.ModSounds;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

// The sounds and the case of the GL-54 at their ticks of the animation (server), as NTM's orchestras of the other guns.
public final class Gl54Orchestra {
    private Gl54Orchestra() {
    }

    static final BiConsumer<ItemStack, ItemGunBaseNT.LambdaContext> ORCHESTRA = (stack, ctx) -> {
        LivingEntity entity = ctx.entity();
        if (entity.level().isClientSide()) return;
        GunAnimation type = ItemGunBaseNT.getLastAnim(stack, ctx.configIndex());
        int timer = ItemGunBaseNT.getAnimTimer(stack, ctx.configIndex());
        Gl54Casing casing = Gl54Casing.get();
        // what this tick asks for: core's (Gl54Casing.cues)
        int cues = Gl54Casing.cues(type == GunAnimation.CYCLE, type == GunAnimation.RELOAD, timer, casing.present(), casing.tick());
        if ((cues & Gl54Casing.CUE_FLASH) != 0) muzzleFlash(entity);
        if ((cues & Gl54Casing.CUE_EJECT) != 0) eject(stack, ctx, casing);
        boolean end = type == GunAnimation.RELOAD_END || type == GunAnimation.JAMMED;
        SoundEvent sound = switch (Gl54Reload.sound(Gl54Reload.THREE_SOUNDS, type == GunAnimation.RELOAD, end, end && Gl54Gun.wasEmpty(stack), timer)) {
            case NONE -> null;
            case WHOLE -> ModSounds.GUN_GRENADE_RELOAD.get();
            case MAGAZINE_OUT -> ModSounds.GUN_MAG_REMOVE.get();
            case MAGAZINE_IN -> ModSounds.GUN_MAG_INSERT.get();
            case HANDLE -> ModSounds.GUN_RIFLE_COCK.get();
        };
        if (sound != null) EntitySounds.play(entity, entity.getX(), entity.getY(), entity.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
    };

    static void muzzleFlash(LivingEntity entity) {
        PacketWire.sendToAllAround(new MuzzleFlashPayload(entity),
                new TargetPoint((ServerLevel) entity.level(), entity.getX(), entity.getY(), entity.getZ(), 100.0));
    }

    static void eject(ItemStack stack, ItemGunBaseNT.LambdaContext ctx, Gl54Casing c) {
        LivingEntity entity = ctx.entity();
        IMagazine<?> mag = ctx.config().getReceivers(stack)[0].getMagazine(stack);
        SpentCasing spent = mag.getCasing(stack, ctx.inventory());
        if (spent == null) return;
        boolean aiming = ItemGunBaseNT.getIsAiming(stack);
        double[] at = c.eyeOffset(aiming);
        double[] go = c.launch();
        CasingCreator.composeEffect(entity.level(), entity, at[0], at[1], at[2], go[0], go[1], go[2], 0.003,
                c.pitch() + (float) entity.getRandom().nextGaussian() * 2F, c.yaw() + (float) entity.getRandom().nextGaussian() * 2F,
                spent.getName(), true, 60, 0.5, 20);
    }
}
