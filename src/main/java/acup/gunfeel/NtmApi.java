package acup.gunfeel;

import java.util.function.BiConsumer;

import org.jspecify.annotations.Nullable;

import com.hbm.extprop.LivingHazards;
import com.hbm.extprop.PlayerState;
import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunAnimationActions;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.particle.casing.Casing;
import com.hbm.particle.casing.CasingShape;

import acup.gunfeel.water.AmmoModels;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * NTM's members that are not the same in NTM NEXT 1.0.5 (26.2) and Decentralized Edition (1.21.1), each in one place
 * for all the shared code, as McApi is for Minecraft's. A class that only has another name is a line of renames.txt.
 */
public final class NtmApi {
    /** the colours NTM gives a brass case and a 12 gauge shell's head */
    //? if >=26 {
    public static final int CASE_BRASS = Casing.BRASS, CASE_12GA = Casing.GAUGE_12;
    //?} else {
    /*public static final int CASE_BRASS = Casing.COLOR_CASE_BRASS, CASE_12GA = Casing.COLOR_CASE_12GA;
    *///?}

    private NtmApi() {
    }

    /** a kind of spent casing put into NTM's list under its name; a colour for each part of the shape, in its order */
    public static Casing casing(String name, CasingShape shape, float scale, int... colors) {
        //? if >=26 {
        return Casing.template(shape).tints(colors).scale(scale).register(name);
        //?} else {
        /*return new Casing(shape).setColor(colors).setScale(scale).register(name);
        *///?}
    }

    /** a kind of spent casing as NTM draws it, its shape and scale; null for none */
    public static AmmoModels.Casing size(@Nullable Casing casing) {
        //? if >=26 {
        return casing == null ? null : new AmmoModels.Casing(casing.shape().name(), casing.scaleX(), casing.scaleY(), casing.scaleZ());
        //?} else {
        /*return casing == null || casing.getType() == null ? null
                : new AmmoModels.Casing(casing.getType().name(), casing.getScaleX(), casing.getScaleY(), casing.getScaleZ());
        *///?}
    }

    public static Receiver[] receivers(GunConfig config, ItemStack stack) {
        //? if >=26 {
        return config.getReceivers(stack).toArray(new Receiver[0]);
        //?} else {
        /*return config.getReceivers(stack);
        *///?}
    }

    /** the magazine's item on the HUD, null for none */
    public static @Nullable ItemStack hudIcon(Magazine<?> mag, ItemStack gun, Player player) {
        //? if >=26 {
        return mag.getIconForHud(gun, player);
        //?} else {
        /*return mag.getIconForHUD(gun, player);
        *///?}
    }

    /** the rounds in it and its room, as NTM's HUD writes them */
    public static String hudState(Magazine<?> mag, ItemStack gun, Player player) {
        //? if >=26 {
        return mag.getAmmoStateForHud(gun, player);
        //?} else {
        /*return mag.reportAmmoStateForHUD(gun, player);
        *///?}
    }

    public static PlayerState player(Player player) {
        //? if >=26 {
        return PlayerState.getOrCreate(player);
        //?} else {
        /*return PlayerState.getData(player);
        *///?}
    }

    public static boolean held(PlayerState state, KeybindType key) {
        //? if >=26 {
        return state.held(key);
        //?} else {
        /*return state.getKeyPressed(key);
        *///?}
    }

    public static LivingHazards hazards(LivingEntity entity) {
        //? if >=26 {
        return LivingHazards.getOrCreate(entity);
        //?} else {
        /*return LivingHazards.getData(entity);
        *///?}
    }

    /** What the G3 does along its animations: its sounds, cases and the like. */
    public static BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> g3Sounds() {
        //? if >=26 {
        return GunAnimationActions.G3;
        //?} else {
        /*return GunAnimationActions.ORCHESTRA_G3;
        *///?}
    }

    /** As g3Sounds, of the Sexy, the Heretic and the Shredder. */
    public static BiConsumer<ItemStack, GunBaseNTItem.LambdaContext> sexySounds() {
        //? if >=26 {
        return GunAnimationActions.SHREDDER_SEXY;
        //?} else {
        /*return GunAnimationActions.ORCHESTRA_SHREDDER_SEXY;
        *///?}
    }
}
