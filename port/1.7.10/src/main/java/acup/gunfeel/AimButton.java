package acup.gunfeel;

import com.hbm.handler.HbmKeybinds;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.compat.Feature;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

/**
 * aimOnRightButton (26.2's AimButton): NTM puts the aim on the gun's third key (the middle mouse button) and the gun's
 * second action on its second key (the right button). For a gun that aims, the two keys swap: the right button aims
 * and the second action goes to the middle button. A gun that does not aim keeps its second action on the right button.
 * The swap a button got when it went down holds until it is let go (core's AimSwap).
 * <p>
 * 1.7.10's NTM reads each key's state from ClientProxy.getIsKeyPressed (MixinAimButton) and sends what changed: here
 * the two buttons are read as they are and given as the keys they stand for.
 */
public final class AimButton {
    private AimButton() {}

    private static final AimSwap SWAP = new AimSwap();
    private static final boolean[] BUTTONS = new boolean[2];

    /** NTM's second (k 0) or third (k 1) key as the buttons now stand */
    public static boolean key(int k) {
        boolean[] keys = null;
        boolean[] now = {HbmKeybinds.gunSecondaryKey.getIsKeyPressed(), HbmKeybinds.gunTertiaryKey.getIsKeyPressed()};
        for (int b = 0; b < 2; b++) {
            if (now[b] == BUTTONS[b]) continue;
            BUTTONS[b] = now[b];
            keys = SWAP.update(b, now[b], () -> swapFor(Minecraft.getMinecraft().thePlayer));
        }
        if (keys == null) keys = SWAP.keys();
        return keys[k];
    }

    static boolean swapFor(EntityPlayer player) {
        if (player == null || !Feature.HOLD_AIM.on()) return false;
        ItemStack held = player.getHeldItem();
        if (held == null || !(held.getItem() instanceof ItemGunBaseNT gun)) return false;
        Config.select(GunFeelClient.gunId(held.getItem()));
        return Config.enabled && Config.aimOnRightButton && aims(gun, held);
    }

    // the gun aims: one of its configs has something on the third key (NTM puts only the aim there)
    static boolean aims(ItemGunBaseNT gun, ItemStack stack) {
        for (int i = 0; i < gun.getConfigCount(); i++)
            if (gun.getConfig(stack, i).getPressTertiary(stack) != null) return true;
        return false;
    }
}
