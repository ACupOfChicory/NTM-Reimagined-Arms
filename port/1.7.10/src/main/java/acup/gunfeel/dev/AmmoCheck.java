package acup.gunfeel.dev;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.blocks.ModBlocks;
import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.recipes.AmmoPressRecipes;
import com.hbm.inventory.recipes.AmmoPressRecipes.AmmoPressRecipe;
import com.hbm.inventory.recipes.loader.SerializableRecipe;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemAmmoBag;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.hbm.render.anim.AnimationEnums.GunAnimation;
import com.hbm.tileentity.machine.TileEntityMachineAmmoPress;
import com.hbm.tileentity.turret.TileEntityTurretBaseNT;
import com.hbm.tileentity.turret.TileEntityTurretFritz;

import acup.gunfeel.AmmoLock;
import acup.gunfeel.ItemNames;
import acup.gunfeel.ammo.Duplex;
import acup.gunfeel.ammo.DuplexRule;
import acup.gunfeel.ammo.FlamerGravity;
import acup.gunfeel.ammo.NuclearBmg;
import acup.gunfeel.ammo.NuclearRule;
import acup.gunfeel.ammo.RubberRule;
import acup.gunfeel.ammo.RubberServer;
import acup.gunfeel.ammo.RubberSlug;
import acup.gunfeel.shock.ShockAmmo;
import acup.gunfeel.shock.ShockServer;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.InventoryBasic;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** The mod's rounds in a running server: their magazines, recipes, the ammo bag, the ammo lock, and what each does. */
public final class AmmoCheck {
    private static final Logger LOG = LogManager.getLogger("AmmoCheck");
    private static final int Y = 200;

    private final World level;
    private final int x, z;
    private final List<String> wrong = new ArrayList<>();
    private final List<Entity> mobs = new ArrayList<>();

    private AmmoCheck(World level) {
        this.level = level;
        x = level.getSpawnPoint().posX;
        z = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) throws Exception {
        AmmoCheck c = new AmmoCheck(server.worldServerForDimension(0));
        try {
            c.magazines();
            c.press();
            c.bag();
            c.lock();
            c.duplex();
            c.rubber();
            c.shock();
            c.nuclear();
            c.fritz();
        } finally {
            // the world is saved: a check that broke off leaves no mob of its own in the other checks' way
            for (Entity m : c.mobs) m.setDead();
        }
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    private static Item[] items() {
        return new Item[] {Duplex.itemR556(), Duplex.itemR762(), NuclearBmg.item(), RubberSlug.item(), ShockAmmo.item()};
    }

    // ---------------------------------------------------------------- the data

    private void magazines() {
        BulletConfig[] ours = {Duplex.r556(), Duplex.r762(), NuclearBmg.config(), RubberSlug.config(), ShockAmmo.config()};
        BulletConfig[] like = {null, XFactory762mm.r762_sp, XFactory50.bmg50_sp, XFactory12ga.g12, XFactory12ga.g12};
        for (int i = 0; i < ours.length; i++) {
            BulletConfig c = ours[i];
            same("the item of " + ItemNames.of(items()[i]), true, c.ammo.matchesRecipe(new ItemStack(items()[i]), true));
            same("its number", true, BulletConfig.configs.get(c.id) == c);
            List<String> guns = guns(c);
            LOG.info("{} goes into {}", ItemNames.of(items()[i]), guns);
            if (c == NuclearBmg.config()) same("the nuclear .50's guns", 3, guns.size());
            else if (like[i] != null) same("the guns are those of NTM's round", guns(like[i]), guns);
            else same("there are guns", true, guns.size() > 1);
        }
    }

    private static List<String> guns(BulletConfig c) {
        List<String> out = new ArrayList<>();
        for (Object o : Item.itemRegistry) {
            if (!(o instanceof ItemGunBaseNT g)) continue;
            ItemStack stack = new ItemStack(g);
            for (int i = 0; i < g.getConfigCount(); i++) {
                Receiver[] recs = g.getConfig(stack, i).getReceivers(stack);
                if (recs == null) continue;
                for (Receiver r : recs) if (AmmoLock.accepted(r.getMagazine(stack)).contains(c)) out.add(ItemNames.of(g) + "/" + i);
            }
        }
        return out;
    }

    /** the press has the mod's recipes after NTM's, once each also after a reload, and takes their ingredients */
    private void press() {
        same("the mod's recipes", 6, recipes());
        int all = AmmoPressRecipes.recipes.size();
        SerializableRecipe.initialize();
        same("the mod's recipes after a reload", 6, recipes());
        same("all recipes after a reload", all, AmmoPressRecipes.recipes.size());
        for (int i = 0; i < all; i++) {
            AmmoPressRecipe r = AmmoPressRecipes.recipes.get(i);
            if (!ours(r)) continue;
            TileEntityMachineAmmoPress press = new TileEntityMachineAmmoPress();
            press.setWorldObj(level);
            StringBuilder cells = new StringBuilder();
            for (int c = 0; c < 9; c++) {
                AStack in = r.input[c];
                ItemStack s = in == null ? null : in.extractForNEI().get(0).copy();
                press.setInventorySlotContents(c, s);
                cells.append(s == null ? "-" : s.stackSize + " " + s.getDisplayName()).append(c % 3 == 2 ? " / " : ", ");
            }
            LOG.info("{}: {} x{} of {}", i, ItemNames.of(r.output.getItem()), r.output.stackSize, cells);
            press.selectedRecipe = i;
            press.performRecipe();
            ItemStack out = press.getStackInSlot(9);
            same("the press made it", r.output.stackSize, out == null ? 0 : out.stackSize);
            same("a place after NTM's", true, i >= all - 6);
        }
    }

    private static boolean ours(AmmoPressRecipe r) {
        return java.util.Arrays.asList(items()).contains(r.output.getItem());
    }

    private static int recipes() {
        int n = 0;
        for (AmmoPressRecipe r : AmmoPressRecipes.recipes) if (ours(r)) n++;
        return n;
    }

    private void bag() {
        ItemAmmoBag.InventoryAmmoBag bag = new ItemAmmoBag.InventoryAmmoBag(new ItemStack(ModItems.ammo_bag));
        for (Item i : items()) same("the bag takes " + ItemNames.of(i), true, bag.isItemValidForSlot(0, new ItemStack(i)));
        same("the bag takes NTM's round", true, bag.isItemValidForSlot(0, XFactory12ga.g12.ammo.toStack()));
        same("the bag takes a stone", false, bag.isItemValidForSlot(0, new ItemStack(Blocks.stone)));
        ItemStack named = new ItemStack(items()[0]);
        named.setTagCompound(new NBTTagCompound());
        same("the bag takes a round with data on it", false, bag.isItemValidForSlot(0, named));
    }

    // ---------------------------------------------------------------- the lock

    private void lock() {
        BulletConfig sp = XFactory762mm.r762_sp, ours = Duplex.r762();
        ItemStack gun = new ItemStack(gun("hbm:gun_carbine"));
        MagazineSingleTypeBase mag = (MagazineSingleTypeBase) AmmoLock.primary(gun);
        InventoryBasic inv = new InventoryBasic("check", false, 9);
        inv.setInventorySlotContents(0, sp.ammo.toStack());
        inv.getStackInSlot(0).stackSize = 40;
        inv.setInventorySlotContents(1, new ItemStack(Duplex.itemR762(), 30));
        mag.setType(gun, ours);
        mag.setAmount(gun, 0);
        ItemGunBaseNT.setValueInt(gun, AmmoLock.KEY, 1);
        mag.reloadAction(gun, inv);
        LOG.info("a locked carbine loaded {} of {}", mag.getAmount(gun, inv), ItemNames.of(((BulletConfig) mag.getType(gun, inv)).ammo.item));
        same("the locked gun loads its own round", true, mag.getType(gun, inv) == ours);
        same("as many as it holds", Math.min(30, mag.getCapacity(gun)), mag.getAmount(gun, inv));
        same("the other rounds left alone", 40, inv.getStackInSlot(0).stackSize);
        // locked and out of it: nothing else goes in
        inv.setInventorySlotContents(1, null);
        mag.setAmount(gun, 0);
        mag.reloadAction(gun, inv);
        same("locked with none left", 0, mag.getAmount(gun, inv));

        // a belt
        for (Object o : Item.itemRegistry) {
            if (!(o instanceof ItemGunBaseNT g)) continue;
            ItemStack belted = new ItemStack(g);
            if (!(AmmoLock.primary(belted) instanceof MagazineBelt belt) || !belt.acceptedBullets.contains(ours)) continue;
            inv.setInventorySlotContents(1, new ItemStack(Duplex.itemR762(), 30));
            MagazineBelt.setMagType(belted, sp.id);
            same("a free belt feeds its first round there is", true, belt.getType(belted, inv) == sp);
            MagazineBelt.setMagType(belted, ours.id);
            ItemGunBaseNT.setValueInt(belted, AmmoLock.KEY, 1);
            same("a locked belt of " + ItemNames.of(g) + " feeds its own", true, belt.getType(belted, inv) == ours);
            same("a locked belt's rounds", 30, belt.getAmount(belted, inv));
            return;
        }
        wrong.add("no belt takes the 7.62 Duplex");
    }

    // ---------------------------------------------------------------- the rounds

    private void duplex() {
        EntityZombie shooter = mob(0, 0), target = mob(0, 4);
        ItemStack gun = new ItemStack(gun("hbm:gun_carbine"));
        List<EntityBulletBaseMK4> two = fire(shooter, gun, Duplex.r762());
        same("a Duplex shot's bullets", 2, two.size());
        if (two.size() == 2) {
            EntityBulletBaseMK4 front = two.get(0), rear = two.get(1);
            double gap = Vec3.createVectorHelper(front.posX, front.posY, front.posZ).distanceTo(Vec3.createVectorHelper(rear.posX, rear.posY, rear.posZ));
            double off = DuplexRule.angle(new double[] {front.motionX, front.motionY, front.motionZ}, new double[] {rear.motionX, rear.motionY, rear.motionZ});
            LOG.info("the rear one {} behind, {} rad off", gap, off);
            same("the rear one is behind", true, Math.abs(gap - DuplexRule.BEHIND) < 0.02);
            same("and off the front one's heading", true, off > 0 && off < 0.2);
        }
        for (Entity e : two) e.setDead();
        List<EntityBulletBaseMK4> one = fire(shooter, gun, XFactory762mm.r762_sp);
        same("an SP shot's bullets", 1, one.size());
        for (Entity e : one) e.setDead();
        float sp = hit(shooter, target, XFactory762mm.r762_sp, 10F);
        float duplex = hit(shooter, target, Duplex.r762(), 10F);
        LOG.info("a hit: SP {}, one Duplex bullet {}", sp, duplex);
        same("a Duplex bullet hurts less, but hurts", true, duplex > 0F && duplex < sp);
        gone(shooter, target);
    }

    private void rubber() {
        EntityZombie shooter = mob(0, 0), target = mob(0, 4);
        target.setAttackTarget(shooter);
        float hurt = hit(shooter, target, RubberSlug.config(), 2F);
        LOG.info("a rubber slug: {} off, motion {} {}", hurt, target.motionX, target.motionZ);
        same("a rubber slug hurts, by no more than its own", true, hurt > 0F && hurt <= RubberRule.DAMAGE);
        same("it pushes along the shot, by its own force", true, Math.abs(target.motionZ - RubberRule.knock(4)) < 1e-3);
        same("an undead is afraid", true, RubberServer.afraid(target));
        same("and has no target", null, target.getAttackTarget());
        target.setAttackTarget(shooter);
        same("nor takes one", null, target.getAttackTarget());
        target.setHealth(RubberRule.FLOOR + 1F);
        hit(shooter, target, RubberSlug.config(), 2F);
        same("down to the floor", RubberRule.FLOOR, target.getHealth());
        hit(shooter, target, RubberSlug.config(), 2F);
        same("and not below it", RubberRule.FLOOR, target.getHealth());
        hit(shooter, target, XFactory762mm.r762_sp, 100F);
        same("any other bullet kills", false, target.isEntityAlive());
        gone(shooter, target);
    }

    private void shock() {
        ShockServer.clear();
        EntityZombie shooter = mob(0, 0), target = mob(0, 4);
        double speed = target.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue();
        ItemStack gun = new ItemStack(gun("hbm:gun_carbine"));
        target.onGround = true;
        float calm = spread(target, gun);
        same("not shocked yet", false, ShockServer.shocked(target));
        hit(shooter, target, ShockAmmo.config(), 2F);
        double slowed = target.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue();
        target.onGround = true;
        float wide = spread(target, gun);
        LOG.info("shocked: speed {} of {}, spread {} of {}", slowed, speed, wide, calm);
        same("shocked", true, ShockServer.shocked(target));
        same("slower", true, slowed < speed * 0.95);
        same("spreads wide", true, wide > calm + 0.01F);
        same("a second hit is a repeated one", true, ShockServer.repeat(target));
        gone(shooter, target);
        ShockServer.tick();
        ShockServer.clear();
    }

    private static float spread(EntityLivingBase who, ItemStack gun) {
        ItemGunBaseNT g = (ItemGunBaseNT) gun.getItem();
        var ctx = new ItemGunBaseNT.LambdaContext(g.getConfig(gun, 0), who, null, 0);
        return Lego.calcSpread(ctx, gun, g.getConfig(gun, 0).getReceivers(gun)[0], XFactory762mm.r762_sp, true, 0, false);
    }

    private void nuclear() {
        for (int i = -3; i <= 3; i++) for (int k = -3; k <= 3; k++) {
            level.setBlock(x + i, Y - 1, z + 40 + k, Blocks.grass, 0, 2);
            level.setBlock(x + i, Y - 2, z + 40 + k, Blocks.stone, 0, 2);
        }
        EntityZombie shooter = mob(0, 0), near = mob(2, 40);
        EntityBulletBaseMK4 b = bullet(shooter, NuclearBmg.config(), 0F);
        level.spawnEntityInWorld(b);
        b.ticksExisted = 5;
        b.setPosition(x + 0.5, Y, z + 40.5);
        MovingObjectPosition mop = new MovingObjectPosition(x, Y - 1, z + 40, 1, Vec3.createVectorHelper(x + 0.5, Y, z + 40.5));
        long start = System.nanoTime();
        NuclearBmg.config().onImpact.accept(b, mop);
        LOG.info("the nuclear .50 went off in {} ms, {} off the one beside", (System.nanoTime() - start) / 1_000_000, near.getMaxHealth() - near.getHealth());
        same("the bullet is gone", true, b.isDead);
        same("the one beside is hurt", true, near.getHealth() < near.getMaxHealth());
        same("the grass is dead earth", true, level.getBlock(x, Y - 1, z + 40) == ModBlocks.waste_earth);
        same("the stone is whole", true, level.getBlock(x, Y - 2, z + 40) == Blocks.stone);
        int clouds = 0;
        for (Object o : new ArrayList<Object>(level.loadedEntityList)) {
            if (!(o instanceof EntityNukeTorex t)) continue;
            clouds++;
            t.setDead();
        }
        LOG.info("clouds: {}", clouds);
        same("one small cloud", 1, clouds);
        for (int i = -3; i <= 3; i++) for (int k = -3; k <= 3; k++) {
            level.setBlockToAir(x + i, Y - 1, z + 40 + k);
            level.setBlockToAir(x + i, Y - 2, z + 40 + k);
        }

        for (int i = 0; i < 4; i++) {
            start = System.nanoTime();
            NuclearBmg.blast(level, x + 0.5, level.getHeightValue(x, z) + 1, z + 0.5);
            LOG.info("one at the ground: {} ms", (System.nanoTime() - start) / 1_000_000);
        }
        for (Object o : new ArrayList<Object>(level.loadedEntityList)) if (o instanceof EntityNukeTorex t) t.setDead();

        // the wear: worn out in the rule's shots, and then no nuclear one more
        ItemStack gun = new ItemStack(gun("hbm:gun_amat"));
        ItemGunBaseNT g = (ItemGunBaseNT) gun.getItem();
        Receiver rec = g.getConfig(gun, 0).getReceivers(gun)[0];
        var ctx = new ItemGunBaseNT.LambdaContext(g.getConfig(gun, 0), shooter, null, 0);
        MagazineSingleTypeBase mag = (MagazineSingleTypeBase) rec.getMagazine(gun);
        int shots = 0;
        for (; shots < 20; shots++) {
            mag.setType(gun, NuclearBmg.config());
            mag.setAmount(gun, 5);
            if (!rec.getCanFire(gun).apply(gun, ctx)) break;
            for (Entity e : fire(shooter, gun, NuclearBmg.config())) e.setDead();
        }
        same("the AMAT's nuclear shots", NuclearRule.shots("gun_amat"), shots);
        mag.setType(gun, XFactory50.bmg50_sp);
        same("it fires its other rounds yet", true, rec.getCanFire(gun).apply(gun, ctx));
        gone(shooter, near);
    }

    private void fritz() throws Exception {
        same("the Fritz's flames fall", true, FlamerGravity.fritz());
        TileEntityTurretFritz t = new TileEntityTurretFritz();
        t.setWorldObj(level);
        t.xCoord = x;
        t.yCoord = Y;
        t.zCoord = z;
        Vec3 from = t.getTurretPos();
        t.tPos = Vec3.createVectorHelper(from.xCoord + 9, from.yCoord, from.zCoord + 12);
        Method align = TileEntityTurretBaseNT.class.getDeclaredMethod("alignTurret");
        align.setAccessible(true);
        for (int i = 0; i < 200; i++) align.invoke(t);
        LOG.info("the Fritz at 15 blocks: pitch {}, yaw {}", t.rotationPitch, t.rotationYaw);
        same("it lifts its barrel", true, t.rotationPitch > 0.01 && t.rotationPitch < 0.8);
        same("and looks at the target", true, Math.abs(Math.IEEEremainder(t.rotationYaw + Math.atan2(9, 12), Math.PI * 2)) < 0.02);
    }

    // ---------------------------------------------------------------- help

    private static ItemGunBaseNT gun(String id) {
        for (Object o : Item.itemRegistry) if (o instanceof ItemGunBaseNT g && id.equals(ItemNames.of(g))) return g;
        throw new IllegalStateException("no " + id);
    }

    /** the bullets a shot of NTM's adds to the world, in their order */
    private List<EntityBulletBaseMK4> fire(EntityLivingBase shooter, ItemStack gun, BulletConfig round) {
        ItemGunBaseNT g = (ItemGunBaseNT) gun.getItem();
        IMagazine<?> mag = AmmoLock.primary(gun);
        ((MagazineSingleTypeBase) mag).setType(gun, round);
        mag.setAmount(gun, 5);
        List<Object> before = new ArrayList<Object>(level.loadedEntityList);
        Lego.doStandardFire(gun, new ItemGunBaseNT.LambdaContext(g.getConfig(gun, 0), shooter, null, 0), GunAnimation.CYCLE, 0, true);
        List<EntityBulletBaseMK4> out = new ArrayList<>();
        for (Object o : level.loadedEntityList) if (o instanceof EntityBulletBaseMK4 b && !before.contains(b)) out.add(b);
        return out;
    }

    private EntityBulletBaseMK4 bullet(EntityLivingBase shooter, BulletConfig round, float damage) {
        EntityBulletBaseMK4 b = new EntityBulletBaseMK4(shooter, round, damage, 0F, 0, 0, 0);
        b.motionX = b.motionY = 0;
        b.motionZ = 1;
        return b;
    }

    /** what a hit of the round takes off {@code target} */
    private float hit(EntityLivingBase shooter, EntityLivingBase target, BulletConfig round, float damage) {
        target.hurtResistantTime = 0;
        float before = target.getHealth();
        EntityBulletBaseMK4 b = bullet(shooter, round, damage);
        level.spawnEntityInWorld(b);
        round.onEntityHit.accept(b, new MovingObjectPosition(target, Vec3.createVectorHelper(target.posX, target.posY + 0.8, target.posZ)));
        b.setDead();
        return before - target.getHealth();
    }

    private static void gone(Entity... all) {
        for (Entity e : all) e.setDead();
    }

    private EntityZombie mob(double aside, double ahead) {
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(x + 0.5 + aside, Y, z + 0.5 + ahead, 0F, 0F);
        m.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(1000);
        m.setHealth(1000F);
        level.spawnEntityInWorld(m);
        mobs.add(m);
        return m;
    }

    private void same(String what, Object want, Object got) {
        LOG.info("{}: {}", what, got);
        if (!java.util.Objects.equals(want, got)) wrong.add(what + ": " + got + ", not " + want);
    }
}
