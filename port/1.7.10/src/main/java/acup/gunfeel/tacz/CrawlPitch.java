// SPDX-License-Identifier: GPL-3.0-only
// Copied from TaCZ (Timeless and Classics Zero), MCModderAnchor/TACZ and contributors, GPL-3.0.
// https://github.com/MCModderAnchor/TACZ, revision 19f14c8, src/main/java/com/tacz/guns/mixin/client/MouseHandlerMixin.java:
// getCrawlPitch. Changes: the package and class; it holds the view only while the player lies down on the prone key
// (TaCZ: in any crawling pose, a trapdoor's too), within the mod's server keys proneMaxUp and proneMaxDown (TaCZ's
// CrawlMaxUpAngle and CrawlMaxDownAngle); the mouse handler's mixin is the mod's MixinMouseTurn; the clamp itself is
// apart, for the tests. For 1.7.10: the input is as 26.2's Entity.turn takes it, down positive; 1.7.10's setAngles
// subtracts its pitch, so its caller turns the sign on the way in and out.
package acup.gunfeel.tacz;

import acup.gunfeel.Prone;
import acup.gunfeel.ProneClient;
import net.minecraft.client.entity.EntityPlayerSP;

public final class CrawlPitch {
    private CrawlPitch() {
    }

    public static double getCrawlPitch(EntityPlayerSP player, double pitch) {
        boolean crawling = ProneClient.localLying() && Prone.lying(player);
        if (!crawling) {
            return pitch;
        }
        return clamp(pitch, player.rotationPitch, Prone.maxUp(), Prone.maxDown());
    }

    static double clamp(double pitch, double currentPitch, float maxUp, float maxDown) {
        double minPitch = -maxUp;
        double maxPitch = maxDown;
        double minInput = Math.min(0, (minPitch - currentPitch) / 0.15F);
        double maxInput = Math.max(0, (maxPitch - currentPitch) / 0.15F);
        return Math.max(minInput, Math.min(maxInput, pitch));
    }
}
