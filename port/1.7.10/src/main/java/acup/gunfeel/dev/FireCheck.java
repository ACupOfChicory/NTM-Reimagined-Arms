package acup.gunfeel.dev;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory40mm;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import acup.gunfeel.fire.FireLumps;
import acup.gunfeel.fire.FireOver;
import acup.gunfeel.fire.FireSupport;
import acup.gunfeel.fire.StickyFuel;
import acup.gunfeel.smoke.SmokeClouds;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;

/** The server's fire (G5): fuel stuck on a body, lumps on a block, fire laid over fire, NTM's calls through our mixins. */
public final class FireCheck {
    private static final Logger LOG = LogManager.getLogger("FireCheck");
    private static final int Y = 200;
    private final WorldServer level;
    private final int x0, z0;
    private final List<String> wrong = new ArrayList<>();

    private FireCheck(WorldServer level) {
        this.level = level;
        x0 = level.getSpawnPoint().posX + 40;
        z0 = level.getSpawnPoint().posZ;
        // napalm goes out in the rain
        level.getWorldInfo().setRaining(false);
        level.getWorldInfo().setThundering(false);
    }

    public static void run(MinecraftServer server) {
        FireCheck c = new FireCheck(server.worldServerForDimension(0));
        try {
            c.stuck();
            c.lumps();
            c.over();
            c.support();
            c.gas();
            c.ntm();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        } finally {
            FireLumps.clear();
            StickyFuel.clear();
            for (Object o : new ArrayList<>(c.level.loadedEntityList))
                if (o instanceof EntityFireLingering || o instanceof EntityPig || o instanceof EntityBulletBaseMK4) ((net.minecraft.entity.Entity) o).setDead();
            SmokeClouds all = SmokeClouds.get(c.level);
            if (all != null) for (SmokeClouds.Cloud cloud : new ArrayList<>(all.clouds())) all.remove(cloud.id);
        }
        if (!c.wrong.isEmpty()) throw new AssertionError(c.wrong.size() + " wrong:\n" + String.join("\n", c.wrong));
    }

    private void is(String what, Object want, Object got) {
        if (!want.equals(got)) wrong.add(what + ": want " + want + ", got " + got);
        else LOG.info("{}: {}", what, got);
    }

    private EntityPig pig(double x, double z) {
        EntityPig pig = new EntityPig(level);
        pig.setLocationAndAngles(x, Y + 1, z, 0F, 0F);
        level.spawnEntityInWorld(pig);
        return pig;
    }

    private int fires() {
        int n = 0;
        for (Object o : level.loadedEntityList) if (o instanceof EntityFireLingering f && !f.isDead) n++;
        return n;
    }

    private EntityBulletBaseMK4 bullet(BulletConfig config, double x, double y, double z) {
        EntityBulletBaseMK4 b = new EntityBulletBaseMK4(level, config, 1F, 0F, 0F, 0F);
        b.setPosition(x, y, z);
        b.motionX = 0;
        b.motionY = -0.5;
        b.motionZ = 0;
        return b;
    }

    // napalm on a pig: stuck, keeps NTM's fire going, lies down as NTM's lingering fire where it dies
    private void stuck() {
        level.setBlock(x0, Y, z0, Blocks.stone);
        EntityPig pig = pig(x0 + 0.5, z0 + 0.5);
        StickyFuel.stick(pig, Vec3.createVectorHelper(pig.posX + 0.4, pig.posY + 0.5, pig.posZ), StickyFuel.NAPALM);
        is("a lump stuck", 1, StickyFuel.count(pig));
        StickyFuel.tick();
        is("NTM's fire kept", true, HbmLivingProps.getData(pig).fire > 0);
        int before = fires();
        pig.attackEntityFrom(net.minecraft.util.DamageSource.outOfWorld, 1000F);
        is("lingering fire where it died", before + 1, fires());
    }

    // a lump on a block's top: lies, finds the lingering fire it lies in, goes out with it
    private void lumps() {
        int x = x0 + 5;
        level.setBlock(x, Y, z0, Blocks.stone);
        FireLumps.lieForCheck(level, StickyFuel.NAPALM, x + 0.5, Y + 1, z0 + 0.5, x, Y, z0, 1);
        is("lumps lying", 1, FireLumps.counts(level)[0]);
        EntityFireLingering fire = new EntityFireLingering(level).setArea(2F, 1F).setDuration(15).setType(EntityFireLingering.TYPE_DIESEL);
        fire.setPosition(x + 0.5, Y + 1, z0 + 0.5);
        level.spawnEntityInWorld(fire);
        for (int k = 0; k < 12; k++) tickLumps();
        is("the lump found its fire", 1, FireLumps.counts(level)[1]);
        fire.setDead();
        tickLumps();
        is("the lump out with its fire", 0, FireLumps.counts(level)[0]);
    }

    private static void tickLumps() {
        try {
            Method m = FireLumps.class.getDeclaredMethod("tick");
            m.setAccessible(true);
            m.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private void over() {
        double[] d2 = {0.1, 0.2, 0.3};
        float[] w = {2F, 2F, 2F};
        is("a shell's fire beside two", -1, invokeOver(d2, w, 2, true, 2F));
        is("a shell's fire over the third", 0, invokeOver(d2, w, 3, true, 2F));
        is("a stream's over the nearest", 0, invokeOver(d2, w, 3, false, 2F));
        int x = x0 + 10;
        EntityFireLingering fire = new EntityFireLingering(level).setArea(2F, 1F).setDuration(20).setType(EntityFireLingering.TYPE_DIESEL);
        fire.setPosition(x + 0.5, Y + 1, z0 + 0.5);
        level.spawnEntityInWorld(fire);
        List<Object> found = new ArrayList<>();
        found.add(fire);
        is("a stream's fire kept as one (NTM lays none)", false, FireOver.blocking(found, false, Vec3.createVectorHelper(x + 0.5, Y + 1, z0 + 0.5), 100, EntityFireLingering.TYPE_DIESEL, 2F).isEmpty());
        is("its time made longer", true, fire.maxAge >= 100);
    }

    // a block taken from under a lump and a lingering fire: both go; a fire in the air stays
    private void support() {
        int x = x0 + 30;
        level.setBlock(x, Y, z0, Blocks.stone);
        FireLumps.lieForCheck(level, StickyFuel.NAPALM, x + 0.5, Y + 1, z0 + 0.5, x, Y, z0, 1);
        EntityFireLingering fire = new EntityFireLingering(level).setArea(1F, 1F).setDuration(200).setType(EntityFireLingering.TYPE_DIESEL);
        fire.setPosition(x + 0.5, Y + 1, z0 + 0.5);
        level.spawnEntityInWorld(fire);
        EntityFireLingering floating = new EntityFireLingering(level).setArea(1F, 1F).setDuration(200).setType(EntityFireLingering.TYPE_DIESEL);
        floating.setPosition(x + 0.5, Y + 10, z0 + 0.5);
        level.spawnEntityInWorld(floating);
        level.setBlock(x, Y + 9, z0 + 3, Blocks.stone);
        int lying = FireLumps.counts(level)[0];
        level.setBlockToAir(x, Y, z0);
        is("the lump gone with its block", lying - 1, FireLumps.counts(level)[0]);
        is("the fire out with its block", true, fire.isDead);
        is("the fire in the air kept", false, floating.isDead);
        is("FireSupport knows it", true, FireSupport.known(level) >= 1);
        level.setBlockToAir(x, Y + 9, z0 + 3);
    }

    // the flamer's gas bullet rises (MixinFlamerGas); diesel's falls
    private void gas() {
        is("no NTM gravity on gas", 0.0, bullet(XFactoryFlamer.flame_gas, 0, 0, 0).getGravityVelocity());
        double rise = flown(XFactoryFlamer.flame_gas), fall = flown(XFactoryFlamer.flame_diesel);
        LOG.info("gas {} diesel {} over 8 ticks", rise, fall);
        is("the gas rose", true, rise > 0);
        is("the gas above diesel", true, rise > fall);
    }

    private double flown(BulletConfig config) {
        int x = x0 + 35;
        EntityBulletBaseMK4 b = bullet(config, x + 0.5, Y + 20, z0 + 0.5);
        b.motionX = 0.5;
        b.motionY = 0;
        level.spawnEntityInWorld(b);
        double y0 = b.posY;
        for (int k = 0; k < 8 && !b.isDead; k++) level.updateEntityWithOptionalForce(b, true);
        double dy = b.posY - y0;
        b.setDead();
        return dy;
    }

    private static int invokeOver(double[] d2, float[] w, int n, boolean shell, float width) {
        try {
            Method m = FireOver.class.getDeclaredMethod("over", double[].class, float[].class, int.class, boolean.class, float.class);
            m.setAccessible(true);
            return (Integer) m.invoke(null, d2, w, n, shell, width);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    // NTM's own calls, through our mixins
    private void ntm() throws ReflectiveOperationException {
        // the Daybreaker's fire on a mob (MixinDaybreakerFire)
        int x = x0 + 15;
        level.setBlock(x, Y, z0, Blocks.stone);
        EntityPig pig = pig(x + 0.5, z0 + 0.5);
        EntityBulletBaseMK4 shell = bullet(XFactoryFlamer.flame_daybreaker_napalm, x + 0.5, Y + 1.5, z0 + 0.5);
        int before = fires();
        XFactoryFlamer.spawnFire(shell, new MovingObjectPosition(pig), 2F, 1F, 100, EntityFireLingering.TYPE_DIESEL);
        is("the Daybreaker's fire at a mob's feet", before + 1, fires());
        pig.setDead();
        // a stream's napalm hitting a block's top (MixinStickyFuelHit, through NTM's onImpact)
        x = x0 + 20;
        level.setBlock(x, Y, z0, Blocks.stone);
        EntityBulletBaseMK4 napalm = bullet(XFactoryFlamer.flame_napalm, x + 0.5, Y + 1.2, z0 + 0.5);
        level.spawnEntityInWorld(napalm);
        Method impact = EntityBulletBaseMK4.class.getDeclaredMethod("onImpact", MovingObjectPosition.class);
        impact.setAccessible(true);
        impact.invoke(napalm, new MovingObjectPosition(x, Y, z0, 1, Vec3.createVectorHelper(x + 0.5, Y + 1, z0 + 0.5)));
        is("napalm's lumps on the block", true, FireLumps.counts(level)[0] >= 1);
        // a 40 mm white phosphorus round's smoke (MixinWp40mm)
        x = x0 + 25;
        level.setBlock(x, Y, z0, Blocks.stone);
        SmokeClouds all = SmokeClouds.of(level);
        int clouds = all.clouds().size();
        EntityBulletBaseMK4 wp = bullet(XFactory40mm.g40_phosphorus, x + 0.5, Y + 1.2, z0 + 0.5);
        level.spawnEntityInWorld(wp);
        XFactory40mm.spawnFire(wp, new MovingObjectPosition(x, Y, z0, 1, Vec3.createVectorHelper(x + 0.5, Y + 1, z0 + 0.5)), true, 100);
        is("the 40 mm WP round's smoke", true, all.clouds().size() > clouds);
    }
}
