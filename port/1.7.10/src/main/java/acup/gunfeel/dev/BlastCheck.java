package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.entity.projectile.EntityBullet;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.explosion.vanillant.ExplosionVNT;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm.items.weapon.sedna.factory.Lego;

import acup.gunfeel.AmmoNames;
import acup.gunfeel.BulletServer;
import acup.gunfeel.ExplosiveAmmo;
import acup.gunfeel.GunshotRange;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.block.Block;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Explosion;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.ExplosionEvent;

/** Explosive rounds, NTM's old bullet, the shots' ranges and spread, and what a blast tells the suppression, in a running server. */
public final class BlastCheck {
    private static final Logger LOG = LogManager.getLogger("BlastCheck");
    private static final int Y = 200;

    private final World level;
    private final int x, z;
    private final List<String> wrong = new ArrayList<>();

    private BlastCheck(World level) {
        this.level = level;
        x = level.getSpawnPoint().posX;
        z = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) {
        BlastCheck c = new BlastCheck(server.worldServerForDimension(0));
        c.rounds();
        c.blasts();
        c.oldBullet();
        c.ranges();
        c.spread();
        c.sizes();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    private static BulletConfig round(EnumAmmo ammo) {
        for (BulletConfig c : BulletConfig.configs)
            if (c.ammo != null && c.ammo.item == ModItems.ammo_standard && c.ammo.meta == ammo.ordinal()) return c;
        throw new IllegalStateException("no round of " + ammo);
    }

    private void rounds() {
        same("a 40 mm shell's id", "hbm:ammo_standard_g40_he", AmmoNames.of(round(EnumAmmo.G40_HE)));
        same("a 40 mm shell: a launcher's", true, ExplosiveAmmo.heavy(round(EnumAmmo.G40_HE)));
        same("a 40 mm shell: a rocket", false, ExplosiveAmmo.rocket(round(EnumAmmo.G40_HE)));
        same("a rocket: a rocket", true, ExplosiveAmmo.rocket(round(EnumAmmo.ROCKET_HE)));
        same("a rifle's round: a launcher's", false, ExplosiveAmmo.heavy(round(EnumAmmo.R762_FMJ)));
        int shells = 0;
        TreeMap<Integer, String> heavy = new TreeMap<>();
        for (BulletConfig c : BulletConfig.configs) {
            if (ExplosiveAmmo.shell(c)) shells++;
            if (ExplosiveAmmo.heavy(c)) heavy.put(c.id, AmmoNames.of(c));
        }
        LOG.info("launchers' rounds: {}", heavy);
        same("the 240 mm shells among the rounds", true, shells >= 4);
    }

    /** the creature a shell strikes takes its contact and the blast, one beside it the blast alone */
    private void blasts() {
        for (EnumAmmo ammo : new EnumAmmo[] {EnumAmmo.G40_HE, EnumAmmo.ROCKET_HE}) {
            EntityZombie shooter = mob(0, -12), struck = mob(0, 4), beside = mob(1.5, 4);
            EntityBulletBaseMK4 b = new EntityBulletBaseMK4(shooter, round(ammo), 10F, 0F, 0, 0, 0);
            b.setPosition(x + 0.5, Y + 1, z + 3);
            b.motionX = b.motionY = 0;
            b.motionZ = 1;
            b.ticksInAir = 1;
            level.spawnEntityInWorld(b);
            for (int i = 0; i < 60 && !b.isDead; i++) {
                b.ticksExisted++; // the world's own; a rocket goes off on no creature in its first three ticks
                b.onUpdate();
            }
            float direct = lost(struck), near = lost(beside);
            LOG.info("{}: struck {}, beside {}, at {} of 4, the shell gone {}", ammo, direct, near, b.posZ - z - 0.5, b.isDead);
            same(ammo + " went off", true, b.isDead);
            same(ammo + " hurt the one beside", true, near > 0F);
            same(ammo + ": the struck one more than the one beside", true, direct > near * 1.2F);
            for (EntityZombie m : new EntityZombie[] {shooter, struck, beside}) m.setDead();
            b.setDead();
        }
    }

    private void oldBullet() {
        same("the old bullet at glass", "air, flew on", old(Blocks.glass, false));
        same("the old bullet at stone", "stone, stopped", old(Blocks.stone, false));
        same("a critical one at stone", "stone, flew on", old(Blocks.stone, true));
        EntityZombie shooter = mob(0, 0), target = mob(0, 4);
        EntityBullet b = bullet(shooter, false);
        b.onUpdate();
        LOG.info("the old bullet at a mob: {}", lost(target));
        same("the old bullet hurt the mob", true, lost(target) > 0F);
        b.setDead();
        shooter.setDead();
        target.setDead();
    }

    private String old(Block block, boolean critical) {
        BulletServer.forgetWear();
        EntityZombie shooter = mob(0, 0);
        level.setBlock(x, Y + 1, z + 4, block, 0, 2);
        EntityBullet b = bullet(shooter, critical);
        try {
            b.onUpdate();
            return Block.blockRegistry.getNameForObject(level.getBlock(x, Y + 1, z + 4)).replace("minecraft:", "") + (b.posZ > z + 5 ? ", flew on" : ", stopped");
        } finally {
            level.setBlockToAir(x, Y + 1, z + 4);
            b.setDead();
            shooter.setDead();
        }
    }

    private EntityBullet bullet(EntityZombie shooter, boolean critical) {
        EntityBullet b = new EntityBullet(level, shooter, 3F);
        b.setPosition(x + 0.5, Y + 1.4, z + 1);
        b.motionX = b.motionY = 0;
        b.motionZ = 8;
        b.damage = 10;
        b.setIsCritical(critical);
        level.spawnEntityInWorld(b);
        return b;
    }

    /** every NTM gun's shot by its sound: one the table has no range for is told of */
    private void ranges() {
        same("a shotgun's", 64F, GunshotRange.ofSound("hbm:weapon.fire.shotgunAuto"));
        same("a 40 mm launcher's", 64F, GunshotRange.ofSound("hbm:weapon.glShoot"));
        same("a revolver's", 64F, GunshotRange.ofSound("hbm:weapon.44Shoot"));
        TreeMap<String, String> heard = new TreeMap<>(), unknown = new TreeMap<>();
        for (Object o : Item.itemRegistry) {
            if (!(o instanceof ItemGunBaseNT gun)) continue;
            ItemStack stack = new ItemStack(gun);
            for (int i = 0; i < gun.getConfigCount(); i++) {
                GunConfig config = gun.getConfig(stack, i);
                Receiver[] receivers = config == null ? null : config.getReceivers(stack);
                if (receivers == null) continue;
                for (Receiver r : receivers) {
                    String sound = r.getFireSound(stack);
                    if (sound == null) continue;
                    float range = GunshotRange.ofSound(sound), volume = r.getFireVolume(stack);
                    heard.put(sound, range + " at volume " + volume);
                    if (range == GunshotRange.BASE) unknown.merge(sound, gun.getUnlocalizedName(), (a, b) -> a + " " + b);
                }
            }
        }
        LOG.info("gunshots heard: {}", heard);
        LOG.info("at NTM's 16 blocks: {}", unknown);
        same("there are guns", true, heard.size() > 10);
    }

    private void spread() {
        Item gun = null;
        for (Object o : Item.itemRegistry) if (o instanceof ItemGunBaseNT g && g.getUnlocalizedName().equals("item.gun_g3")) gun = g;
        if (gun == null) throw new IllegalStateException("no gun_g3");
        ItemStack stack = new ItemStack(gun);
        ItemGunBaseNT g = (ItemGunBaseNT) gun;
        Receiver r = g.getConfig(stack, 0).getReceivers(stack)[0];
        EntityZombie shooter = mob(0, 0);
        ItemGunBaseNT.LambdaContext ctx = new ItemGunBaseNT.LambdaContext(g.getConfig(stack, 0), shooter, null, 0);
        shooter.onGround = true;
        float still = Lego.calcSpread(ctx, stack, r, round(EnumAmmo.R762_FMJ), true, 0, false);
        shooter.onGround = false;
        float air = Lego.calcSpread(ctx, stack, r, round(EnumAmmo.R762_FMJ), true, 0, false);
        LOG.info("a mob's G3: on the ground {}, in the air {}", still, air);
        same("the spread in the air is wider", true, air > still);
        shooter.setDead();
    }

    /** what ExplosionEvent.Detonate has for the game's blast of 4 and NTM's of 4 */
    private void sizes() {
        List<Explosion> told = new ArrayList<>();
        List<Float> sizes = new ArrayList<>();
        Ear ear = new Ear(told, sizes);
        MinecraftForge.EVENT_BUS.register(ear);
        try {
            level.newExplosion(null, x, Y + 20, z, 4F, false, false);
            new ExplosionVNT(level, x, Y + 20, z, 4F, null).makeStandard().explode();
        } finally {
            MinecraftForge.EVENT_BUS.unregister(ear);
        }
        for (int i = 0; i < told.size(); i++) LOG.info("told of {} of size {}", told.get(i).getClass().getName(), sizes.get(i));
        same("the game's blast, as far as it hurts", 8F, sizes.isEmpty() ? null : sizes.get(0));
        same("NTM's is told by its stand-in", true,
                told.stream().skip(1).allMatch(e -> e.getClass().getName().startsWith("com.hbm.explosion.vanillant.")));
    }

    public static final class Ear {
        private final List<Explosion> told;
        // as it is in the event: the game puts its size back after it
        private final List<Float> sizes;

        Ear(List<Explosion> told, List<Float> sizes) {
            this.told = told;
            this.sizes = sizes;
        }

        @SubscribeEvent
        public void detonate(ExplosionEvent.Detonate e) {
            told.add(e.explosion);
            sizes.add(e.explosion.explosionSize);
        }
    }

    private static float lost(EntityZombie m) {
        return m.getMaxHealth() - m.getHealth();
    }

    private EntityZombie mob(double aside, double ahead) {
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(x + 0.5 + aside, Y, z + 0.5 + ahead, 0F, 0F);
        m.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(1000);
        m.setHealth(1000F);
        level.spawnEntityInWorld(m);
        return m;
    }

    private void same(String what, Object want, Object got) {
        LOG.info("{}: {}", what, got);
        if (!want.equals(got)) wrong.add(what + ": " + got + ", not " + want);
    }
}
