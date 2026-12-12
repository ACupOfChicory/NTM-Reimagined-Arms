package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/** NTM's bullets in a running server, each fired by a mob and ticked once by hand. */
public final class BulletCheck {
    private static final Logger LOG = LogManager.getLogger("BulletCheck");
    private static final int Y = 200;

    private final World level;
    private final int x, z;
    private final BulletConfig round;
    private final List<String> wrong = new ArrayList<>();

    private BulletCheck(World level) {
        this.level = level;
        x = level.getSpawnPoint().posX;
        z = level.getSpawnPoint().posZ;
        BulletConfig found = null;
        for (BulletConfig c : BulletConfig.configs) {
            if (c.velocity != 10F || c.onImpact != null || c.onEntityHit == null || c.projectilesMax != 1) continue;
            found = c;
            break;
        }
        if (found == null) throw new IllegalStateException("no plain bullet among NTM's rounds");
        round = found;
    }

    public static void run(MinecraftServer server) {
        BulletCheck c = new BulletCheck(server.worldServerForDimension(0));
        c.pointBlank();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    /** MixinThrowableHit: the first tick's path is from the shooter's eyes. */
    private void pointBlank() {
        expect("a mob 5 blocks away", true, hit(5, 0.75, false));
        expect("a mob the bullet starts in", true, hit(0.5, 0.75, false));
        expect("a mob behind a block between the eyes and the muzzle", false, hit(4, 1.8, true));
        expect("a mob behind no block, the same muzzle", true, hit(4, 1.8, false));
    }

    private void expect(String what, boolean want, boolean got) {
        LOG.info("{}: {}", what, got ? "hit" : "not hit");
        if (want != got) wrong.add(what + ": " + (got ? "hit" : "not hit"));
    }

    /** a shot along +z at a mob {@code gap} away, the bullet made {@code front} before the eyes; a stone in the next block */
    private boolean hit(double gap, double front, boolean stone) {
        EntityZombie shooter = mob(0), target = mob(gap);
        if (stone) level.setBlock(x, Y + 1, z + 1, Blocks.stone);
        EntityBulletBaseMK4 bullet = new EntityBulletBaseMK4(shooter, round, 5F, 0F, 0, 0, front);
        level.spawnEntityInWorld(bullet);
        float before = target.getHealth();
        try {
            bullet.onUpdate();
            return target.getHealth() < before;
        } finally {
            if (stone) level.setBlockToAir(x, Y + 1, z + 1);
            shooter.setDead();
            target.setDead();
            bullet.setDead();
        }
    }

    private EntityZombie mob(double ahead) {
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(x + 0.5, Y, z + 0.5 + ahead, 0F, 0F);
        level.spawnEntityInWorld(m);
        return m;
    }
}
