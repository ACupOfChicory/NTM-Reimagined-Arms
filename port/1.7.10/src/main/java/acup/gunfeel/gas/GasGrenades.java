package acup.gunfeel.gas;

import acup.gunfeel.smoke.SmokeKind;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;

/**
 * The GL-54's gas and smoke grenades let their cloud out ({@link GasGrenadesBase}, core), as 1.7.10 calls it (26.2:
 * GasGrenades). 26.2's burst of a grenade's bullet by its hit is the GL-54's to call (G7) with the bullet's kind
 * ({@link #cloudOf}), its point, face and flight: core's {@link GasGrenadesBase#burst}.
 */
public final class GasGrenades extends GasGrenadesBase {
    private GasGrenades() {
    }

    public static int spawn(WorldServer level, SmokeKind cloud, Vec3 at, Vec3 direction) {
        return spawn(level, cloud, at.xCoord, at.yCoord, at.zCoord, direction.xCoord, direction.yCoord, direction.zCoord);
    }
}
