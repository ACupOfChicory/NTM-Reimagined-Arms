package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import net.minecraft.entity.player.EntityPlayer;

/**
 * The share of a shot's kick the player takes: 26.2's Prone.recoil and Prone.cameraRecoil (power armour and lying down
 * make it smaller). Both come with the server's parts (F1 lying down, F2 armour); till then the whole kick.
 */
final class KickShare {
    private KickShare() {
    }

    static float model(@Nullable EntityPlayer player) {
        return 1F;
    }

    static float camera(@Nullable EntityPlayer player) {
        return 1F;
    }
}
