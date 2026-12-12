package acup.gunfeel.smoke;

import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;

/** The blast's hole in the smoke ({@link SmokeHoleBase}, core) as 1.7.10's explosions call it (26.2: SmokeHole). */
public final class SmokeHole extends SmokeHoleBase {
    private SmokeHole() {
    }

    /** A blast of this reach (where it hurts, in blocks) went off. */
    public static void blast(WorldServer level, Vec3 at, float reach) {
        if (at == null) return;
        blast(level, at.xCoord, at.yCoord, at.zCoord, reach);
    }
}
