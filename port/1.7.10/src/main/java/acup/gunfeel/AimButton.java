package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.handler.HbmKeybinds;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.compat.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/**
 * aimOnRightButton: NTM puts the aim on the gun's third key (the middle mouse button) and the gun's second action on
 * its second key (the right button). For a gun that aims, the two keys swap: the right button aims and the second
 * action goes to the middle button. A gun that does not aim keeps its second action on the right button. The swap a
 * button got when it went down holds until it is let go, and NTM's key is down while any button that stands for it is:
 * a gun switched with a button held still gets the release of what that button pressed ({@link AimSwap}).
 */
public final class AimButton {
    private static final AimSwap SWAP = new AimSwap();

    private AimButton() {
    }

    /** what NTM is told of one of its keys, {@code down} now (MixinAimButton); 1.7.10's keys are asked, not sent */
    public static boolean pressed(EnumKeybind key, boolean down) {
        if (key != EnumKeybind.GUN_SECONDARY && key != EnumKeybind.GUN_TERTIARY) return down;
        SWAP.update(0, HbmKeybinds.gunSecondaryKey.getIsKeyPressed(), AimButton::swaps);
        return SWAP.update(1, HbmKeybinds.gunTertiaryKey.getIsKeyPressed(), AimButton::swaps)[key == EnumKeybind.GUN_SECONDARY ? 0 : 1];
    }

    private static boolean swaps() {
        return swapFor(Minecraft.getMinecraft().thePlayer);
    }

    static boolean swapFor(@Nullable EntityPlayer player) {
        if (player == null || !Feature.HOLD_AIM.on()) return false;
        ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemGunBaseNT gun)) return false;
        Config.select(GunFeelClient.gunId(gun));
        return Config.enabled && Config.aimOnRightButton && aims(gun, held);
    }

    // the gun aims: one of its configs has something on the third key (NTM puts only the aim there)
    static boolean aims(ItemGunBaseNT gun, ItemStack stack) {
        for (int i = 0; i < gun.getConfigCount(); i++)
            if (gun.getConfig(stack, i).getPressTertiary(stack) != null) return true;
        return false;
    }
}
