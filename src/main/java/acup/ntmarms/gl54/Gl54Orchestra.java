package acup.ntmarms.gl54;

import acup.ntmarms.NtmApi;

import java.util.function.BiConsumer;

import com.hbm.handler.threading.TargetPoint;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.packet.PacketWire;
//? if >=26 {
import com.hbm.packet.layout.MuzzleFlashLayout;
//?} else {
/*import com.hbm.packet.toclient.MuzzleFlashPayload;
*///?}
import com.hbm.particle.casing.Casing;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.sound.EntitySounds;
import com.hbm.sound.ModSounds;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// The sounds and the case of the GL-54 at their ticks of the animation (server), as NTM's orchestras of the other guns.
public final class Gl54Orchestra {
    private Gl54Orchestra() {
    }

    static final BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> ORCHESTRA = (stack, ctx) -> {
        LivingEntity entity = ctx.entity();
        if (entity.level().isClientSide()) return;
        GunAnimation type = GunBaseNTItem.getLastAnim(stack, ctx.configIndex());
        int timer = GunBaseNTItem.getAnimTimer(stack, ctx.configIndex());
        Gl54Casing casing = Gl54Casing.get();
        boolean end = type == GunAnimation.RELOAD_END || type == GunAnimation.JAMMED;
        // what this tick asks for: core's (Gl54Casing.cues)
        int cues = type == GunAnimation.INSPECT ? Gl54Inspect.cues(timer) : Gl54Casing.cues(type == GunAnimation.CYCLE, type == GunAnimation.RELOAD, end && Gl54Gun.wasEmpty(stack), timer,
                casing.present(), casing.tick());
        if ((cues & Gl54Casing.CUE_FLASH) != 0) muzzleFlash(entity);
        if ((cues & Gl54Casing.CUE_EJECT) != 0) eject(stack, ctx, casing);
        if ((cues & Gl54Casing.CUE_MAG_OUT) != 0) sound(entity, ModSounds.GUN_MAG_REMOVE.get());
        if ((cues & Gl54Casing.CUE_MAG_IN) != 0) sound(entity, ModSounds.GUN_MAG_INSERT.get());
        if ((cues & Gl54Casing.CUE_HANDLE) != 0) sound(entity, ModSounds.GUN_RIFLE_COCK.get());
    };

    private static void sound(LivingEntity entity, SoundEvent sound) {
        EntitySounds.play(entity, entity.getX(), entity.getY(), entity.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
    }

    static void muzzleFlash(LivingEntity entity) {
        //? if >=26 {
        PacketWire.sendToAllAround(MuzzleFlashLayout.encode(entity.getId()),
        //?} else {
        /*PacketWire.sendToAllAround(new MuzzleFlashPayload(entity),
        *///?}
                new TargetPoint((ServerLevel) entity.level(), entity.getX(), entity.getY(), entity.getZ(), 100.0));
    }

    static void eject(ItemStack stack, GunBaseNTItem.LambdaContext ctx, Gl54Casing c) {
        LivingEntity entity = ctx.entity();
        Magazine<?> mag = NtmApi.receivers(ctx.config(), stack)[0].getMagazine(stack);
        Casing spent = mag.getCasing(stack, ctx.inventory());
        if (spent == null) return;
        double[] v = c.launch();
        float pitch = entity.getXRot(), yaw = entity.getYRot();
        // as NTM throws a gun's case (CasingCreator): with the shooter's own motion, a little aside each time
        Vec3 go = new Vec3(v[2], v[1], v[0]).xRot(-pitch * Mth.DEG_TO_RAD).yRot(-yaw * Mth.DEG_TO_RAD).add(entity.getDeltaMovement());
        var random = entity.getRandom();
        double sag = entity instanceof Player p && p.getAbilities().flying ? 0.04 : 0;
        go = go.add(random.nextGaussian() * 0.003, random.nextGaussian() * 0.003 - sag, random.nextGaussian() * 0.003);
        // where it comes out only a client knows: it is where the gun is drawn there (Gl54CaseClient)
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, new Gl54CasePayload(entity.getId(), go, yaw, pitch,
                c.pitch() + (float) random.nextGaussian() * 2F, c.yaw() + (float) random.nextGaussian() * 2F,
                //? if >=26 {
                spent.name()));
                //?} else {
                /*spent.getName()));
                *///?}
    }
}
