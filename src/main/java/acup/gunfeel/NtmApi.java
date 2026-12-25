package acup.gunfeel;

import com.hbm.extprop.LivingHazards;
import com.hbm.extprop.PlayerState;
import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.Magazine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * NTM's members that are not the same in NTM NEXT 1.0.5 (26.2) and Decentralized Edition (1.21.1), each in one place
 * for all the shared code, as McApi is for Minecraft's. A class that only has another name is a line of renames.txt.
 */
public final class NtmApi {
    private NtmApi() {
    }

    public static Receiver[] receivers(GunConfig config, ItemStack stack) {
        //? if >=26 {
        return config.getReceivers(stack).toArray(new Receiver[0]);
        //?} else {
        /*return config.getReceivers(stack);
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

    /** the round a magazine shows on the HUD */
    public static ItemStack icon(Magazine<?> magazine, ItemStack gun, Player player) {
        //? if >=26 {
        return magazine.getIconForHud(gun, player);
        //?} else {
        /*return magazine.getIconForHUD(gun, player);
        *///?}
    }

    /** a gun's key pressed or let go, as from the player's own keyboard */
    public static void key(GunBaseNTItem gun, ServerPlayer player, ItemStack stack, KeybindType key, boolean down) {
        //? if >=26 {
        gun.handleKeybind(player, player.getInventory(), stack, key, down);
        //?} else {
        /*gun.handleKeybind(player, stack, key, down);
        *///?}
    }

    /** the rounds in an ammo bag, null for any other item */
    public static Container ammoBag(ItemStack stack) {
        //? if >=26 {
        return com.hbm.items.tool.AmmoBagItem.heldContents(stack);
        //?} else {
        /*return Magazine.ammoBag(stack);
        *///?}
    }

    public static boolean infiniteBag(ItemStack stack) {
        //? if >=26 {
        return com.hbm.items.tool.AmmoBagItem.isInfinite(stack);
        //?} else {
        /*return Magazine.isInfiniteBag(stack);
        *///?}
    }
}
