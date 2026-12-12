package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.blocks.ModBlocks;
import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.entity.projectile.EntityCoin;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.items.weapon.sedna.factory.XFactoryAccelerator;
import com.hbm.tileentity.machine.TileEntityTesla;
import com.hbm.tileentity.turret.TileEntityTurretBaseNT;

import acup.gunfeel.BulletServer;
import acup.gunfeel.TestLog;
import net.minecraft.block.Block;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;

/** NTM's beams, beam turrets and Tesla arcs in a running server (BeamServer, BeamTurrets). */
public final class BeamCheck {
    private static final Logger LOG = LogManager.getLogger("BeamCheck");
    private static final int Y = 200;

    private final World level;
    private final int x, z;
    private final List<String> wrong = new ArrayList<>();

    private BeamCheck(World level) {
        this.level = level;
        x = level.getSpawnPoint().posX + 24;
        z = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) {
        LOG.info("the shots' log: {}", TestLog.set(false, true));
        BeamCheck c = new BeamCheck(server.worldServerForDimension(0));
        c.beams();
        c.coin();
        c.arcs();
        c.turrets();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    private void beams() {
        BulletConfig las = XFactoryEnergy.energy_las, tau = XFactoryAccelerator.tau_uranium;
        Shot open = shoot(las, Blocks.air, 10F);
        near("a laser at a mob 6 blocks away: its way", 5.4, open.length(), 0.3);
        same("a laser at a mob 6 blocks away: hurt", true, open.lost() > 0);
        Shot stone = shoot(las, Blocks.stone, 10F);
        near("a laser at stone: its way", 2.5, stone.length(), 0.01);
        same("a laser at stone: the mob behind", 0F, stone.lost());
        Shot glass = shoot(las, Blocks.glass, 10F);
        same("a laser through glass: the block", Blocks.glass, glass.left());
        near("a laser through glass: the mob behind", open.lost(), glass.lost(), 0.001);
        Shot fence = shoot(las, Blocks.leaves, 10F);
        near("a laser through leaves: the mob behind", open.lost(), fence.lost(), 0.001);
        Shot free = shoot(tau, Blocks.air, 12F), planks = shoot(tau, Blocks.planks, 12F);
        LOG.info("tau: {} free, {} past planks", free, planks);
        same("tau past planks: less", true, planks.lost() < free.lost());
        Shot broken = shoot(tau, Blocks.glass, 12F);
        same("tau through glass: the block", Blocks.air, broken.left());
        same("tau through glass: the mob behind is hurt", true, broken.lost() > 0);
    }

    /** a coin on the way: the beam it sends on is 1.25 of this one's */
    private void coin() {
        EntityZombie shooter = mob(0);
        EntityCoin coin = new EntityCoin(level);
        coin.setPosition(x + 0.5, Y + shooter.getEyeHeight() - 0.1, z + 4.5);
        level.spawnEntityInWorld(coin);
        EntityZombie target = mob(8);
        try {
            BulletServer.forgetWear();
            EntityBulletBeamBase b = new EntityBulletBeamBase(shooter, XFactoryEnergy.energy_las, 8F, 0F, 0, 0, 0);
            near("a laser at a coin: its way", 3.2, b.beamLength, 0.01);
            float on = 0;
            for (Object e : level.loadedEntityList) if (e instanceof EntityBulletBeamBase n && n != b && !n.isDead) on = n.damage;
            near("the beam the coin sends on", 8F * XFactoryEnergy.energy_las.damageMult * 1.25F, on, 0.001);
        } finally {
            coin.setDead();
            shooter.setDead();
            target.setDead();
            for (Object e : level.loadedEntityList) if (e instanceof EntityBulletBeamBase n) n.setDead();
        }
    }

    private void arcs() {
        same("an arc in the open", true, arc(Blocks.air));
        same("an arc at stone", false, arc(Blocks.stone));
        same("an arc through leaves", true, arc(Blocks.leaves));
    }

    private boolean arc(Block wall) {
        EntityZombie target = mob(6);
        wall(wall);
        float before = target.getHealth();
        try {
            TileEntityTesla.zap(level, x + 0.5, Y + 1.5, z + 0.5, 9, null);
            return target.getHealth() < before;
        } finally {
            wall(Blocks.air);
            target.setDead();
        }
    }

    private void turrets() {
        for (Block block : new Block[] {ModBlocks.turret_maxwell, ModBlocks.turret_tauon}) {
            String name = block.getUnlocalizedName();
            level.setBlock(x, Y, z, block, 12, 2);
            TileEntityTurretBaseNT t = (TileEntityTurretBaseNT) level.getTileEntity(x, Y, z);
            LOG.info("{}: its pivot {}, loaded {}", name, t.getTurretPos(), t.getFirstConfigLoaded());
            try {
                same(name + " in the open", true, sees(t, Blocks.air));
                same(name + " at stone", false, sees(t, Blocks.stone));
                same(name + " through leaves", true, sees(t, Blocks.leaves));
                if (block != ModBlocks.turret_maxwell) continue;
                same(name + ": its shot in the open", true, fires(t, Blocks.air) > 0);
                same(name + ": its shot at stone", 0F, fires(t, Blocks.stone));
                same(name + ": its shot through glass", true, fires(t, Blocks.glass) > 0);
            } finally {
                level.setBlockToAir(x, Y, z);
            }
        }
    }

    private boolean sees(TileEntityTurretBaseNT t, Block wall) {
        EntityZombie target = mob(12);
        wall(wall);
        try {
            return t.entityInLOS(target);
        } finally {
            wall(Blocks.air);
            target.setDead();
        }
    }

    private float fires(TileEntityTurretBaseNT t, Block wall) {
        EntityZombie target = mob(12);
        wall(wall);
        t.power = t.getMaxPower();
        t.target = target;
        float before = target.getHealth();
        try {
            t.updateFiringTick();
            return before - target.getHealth();
        } finally {
            t.target = null;
            wall(Blocks.air);
            target.setDead();
        }
    }

    private record Shot(Block left, double length, float lost) {
    }

    /** a beam along +z from a mob's eyes, the block 2.5 ahead, a mob 6 ahead */
    private Shot shoot(BulletConfig round, Block wall, float damage) {
        EntityZombie shooter = mob(0), target = mob(6);
        BulletServer.forgetWear();
        wall(wall);
        float before = target.getHealth();
        try {
            EntityBulletBeamBase b = new EntityBulletBeamBase(shooter, round, damage, 0F, 0, 0, 0);
            return new Shot(level.getBlock(x, Y + 1, z + 3), b.beamLength, before - target.getHealth());
        } finally {
            wall(Blocks.air);
            shooter.setDead();
            target.setDead();
        }
    }

    // 5 wide and high: round it no arc goes
    private void wall(Block block) {
        int meta = block == Blocks.leaves ? 4 : 0;
        for (int dx = -2; dx <= 2; dx++)
            for (int dy = -1; dy <= 3; dy++) level.setBlock(x + dx, Y + dy, z + 3, block, meta, 2);
    }

    private EntityZombie mob(double ahead) {
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(x + 0.5, Y, z + 0.5 + ahead, 0F, 0F);
        level.spawnEntityInWorld(m);
        return m;
    }

    private void same(String what, Object want, Object got) {
        LOG.info("{}: {}", what, got);
        if (!want.equals(got)) wrong.add(what + ": " + got + ", not " + want);
    }

    private void near(String what, double want, double got, double by) {
        LOG.info("{}: {} ({})", what, got, want);
        if (Math.abs(want - got) > by) wrong.add(what + ": " + got + ", not " + want);
    }
}
