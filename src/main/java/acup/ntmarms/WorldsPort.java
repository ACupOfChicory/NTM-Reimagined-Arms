package acup.ntmarms;

import acup.ntmarms.host.WorldView;
import acup.ntmarms.host.Worlds;

/** 26.2's view of a level for core. */
final class WorldsPort implements Worlds.Port {
    @Override
    public WorldView world(Object level) {
        return Wiring.world((net.minecraft.world.level.Level) level);
    }
}
