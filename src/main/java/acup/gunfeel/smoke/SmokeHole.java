package acup.gunfeel.smoke;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** The blast's hole in the smoke ({@link SmokeHoleBase}, core) as 26.2's explosions call it. */
public final class SmokeHole extends SmokeHoleBase {
    private SmokeHole() {
    }

    /** A blast of this reach (where it hurts, in blocks) went off. */
    public static void blast(ServerLevel level, Vec3 at, float reach) {
        if (at == null) return;
        blast(level, at.x, at.y, at.z, reach);
    }
}
