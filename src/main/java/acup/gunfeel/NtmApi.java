package acup.gunfeel;

import com.hbm.extprop.LivingHazards;
import com.hbm.extprop.PlayerState;
import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;

import net.minecraft.world.damagesource.DamageSource;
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

    /** the category NTM's armour takes a hurt by (EXPL, FIRE, PHYS, EN), or null for none */
    public static String damageCategory(DamageSource source) {
        //? if >=26 {
        var category = com.hbm.handler.resistance.DamageCategory.of(source);
        return category == null ? null : category.name();
        //?} else {
        /*return com.hbm.util.DamageResistanceHandler.typeToCategory(source);
        *///?}
    }

    /** a grenade's filling, "frag" for NTM's own, "mod:name" for another mod's */
    public static String filling(com.hbm.entity.grenade.GrenadeUniversalEntity grenade) {
        //? if >=26 {
        var id = grenade.getFilling().id();
        return id.getNamespace().equals("hbm") ? id.getPath() : id.toString();
        //?} else {
        /*return grenade.getFilling().name().toLowerCase(java.util.Locale.ROOT);
        *///?}
    }
}
