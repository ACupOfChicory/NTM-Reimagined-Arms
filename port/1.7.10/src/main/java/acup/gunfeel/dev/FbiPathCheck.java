package acup.gunfeel.dev;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.entity.mob.EntityFBI;

import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.PathEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/**
 * NTM's FBI agent's path put back in (MixinFbiPath): its target a block away from where it was searched for, the same
 * path; five blocks away, a new one. NTM's own search gives a new path each tick the target's block changes.
 */
public final class FbiPathCheck {
    private static final Logger LOG = LogManager.getLogger("FbiPathCheck");

    private FbiPathCheck() {
    }

    public static void run(MinecraftServer server) {
        WorldServer level = server.worldServerForDimension(0);
        int x0 = (level.getSpawnPoint().posX + 280) & ~15, z0 = level.getSpawnPoint().posZ & ~15, y = 100;
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++) {
                level.setBlock(x, y - 1, z, Blocks.stone, 0, 2);
                for (int dy = 0; dy < 3; dy++) level.setBlock(x, y + dy, z, Blocks.air, 0, 2);
            }
        EntityFBI agent = new EntityFBI(level);
        agent.setPosition(x0 + 1.5, y, z0 + 8.5);
        level.spawnEntityInWorld(agent);
        EntityZombie target = new EntityZombie(level);
        target.setPosition(x0 + 6.5, y, z0 + 8.5);
        level.spawnEntityInWorld(target);
        agent.setAttackTarget(target);

        agent.onUpdate();
        PathEntity first = agent.getNavigator().getPath();
        target.setPosition(x0 + 7.5, y, z0 + 8.5);
        agent.setAttackTarget(target);
        agent.onUpdate();
        PathEntity near = agent.getNavigator().getPath();
        target.setPosition(x0 + 12.5, y, z0 + 8.5);
        agent.setAttackTarget(target);
        agent.onUpdate();
        PathEntity far = agent.getNavigator().getPath();
        agent.setDead();
        target.setDead();
        String line = "a path " + (first != null) + "; a block on, the same " + (near == first) + "; five on, a new one " + (far != first && far != null);
        if (first == null || near != first || far == first || far == null) throw new AssertionError(line);
        LOG.info(line);
    }
}
