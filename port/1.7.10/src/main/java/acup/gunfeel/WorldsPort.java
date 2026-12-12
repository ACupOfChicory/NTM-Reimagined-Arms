package acup.gunfeel;

import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import net.minecraft.world.World;

/** 1.7.10's view of a level for core. */
final class WorldsPort implements Worlds.Port {
    @Override
    public WorldView world(Object level) {
        return new LevelWorld((World) level);
    }
}
