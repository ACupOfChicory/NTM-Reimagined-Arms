package acup.gunfeel.gas;

import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;

/** A bullet's path and a blast stir the gas clouds ({@link GasStirBase}, core) as 1.7.10 calls it (26.2: GasStir). */
public final class GasStir extends GasStirBase {
    private GasStir() {
    }

    public static void bullet(WorldServer level, Vec3 from, Vec3 to) {
        if (from == null || to == null) return;
        bullet(level, from.xCoord, from.yCoord, from.zCoord, to.xCoord, to.yCoord, to.zCoord);
    }

    public static void blast(WorldServer level, Vec3 at, float reach) {
        if (at == null) return;
        blast(level, at.xCoord, at.yCoord, at.zCoord, reach);
    }
}
