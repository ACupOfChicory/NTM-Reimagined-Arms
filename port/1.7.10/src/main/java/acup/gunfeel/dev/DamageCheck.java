package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.config.ServerConfig;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ArmorEuphemium;
import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.lib.ModDamageSource;
import com.hbm.util.DamageResistanceHandler;
import com.hbm.util.DamageResistanceHandler.DamageClass;
import com.mojang.authlib.GameProfile;

import acup.gunfeel.CoreServices;
import acup.gunfeel.DamageMode;
import acup.gunfeel.EntityBody;
import acup.gunfeel.EuphImmunity;
import acup.gunfeel.EuphImmunityBase;
import acup.gunfeel.gas.GasAttach;
import acup.gunfeel.host.ArmorSuits;
import acup.gunfeel.host.HurtNow;
import acup.gunfeel.host.Hurts;
import cpw.mods.fml.common.eventhandler.EventPriority;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.relauncher.ReflectionHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.IChatComponent;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * The mod's damage in a running server, through NTM's own hits: the part hit, the acid's corrosion, a hit inside a hit,
 * NTM's compatibility mode, the cap and the pools. A bullet of 10 on a bare zombie (2 points, 4% each): 9.2. What needs
 * another part's port says so in the log and is left out while the port is not there.
 */
public final class DamageCheck {
    private static final Logger LOG = LogManager.getLogger("DamageCheck");
    private static final int Y = 200;
    private static final float ZOMBIE = 23F / 25F;

    private final WorldServer level;
    private final double x, z;
    private final List<String> wrong = new ArrayList<>();
    private int players;

    private DamageCheck(WorldServer level) {
        this.level = level;
        x = level.getSpawnPoint().posX + 0.5;
        z = level.getSpawnPoint().posZ + 0.5;
    }

    public static void run(MinecraftServer server) {
        DamageCheck c = new DamageCheck(server.worldServerForDimension(0));
        c.kinds();
        c.parts();
        c.acid();
        c.nested();
        c.compatibility();
        c.cap();
        if (CoreServices.load(ArmorSuits.class, ArmorSuits.MISSING) == ArmorSuits.MISSING) LOG.warn("NOT CHECKED: the pools, no ArmorSuits yet");
        else {
            c.pools();
            c.scheme();
        }
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    private void near(String what, double want, double got) {
        LOG.info("{}: {}", what, got);
        if (!(Math.abs(want - got) < 1E-3)) wrong.add(what + ": " + got + ", not " + want);
    }

    private void is(String what, Object want, Object got) {
        LOG.info("{}: {}", what, got);
        if (want == null ? got != null : !want.equals(got)) wrong.add(what + ": " + got + ", not " + want);
    }

    // ---- who and with what

    private EntityZombie zombie() {
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(x, Y, z, 0F, 0F);
        m.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(100);
        m.setHealth(100F);
        return m;
    }

    /** a player the game lets be hurt: Forge's fake one is invulnerable, a real one is for its first 3 seconds */
    private static final class Target extends FakePlayer {
        Target(WorldServer level, String name) {
            super(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
            ReflectionHelper.setPrivateValue(EntityPlayerMP.class, this, 0, "field_147101_bU");
        }

        @Override public boolean isEntityInvulnerable() { return false; }
        @Override public boolean canAttackPlayer(EntityPlayer other) { return true; }
        // told to the client, and this one has no connection
        @Override protected void onNewPotionEffect(PotionEffect e) { }
        @Override protected void onChangedPotionEffect(PotionEffect e, boolean again) { }
        @Override protected void onFinishedPotionEffect(PotionEffect e) { }
        @Override public void addChatMessage(IChatComponent line) { }
    }

    private Target player(Item... feetToHead) {
        Target p = new Target(level, "damage" + players++);
        p.setPosition(x, Y, z);
        for (int i = 0; i < feetToHead.length; i++) {
            ItemStack s = new ItemStack(feetToHead[i]);
            if (s.getItem() instanceof ArmorFSBPowered a) a.setCharge(s, a.getMaxCharge(s));
            p.inventory.armorInventory[i] = s;
        }
        return p;
    }

    private static MovingObjectPosition at(EntityLivingBase target, double height) {
        return new MovingObjectPosition(target, Vec3.createVectorHelper(target.posX, EntityBody.of(target).y() + height, target.posZ));
    }

    private EntityBulletBaseMK4 bullet(EntityLivingBase shooter, BulletConfig config, float damage) {
        EntityBulletBaseMK4 b = new EntityBulletBaseMK4(level, shooter, config, damage, 0F, x, Y + 1, z - 2, 0, 0, 1);
        // NTM tells the players who see it where it stopped
        if (!level.spawnEntityInWorld(b)) throw new AssertionError("no bullet in the world");
        return b;
    }

    private static float lost(EntityLivingBase target, Runnable hit) {
        float before = target.getHealth();
        hit.run();
        return before - target.getHealth();
    }

    /** what a bullet of {@code damage} takes off, as NTM hits with it */
    private float shot(EntityLivingBase target, BulletConfig config, float damage, double height) {
        EntityBulletBaseMK4 b = bullet(zombie(), config, damage);
        return lost(target, () -> config.onEntityHit.accept(b, at(target, height)));
    }

    // ---- the sources' kinds

    private void kinds() {
        Hurts h = CoreServices.load(Hurts.class, Hurts.MISSING);
        EntityZombie shooter = zombie();
        EntityBulletBeamBase beam = new EntityBulletBeamBase(shooter, XFactoryEnergy.energy_las, 1F);
        DamageSource laser = BulletConfig.getDamage(beam, shooter, DamageClass.LASER);
        is("a laser's type", "hbm:laser", h.typeName(laser));
        is("its category", "EN", h.ntmCategory(laser));
        is("its direct entity", Hurts.NTM_BEAM, h.directKind(laser));
        is("its shooter", shooter, EntityBody.entity(h.cause(laser)));
        DamageSource shot = BulletConfig.getDamage(bullet(shooter, XFactory762mm.r762_sp, 1F), shooter, DamageClass.PHYSICAL);
        is("a bullet's type", "hbm:physical", h.typeName(shot));
        is("its category", "PHYS", h.ntmCategory(shot));
        is("NTM's fire", true, h.is(BulletConfig.getDamage(null, shooter, DamageClass.FIRE), Hurts.NTM_FIRE));
        is("the game's fire is not NTM's", false, h.is(DamageSource.onFire, Hurts.NTM_FIRE));
        is("the game's fire", true, h.is(DamageSource.onFire, Hurts.FIRE));
        is("NTM's electricity", true, h.is(BulletConfig.getDamage(null, shooter, DamageClass.ELECTRIC), Hurts.NTM_ELECTRIC));
        is("NTM's blast", true, h.ntmExplosion(BulletConfig.getDamage(null, shooter, DamageClass.EXPLOSIVE)));
        is("the game's blast", false, h.ntmExplosion(DamageSource.setExplosionSource(null)));
        is("its category", "EXPL", h.ntmCategory(DamageSource.setExplosionSource(null)));
        is("the nuclear blast", true, h.is(ModDamageSource.nuclearBlast, Hurts.NTM_NUCLEAR_BLAST));
        is("radiation", true, h.is(ModDamageSource.radiation, Hurts.NTM_RADIATION));
        is("digamma", true, h.is(ModDamageSource.digamma, Hurts.NTM_DIGAMMA));
        is("falling", true, h.is(DamageSource.fall, Hurts.FALL));
        is("the void", true, h.is(DamageSource.outOfWorld, Hurts.BYPASSES_INVULNERABILITY));
        is("hunger goes past the effects", true, h.is(DamageSource.starve, Hurts.BYPASSES_EFFECTS));
        is("another mod's plain name", null, h.typeName(new DamageSource("physical")));
    }

    // ---- the part hit: the mod's 1.75 after the armour, not NTM's 1.25 before it and not both

    private void parts() {
        near("a bullet on the body", 10 * ZOMBIE, shot(zombie(), XFactory762mm.r762_sp, 10F, 1.0));
        near("a bullet on the head", 10 * ZOMBIE * 1.75, shot(zombie(), XFactory762mm.r762_sp, 10F, 1.7));
        EntityZombie target = zombie();
        EntityBulletBaseMK4 b = bullet(zombie(), XFactory762mm.r762_sp, 10F);
        float took = lost(target, () -> b.config.onEntityHit.accept(b, at(target, 1.7)));
        near("what the bullet keeps: NTM's half of what it took", 10 - took * 0.5, b.damage);
        near("a beam on the body", beamTakes(), beam(1.0));
        near("a beam on the head", beamTakes() * 1.75, beam(1.7));
        EntityZombie twice = zombie();
        shot(twice, XFactory762mm.r762_sp, 10F, 1.7);
        near("a body hit after a head hit", 10 * ZOMBIE, shot(twice, XFactory762mm.r762_sp, 10F, 1.0));
    }

    private float beam(double height) {
        EntityZombie target = zombie();
        EntityBulletBeamBase b = new EntityBulletBeamBase(zombie(), XFactoryEnergy.energy_las, 10F);
        return lost(target, () -> b.config.onImpactBeam.accept(b, at(target, height)));
    }

    private static double beamTakes() {
        return 10 * (25 - 2 * (1 - XFactoryEnergy.energy_las.armorPiercingPercent)) / 25;
    }

    // ---- the acid: half the armour's share gone

    private void acid() {
        near("NTM's bullet on a zombie in the acid", 10 - 10 * (1 - ZOMBIE) * 0.5, shot(corroded(zombie()), XFactory762mm.r762_sp, 10F, 1.0));
        EntityZombie m = corroded(zombie());
        near("the game's hurt on a zombie in the acid", 10 - 10 * (1 - ZOMBIE) * 0.5, lost(m, () -> m.attackEntityFrom(DamageSource.cactus, 10F)));
        // iron: 15 points, 60% off; half of it 30%
        Target p = corroded(player(Items.iron_boots, Items.iron_leggings, Items.iron_chestplate, Items.iron_helmet));
        near("the game's hurt on a player's iron in the acid", taken(p) * 0.7, lost(p, () -> p.attackEntityFrom(DamageSource.cactus, 10F)));
        Target dry = player(Items.iron_boots, Items.iron_leggings, Items.iron_chestplate, Items.iron_helmet);
        near("the same with no acid", taken(dry) * 0.4, lost(dry, () -> dry.attackEntityFrom(DamageSource.cactus, 10F)));
    }

    /** {@code e} with half its armour eaten by the acid gas */
    private static <T extends EntityLivingBase> T corroded(T e) {
        GasAttach.state(e).k = 0.5F;
        return e;
    }

    /** what NTM's own resistance of the set leaves of 10 for the points */
    private static float taken(EntityLivingBase p) {
        return DamageResistanceHandler.calculateDamage(p, DamageSource.cactus, 10F, 0F, 0F);
    }

    // ---- a hit made in another hit's events

    public static final class Inner {
        private final EntityLivingBase outer;
        private final Runnable hit;
        float innerDt = -1, dt = -1, dr = -1;

        Inner(EntityLivingBase outer, Runnable hit) {
            this.outer = outer;
            this.hit = hit;
        }

        @SubscribeEvent(priority = EventPriority.HIGHEST)
        public void hurt(LivingHurtEvent e) {
            if (e.entityLiving != outer) {
                innerDt = DamageResistanceHandler.currentPDT;
                return;
            }
            hit.run();
            HurtNow now = CoreServices.load(HurtNow.class, HurtNow.MISSING);
            dt = now.ntmPierce(EntityBody.of(outer), HurtNow.PIERCE_DT);
            dr = now.ntmPierce(EntityBody.of(outer), HurtNow.PIERCE_DR);
        }
    }

    private void nested() {
        EntityZombie outer = zombie(), other = zombie();
        BulletConfig du = XFactory762mm.r762_du;
        Inner on = new Inner(outer, () -> shot(other, XFactory762mm.r762_fmj, 10F, 1.0));
        MinecraftForge.EVENT_BUS.register(on);
        try {
            float took = shot(outer, du, 10F, 1.0);
            near("the inner hit's own threshold piercing", XFactory762mm.r762_fmj.armorThresholdNegation, on.innerDt);
            near("the outer hit's threshold piercing after it", du.armorThresholdNegation, on.dt);
            near("the outer hit's resistance piercing after it", du.armorPiercingPercent, on.dr);
            near("the outer hit by its own piercing", 10 * (25 - 2 * (1 - du.armorPiercingPercent)) / 25, took);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(on);
        }
        near("no piercing left after them", 0, DamageResistanceHandler.currentPDT + DamageResistanceHandler.currentPDR);
    }

    // ---- NTM's own damage

    private void compatibility() {
        boolean before = ServerConfig.DAMAGE_COMPATIBILITY_MODE.get();
        ServerConfig.DAMAGE_COMPATIBILITY_MODE.set(true);
        try {
            is("the damage is the mod's", false, DamageMode.ours());
            near("a bullet on the head by NTM: 1.25 before the armour", 10 * 1.25 * ZOMBIE, shot(zombie(), XFactory762mm.r762_sp, 10F, 1.7));
            is("no category for the balance", null, CoreServices.load(Hurts.class, Hurts.MISSING).ntmCategory(DamageSource.onFire));
        } finally {
            ServerConfig.DAMAGE_COMPATIBILITY_MODE.set(before);
        }
        is("the damage is the mod's again", true, DamageMode.ours());
    }

    // ---- the cap: 60% of 20 a click, 80% on the head, 80% in 14 ticks

    private void tick(int ticks) {
        level.getWorldInfo().incrementTotalWorldTime(level.getTotalWorldTime() + ticks);
    }

    private void cap() {
        EntityZombie shooter = zombie();
        Target body = player();
        near("a click on the body", 12, capped(body, shooter, 50F, 1.0));
        near("its second bullet", 0, capped(body, shooter, 50F, 1.0));
        tick(5);
        near("a click 5 ticks later: to 80% in all", 4, capped(body, shooter, 50F, 1.0));
        near("another shooter's click", 3, capped(body, zombie(), 3F, 1.0));
        near("a click on the head", 16, capped(player(), shooter, 50F, 1.7));

        Target shield = player();
        HbmPlayerProps props = HbmPlayerProps.getData(shield);
        props.shield = 5F;
        near("a click on a shield of 5", 7, capped(shield, shooter, 50F, 1.0));
        near("the shield after it", 0, props.shield);
        Target full = player();
        props = HbmPlayerProps.getData(full);
        props.shield = 50F;
        near("a click on a shield of 50", 0, capped(full, shooter, 50F, 1.0));
        near("the shield after it: 12 taken, the rest given back", 38, props.shield);

        Target melee = player();
        near("a hurt with no shooter is not capped", 15, lost(melee, () -> melee.attackEntityFrom(DamageSource.cactus, 15F)));
        EntityZombie mob = zombie();
        near("a mob is not capped", 50 * ZOMBIE, shot(mob, XFactory762mm.r762_sp, 50F, 1.0));
    }

    private float capped(EntityLivingBase target, EntityLivingBase shooter, float damage, double height) {
        EntityBulletBaseMK4 b = bullet(shooter, XFactory762mm.r762_sp, damage);
        return lost(target, () -> b.config.onEntityHit.accept(b, at(target, height)));
    }

    // ---- the pools

    private void pools() {
        pool("euphemium", EuphImmunityBase.Kit.EUPHEMIUM, ModItems.euphemium_boots, ModItems.euphemium_legs, ModItems.euphemium_plate, ModItems.euphemium_helmet);
        pool("DNS", EuphImmunityBase.Kit.DNS, ModItems.dns_boots, ModItems.dns_legs, ModItems.dns_plate, ModItems.dns_helmet);
        pool("FAU", EuphImmunityBase.Kit.FAU, ModItems.fau_boots, ModItems.fau_legs, ModItems.fau_plate, ModItems.fau_helmet);
    }

    // Every hit is a player's G3: a zombie's bullet is of no pair of the final scheme, which leaves it to NTM's numbers
    // (DNS of NTM's is immune). A click takes from the pool what it would take from the body.
    private void pool(String name, EuphImmunityBase.Kit kit, Item... set) {
        Target p = player(set);
        boolean euphemium = kit == EuphImmunityBase.Kit.EUPHEMIUM;
        is(name + ": the kit", euphemium ? null : kit, EuphImmunity.kitOf(p));
        wearTick(p);
        if (euphemium) is(name + ": its resistance", true, p.isPotionActive(Potion.resistance));
        p.capabilities.disableDamage = true;
        near(name + ": a creative player's", 0, g3(p, 1.0));
        p.capabilities.disableDamage = false;
        float size = EuphImmunityBase.pool(kit).size(), left = size;
        // the game's own hurt asks the attack event twice: the pool pays once, at most the cap's click
        near(name + ": a hit by the game's own hurt", 0, game(p));
        left = left(kit, p);
        is(name + ": it took from the pool once", true, left < size && left >= size - 12);
        double click = click(kit.set);
        int hits = (int) Math.ceil(left / click);
        LOG.info("{}: {} left, {} a click, {} more hits", name, left, click, hits);
        double lost = 0;
        for (int i = 1; i <= hits; i++) {
            tick(1);
            lost += g3(p, 1.0);
            if (i == hits - 1) near(name + ": left before the last hit", left - i * click, left(kit, p));
        }
        near(name + ": the health lost while the pool held", 0, lost);
        tick(1);
        is(name + ": the window is open", true, Float.isNaN(left(kit, p)));
        wearTick(p);
        if (euphemium) {
            is(name + ": no resistance in the window", false, p.isPotionActive(Potion.resistance));
            is(name + ": the set's other effects stay", true, p.isPotionActive(Potion.fireResistance));
        }
        near(name + ": a hit in the window", click, g3(p, 1.0));
    }

    // ---- the final scheme: a G3's click takes 20 / N, N the pair's hit clicks on the set (BalanceFinalRule)

    private void scheme() {
        schemed("none", player());
        schemed("security", player(ModItems.security_boots, ModItems.security_legs, ModItems.security_plate, ModItems.security_helmet));
    }

    private void schemed(String set, Target p) {
        double click = click(set);
        near("the scheme on " + set + ": the body", click, g3(p, 1.0));
        tick(20);
        p.setHealth(20F);
        near("the scheme on " + set + ": the head", Math.min(16, click * 1.75), g3(p, 1.7));
        tick(20);
        p.setHealth(20F);
        float sour = g3(corroded(p), 1.0);
        LOG.info("the scheme on {} in the acid: {}", set, sour);
        if (set.equals("none") ? Math.abs(sour - click) > 1E-3 : sour < click - 1E-3) wrong.add("the scheme on " + set + " in the acid: " + sour + " of " + click);
    }

    /** what a click of the G3 with the SP takes of 20 on {@code set} */
    private static double click(String set) {
        try {
            java.lang.reflect.Method m = Class.forName("acup.gunfeel.BalanceFinalBase").getDeclaredMethod("hitClicks", String.class, String.class);
            m.setAccessible(true);
            double clicks = (Double) m.invoke(null, "g3.r556_sp", set);
            LOG.info("{}: {} clicks", set, clicks);
            return 20 / clicks;
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** one shot of a player's G3, by the constructor NTM's guns fire with */
    private float g3(Target p, double height) {
        Target shooter = player();
        shooter.inventory.mainInventory[shooter.inventory.currentItem] = new ItemStack(ModItems.gun_g3);
        EntityBulletBaseMK4 b = new EntityBulletBaseMK4(shooter, XFactory556mm.r556_sp, 5F, 0F, 0, 0, 0);
        level.spawnEntityInWorld(b);
        return lost(p, () -> b.config.onEntityHit.accept(b, at(p, height)));
    }

    /** the pool left (NaN: not the pool's phase) */
    private static float left(EuphImmunityBase.Kit kit, Target p) {
        try {
            java.lang.reflect.Method m = EuphImmunity.class.getDeclaredMethod("poolOf", EuphImmunityBase.Kit.class, EntityLivingBase.class);
            m.setAccessible(true);
            return (Float) m.invoke(null, kit, p);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** a bullet through the game's own hurt, which asks the attack event twice */
    private float game(Target p) {
        EntityZombie shooter = zombie();
        Entity b = bullet(shooter, XFactory762mm.r762_sp, 5000F);
        return lost(p, () -> p.attackEntityFrom(BulletConfig.getDamage(b, shooter, DamageClass.PHYSICAL), 5000F));
    }

    private void wearTick(Target p) {
        for (ItemStack s : p.inventory.armorInventory)
            if (s.getItem() instanceof ArmorEuphemium a) a.onArmorTick(level, p, s);
    }
}
