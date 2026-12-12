package acup.gunfeel.dev;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;

import acup.gunfeel.BlockHit;
import acup.gunfeel.BulletServer;
import acup.gunfeel.PassableClip;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.TestLog;
import net.minecraft.block.Block;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Vec3;
import net.minecraft.world.IWorldAccess;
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
            if (c.ammo == null || c.velocity != 10F || c.onImpact != null || c.onEntityHit == null || c.projectilesMax != 1
                    || c.ricochetAngle > 5F || c.onRicochet != BulletConfig.LAMBDA_STANDARD_RICOCHET) continue;
            found = c;
            break;
        }
        if (found == null) throw new IllegalStateException("no plain bullet among NTM's rounds");
        round = found;
        LOG.info("the round: {} {}, spectral {}, penetrates {}, ricochet {}", round.id, round.ammo.toStack(), round.isSpectral,
                round.doesPenetrate, round.ricochetAngle);
    }

    public static void run(MinecraftServer server) {
        LOG.info("the shots' log: {}", TestLog.set(false, true));
        BulletCheck c = new BulletCheck(server.worldServerForDimension(0));
        c.pointBlank();
        c.blocks();
        c.ricochets();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    /** MixinThrowableHit: the first tick's path is from the shooter's eyes. */
    private void pointBlank() {
        expect("a mob 5 blocks away", true, hit(5, 0.75, false));
        expect("a mob the bullet starts in", true, hit(0.5, 0.75, false));
        expect("a mob behind a block between the eyes and the muzzle", false, hit(4, 1.8, true));
        expect("a mob behind no block, the same muzzle", true, hit(4, 1.8, false));
    }

    /** BulletServer.clip and the bullet rules: a shot at a block three blocks ahead, over a floor of nothing */
    private void blocks() {
        BulletServer.forgetWear();
        double mult = ReaimTimes.number("bulletSpeed", 1.6F);
        Shot open = shoot(Blocks.air, 0, 20F, 1);
        near("the bullet's speed, blocks a tick", round.velocity * mult, open.z() - open.from());
        Shot stone = shoot(Blocks.stone, 0, 1F, 1);
        same("a weak bullet at stone: the block", Blocks.stone, stone.left());
        same("a weak bullet at stone: stopped", true, stone.dead());
        Shot planks = shoot(Blocks.planks, 0, 60F, 1);
        same("a strong bullet at planks: flies on", false, planks.dead());
        same("a strong bullet at planks: lost damage", true, planks.damage() < 60F && planks.damage() > 0F);
        Shot glass = shoot(Blocks.glass, 0, 30F, 1);
        same("glass: broken", Blocks.air, glass.left());
        same("glass: the bullet flies on", false, glass.dead());
        same("a melon after three hits", Blocks.melon_block, shoot(Blocks.melon_block, 0, 5F, 3).left());
        same("a melon after four hits", Blocks.air, shoot(Blocks.melon_block, 0, 5F, 4).left());
        same("leaves stay", Blocks.leaves, shoot(Blocks.leaves, 4, 5F, 2).left());
        same("leaves stop no bullet", false, shoot(Blocks.leaves, 4, 5F, 1).dead());
        List<BlockHit> passed = new ArrayList<>();
        Block slab = Blocks.stone_slab;
        level.setBlock(x, Y, z, slab, 0, 2);
        BlockHit over = PassableClip.clip(level, at(0.5, 0.7, -2), at(0.5, 0.7, 3), passed::add);
        BlockHit into = PassableClip.clip(level, at(0.5, 0.3, -2), at(0.5, 0.3, 3), passed::add);
        same("over a lower slab", true, over.miss());
        same("into a lower slab, its side", 2, into.miss() ? -1 : into.sideHit);
        level.setBlock(x, Y, z, Blocks.fence, 0, 2);
        same("a lone fence post, beside it", true, PassableClip.clip(level, at(0.2, 0.5, -2), at(0.2, 0.5, 3)).miss());
        same("a lone fence post, on it", false, PassableClip.clip(level, at(0.5, 0.5, -2), at(0.5, 0.5, 3)).miss());
        level.setBlock(x - 1, Y, z, Blocks.fence, 0, 2);
        same("a fence's rail", false, PassableClip.clip(level, at(0.2, 0.85, -2), at(0.2, 0.85, 3)).miss());
        same("between a fence's rails", true, PassableClip.clip(level, at(0.2, 0.65, -2), at(0.2, 0.65, 3)).miss());
        same("over a fence, under the top of its box", true, PassableClip.clip(level, at(0.5, 1.2, -2), at(0.5, 1.2, 3)).miss());
        level.setBlockToAir(x - 1, Y, z);
        level.setBlockToAir(x, Y, z);
    }

    /** a shot along the ground at three degrees: off iron with our sound, off stone with NTM's, not off dirt */
    private void ricochets() {
        same("off iron", "ntmgunfeel:bullet.ricochet.steel", graze(Blocks.iron_block));
        same("off stone", "hbm:weapon.ricochet", graze(Blocks.stone));
        same("off dirt", "stopped", graze(Blocks.dirt));
    }

    private String graze(Block ground) {
        List<String> heard = new ArrayList<>();
        IWorldAccess ear = (IWorldAccess) Proxy.newProxyInstance(BulletCheck.class.getClassLoader(), new Class<?>[] {IWorldAccess.class}, (p, m, a) -> {
            if (m.getName().equals("playSound")) heard.add((String) a[0]);
            return m.getName().equals("equals") ? p == a[0] : m.getName().equals("hashCode") ? 1 : null;
        });
        for (int i = 0; i < 6; i++) level.setBlock(x, Y, z + i, ground, 0, 2);
        EntityZombie shooter = mob(0);
        EntityBulletBaseMK4 b = new EntityBulletBaseMK4(shooter, round, 1F, 0F, 0, 0, 0);
        b.damage = 1F;
        b.setPosition(x + 0.5, Y + 1.1, z + 0.5);
        b.motionX = 0;
        b.motionY = -0.05;
        b.motionZ = 1;
        level.spawnEntityInWorld(b);
        // past the first tick, its shooter gone: its path would begin at the shooter's eyes
        b.ticksInAir = 1;
        shooter.setDead();
        level.addWorldAccess(ear);
        try {
            b.onUpdate();
            return b.isDead ? "stopped" : b.motionY <= 0 ? "flew on" : String.join(" ", heard);
        } finally {
            level.removeWorldAccess(ear);
            b.setDead();
            shooter.setDead();
            for (int i = 0; i < 6; i++) level.setBlockToAir(x, Y, z + i);
        }
    }

    private Vec3 at(double dx, double dy, double dz) {
        return Vec3.createVectorHelper(x + dx, Y + dy, z + dz);
    }

    private record Shot(Block left, boolean dead, double from, double z, float damage) {
    }

    /** {@code shots} bullets of that damage along +z from 3 blocks before the block, the last one told of */
    private Shot shoot(Block block, int meta, float damage, int shots) {
        EntityZombie shooter = mob(0);
        BulletServer.forgetWear();
        level.setBlock(x, Y + 1, z + 3, block, meta, 2);
        Shot out = null;
        try {
            for (int i = 0; i < shots; i++) {
                EntityBulletBaseMK4 b = new EntityBulletBaseMK4(shooter, round, damage, 0F, 0, 0, 0);
                b.setPosition(x + 0.5, Y + 1.5, z + 0.5);
                b.damage = damage;
                level.spawnEntityInWorld(b);
                double from = b.posZ;
                b.onUpdate();
                out = new Shot(level.getBlock(x, Y + 1, z + 3), b.isDead, from, b.posZ, b.damage);
                b.setDead();
            }
        } finally {
            level.setBlockToAir(x, Y + 1, z + 3);
            shooter.setDead();
        }
        return out;
    }

    private void same(String what, Object want, Object got) {
        LOG.info("{}: {}", what, got);
        if (!want.equals(got)) wrong.add(what + ": " + got + ", not " + want);
    }

    private void near(String what, double want, double got) {
        LOG.info("{}: {} ({})", what, got, want);
        if (Math.abs(want - got) > 0.05) wrong.add(what + ": " + got + ", not " + want);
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
