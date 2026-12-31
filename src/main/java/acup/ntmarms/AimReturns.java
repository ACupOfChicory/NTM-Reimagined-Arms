package acup.ntmarms;

import java.util.Map;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.google.common.collect.MapMaker;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

// Each player's AimReturn. Server thread only: NTM handles its key packets there, as it ticks the guns.
public final class AimReturns {
    private static final Map<ServerPlayer, AimReturn> PLAYERS = perPlayer();

    private AimReturns() {
    }

    // by the object, not equals: a player come back to life equals the dead one (the same id), and a press the dead one
    // had waiting is not theirs
    static <K> Map<K, AimReturn> perPlayer() {
        return new MapMaker().weakKeys().makeMap();
    }

    public static void key(ServerPlayer player, boolean down) {
        ItemStack held = player.getMainHandItem();
        PLAYERS.computeIfAbsent(player, p -> new AimReturn()).key(down && !player.isSpectator(),
                held.getItem() instanceof GunBaseNTItem && GunBaseNTItem.getIsEquipped(held));
    }

    // the gun in the player's hand has ticked: NTM has drawn it and marked its keys as up
    public static void ticked(ServerPlayer player, GunBaseNTItem gun, ItemStack stack) {
        AimReturn aim = PLAYERS.get(player);
        if (aim == null || !aim.take()) return;
        // only the plain aim, as in MixinHoldAim; a corrupted gun asleep takes no key at all
        if (gun.getConfig(stack, 0).getPressTertiary(stack) != Lego.LAMBDA_TOGGLE_AIM || asleep(gun, stack)) return;
        GunBaseNTItem.setTertiary(stack, 0, true); // the key is down: the aim comes back after a reload too
        if (GunBaseNTItem.getState(stack, 0) != GunBaseNTItem.GunState.RELOADING) GunBaseNTItem.setIsAiming(stack, true);
    }

    private static boolean asleep(GunBaseNTItem gun, ItemStack stack) {
        //? if >=26 {
        return com.hbm.items.weapon.sedna.CorruptedWeapons.isDormant(stack);
        //?} else {
        /*return gun.isInert(stack);
        *///?}
    }
}
