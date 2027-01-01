package acup.ntmarms.gl54;

import acup.ntmarms.NtmApi;

import java.util.function.BiConsumer;

import com.hbm.items.weapon.sedna.Crosshair;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem.GunState;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.hbm.items.weapon.sedna.factory.XFactory40mm;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.sound.ModSounds;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;

// The GL-54's numbers (design.md, 2026-11-06; marked ones wait for the owner's word).
public final class Gl54Gun {
    public static final float DURABILITY = 800F;
    // a shot every 8 ticks (0.4 s), semi-automatic
    public static final int DELAY = 8;
    // reloading takes 40 ticks (2.0 s) = begin + end; the magazine is filled where begin ends. An empty gun is cocked at the
    // end: the handle feeds the first grenade in (post), 10 ticks more, 50 (2.5 s)
    public static final int RELOAD_BEGIN = Gl54Hud.RELOAD_BEGIN, RELOAD_END = Gl54Hud.RELOAD_END,
            RELOAD_EMPTY_POST = Gl54Hud.RELOAD_EMPTY_POST;
    // TEMPORARY, waiting for the owner: the draw is Congo Lake's
    public static final int DRAW = 7;
    // the camera's kick, degrees: 2 up give or take 0.25, sideways give or take 0.5. Half of a 40 mm launcher's: a 20 mm grenade,
    // and shots that come one on another
    public static final float KICK_UP = 2F, KICK_UP_SPREAD = 0.25F, KICK_SIDE_SPREAD = 0.5F;
    public static final float DAMAGE = Gl54Grenade.BASE_DAMAGE;

    private Gl54Gun() {
    }

    //? if >=26 {
    public static GunConfig.Builder config() {
        return GunConfig.builder()
    //?} else {
    /*public static GunConfig config() {
        return new GunConfig()
    *///?}
                .dura(DURABILITY)
                .draw(DRAW)
                .inspect(Gl54Inspect.TICKS)
                .crosshair(Crosshair.L_CIRCUMFLEX)
                .smoke(XFactory40mm.LAMBDA_SMOKE)
                //? if >=26 {
                .rec(Receiver.builder()
                //?} else {
                /*.rec(new Receiver(0)
                *///?}
                        .dmg(DAMAGE)
                        .delay(DELAY)
                        .reload(0, RELOAD_BEGIN, RELOAD_BEGIN, RELOAD_END, RELOAD_EMPTY_POST)
                        .jam(0)
                        .sound(() -> (SoundEvent) ModSounds.GUN_CONGO_FIRE.get(), 1.0F, 1.0F)
                        .mag(Gl54Ammo.magazine())
                        .offset(0.75, -0.0625, -0.1875)
                        .setupStandardFire()
                        .canFire((stack, ctx) -> Gl54Server.enabled() && Lego.LAMBDA_STANDARD_CAN_FIRE.apply(stack, ctx))
                        .recoil(RECOIL))
                .setupStandardConfiguration()
                // the second key measures the range while the gun is aimed (Gl54Range)
                .ps(Gl54Range::onKey)
                .pr((stack, ctx) -> {
                    if (Gl54Server.enabled()) Lego.LAMBDA_STANDARD_RELOAD.accept(stack, ctx);
                })
                .anim(Gl54Anim::get)
                .orchestra(Gl54Orchestra.ORCHESTRA);
    }

    // was the gun empty as its last reload began: it is cocked at the end then
    static boolean wasEmpty(ItemStack stack) {
        return NtmApi.receivers(((GunBaseNTItem) stack.getItem()).getConfig(stack, 0), stack)[0].getMagazine(stack).getAmountBeforeReload(stack) <= 0;
    }

    static final BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> RECOIL = (stack, ctx) -> GunBaseNTItem.setupRecoil(
            KICK_UP + (float) ctx.getPlayer().getRandom().nextGaussian() * KICK_UP_SPREAD,
            (float) ctx.getPlayer().getRandom().nextGaussian() * KICK_SIDE_SPREAD);

    // how far a reload is, 0..1, from the animation the server last started (NtmClient: its cue and age in ticks) and the
    // gun's state; -1 for none. A reload is begin + end (+ post when the gun was empty); the cue RELOAD runs begin, RELOAD_END
    // the end and the post.
    public static float reloadFrac(GunAnimation cue, int ticks, GunState state, boolean wasEmpty) {
        int phase = Gl54Hud.phase(cue == GunAnimation.RELOAD, state == GunState.RELOADING, cue == GunAnimation.RELOAD_END, state == GunState.DRAWING);
        return Gl54Hud.reloadFrac(phase, ticks, wasEmpty);
    }
}
