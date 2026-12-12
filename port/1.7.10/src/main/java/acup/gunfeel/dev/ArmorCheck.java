package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.entity.mob.EntityFBI;
import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.ArmorModHandler;
import com.hbm.handler.EntityEffectHandler;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ArmorDNT;
import com.hbm.items.armor.ArmorFSB;
import com.hbm.items.armor.ArmorFSBFueled;
import com.hbm.items.armor.ArmorFSBPowered;
import com.hbm.items.food.ItemFlask;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.util.DamageResistanceHandler.DamageClass;
import com.hbm.util.EntityDamageUtil;
import com.mojang.authlib.GameProfile;

import acup.gunfeel.ArmorAbilities;
import acup.gunfeel.BalanceKit;
import acup.gunfeel.CoreServices;
import acup.gunfeel.EntityBody;
import acup.gunfeel.PowerArmor;
import acup.gunfeel.host.ArmorSuits;
import acup.gunfeel.host.CapNow;
import acup.gunfeel.host.FinalShots;
import acup.gunfeel.host.HurtNow;
import acup.gunfeel.host.Hurts;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

/**
 * NTM's suits under the balance in a running server: what the full sets give (ArmorAbilities), the shield, the medicine
 * and the armour's points (BalanceKit), power armour's spread and recoil (PowerArmor), and the formula on real hits
 * (BalanceArmor). The numbers are the mod's default keys (balance = arms) put through 26.2's rules by hand.
 */
public final class ArmorCheck {
    private static final Logger LOG = LogManager.getLogger("ArmorCheck");
    private static final int Y = 215;

    private final WorldServer level;
    private final int x, z;
    private final List<String> wrong = new ArrayList<>();

    private ArmorCheck(WorldServer level) {
        this.level = level;
        x = level.getSpawnPoint().posX;
        z = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) {
        ArmorCheck c = new ArmorCheck(server.worldServerForDimension(0));
        c.suits();
        c.abilities();
        c.dns();
        c.sight();
        c.powerArmor();
        c.shield();
        c.medicine();
        c.hits();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    private void expect(String what, Object want, Object got) {
        boolean same = want instanceof Number a && got instanceof Number b ? Math.abs(a.doubleValue() - b.doubleValue()) < 2E-4 : want.equals(got);
        LOG.info("{}: {}", what, got);
        if (!same) wrong.add(what + ": " + got + ", not " + want);
    }

    /** Forge's FakePlayer with no connection, that can be hurt and take effects. */
    private static final class Victim extends FakePlayer {
        boolean using;

        Victim(WorldServer level, String name) {
            super(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
        }

        // past attackEntityFrom: a player just spawned takes nothing there for three seconds, and this one never ticks
        void gameHurt(DamageSource source, float amount) { damageEntity(source, amount); }

        @Override public void setItemInUse(ItemStack stack, int ticks) { using = true; }
        @Override public boolean isEntityInvulnerable() { return false; }
        @Override public boolean canAttackPlayer(EntityPlayer player) { return true; }
        @Override protected void onNewPotionEffect(PotionEffect e) { }
        @Override protected void onChangedPotionEffect(PotionEffect e, boolean again) { }
        @Override protected void onFinishedPotionEffect(PotionEffect e) { }
    }

    private Victim player(String name) {
        Victim p = new Victim(level, name);
        p.setPosition(x + 0.5, Y, z + 0.5);
        return p;
    }

    private EntityZombie zombie() {
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(x + 0.5, Y, z + 0.5, 0F, 0F);
        m.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(40);
        return m;
    }

    private static final Item[] T51 = {ModItems.t51_helmet, ModItems.t51_plate, ModItems.t51_legs, ModItems.t51_boots};
    private static final Item[] SECURITY = {ModItems.security_helmet, ModItems.security_plate, ModItems.security_legs, ModItems.security_boots};
    private static final Item[] BISMUTH = {ModItems.bismuth_helmet, ModItems.bismuth_plate, ModItems.bismuth_legs, ModItems.bismuth_boots};
    private static final Item[] SCHRABIDIUM = {ModItems.schrabidium_helmet, ModItems.schrabidium_plate, ModItems.schrabidium_legs, ModItems.schrabidium_boots};
    private static final Item[] CMB = {ModItems.cmb_helmet, ModItems.cmb_plate, ModItems.cmb_legs, ModItems.cmb_boots};
    private static final Item[] TRENCHMASTER = {ModItems.trenchmaster_helmet, ModItems.trenchmaster_plate, ModItems.trenchmaster_legs, ModItems.trenchmaster_boots};
    private static final Item[] DIESEL = {ModItems.dieselsuit_helmet, ModItems.dieselsuit_plate, ModItems.dieselsuit_legs, ModItems.dieselsuit_boots};
    private static final Item[] RPA = {ModItems.rpa_helmet, ModItems.rpa_plate, ModItems.rpa_legs, ModItems.rpa_boots};
    private static final Item[] FAU = {ModItems.fau_helmet, ModItems.fau_plate, ModItems.fau_legs, ModItems.fau_boots};
    private static final Item[] DNS = {ModItems.dns_helmet, ModItems.dns_plate, ModItems.dns_legs, ModItems.dns_boots};
    private static final Item[] EUPHEMIUM = {ModItems.euphemium_helmet, ModItems.euphemium_plate, ModItems.euphemium_legs, ModItems.euphemium_boots};

    /** {@code set} (head to feet) on, charged and fuelled */
    private static <T extends EntityLivingBase> T wear(T e, Item... set) {
        for (int i = 0; i < 4; i++) {
            ItemStack s = new ItemStack(set[i]);
            if (set[i] instanceof ArmorFSBPowered a) a.setCharge(s, a.maxPower);
            if (set[i] instanceof ArmorFSBFueled a) a.setFill(s, a.maxFuel);
            if (e instanceof EntityPlayer p) p.inventory.armorInventory[3 - i] = s;
            else e.setCurrentItemOrArmor(4 - i, s);
        }
        return e;
    }

    // ---- the suits

    private void suits() {
        ArmorSuits suits = CoreServices.load(ArmorSuits.class, null);
        for (EntityLivingBase e : new EntityLivingBase[] {player("suits"), zombie()}) {
            String who = e instanceof EntityPlayer ? "a player" : "a zombie";
            expect(who + " bare, DNS", false, suits.fullSet(EntityBody.of(e), ArmorSuits.DNS));
            wear(e, DNS);
            expect(who + " in DNS", true, suits.fullSet(EntityBody.of(e), ArmorSuits.DNS));
            expect(who + " in DNS, FAU", false, suits.fullSet(EntityBody.of(e), ArmorSuits.DIGAMMA));
            ItemStack legs = e.getEquipmentInSlot(2);
            ((ArmorFSBPowered) legs.getItem()).setCharge(legs, 0);
            expect(who + " in DNS with its leggings empty", false, suits.fullSet(EntityBody.of(e), ArmorSuits.DNS));
            wear(e, FAU);
            expect(who + " in FAU", true, suits.fullSet(EntityBody.of(e), ArmorSuits.DIGAMMA));
            wear(e, FAU[0], FAU[1], DNS[2], FAU[3]);
            expect(who + " in FAU with DNS leggings", false, suits.fullSet(EntityBody.of(e), ArmorSuits.DIGAMMA));
            wear(e, EUPHEMIUM);
            expect(who + " in euphemium", true, suits.fullSet(EntityBody.of(e), ArmorSuits.EUPHEMIUM));
            wear(e, EUPHEMIUM[0], EUPHEMIUM[1], EUPHEMIUM[2], Items.iron_boots);
            expect(who + " in euphemium with iron boots", false, suits.fullSet(EntityBody.of(e), ArmorSuits.EUPHEMIUM));
        }
        expect("T-51b is powered", true, suits.powered(EntityBody.of(wear(zombie(), T51)).worn(1)));
        expect("Security is powered", false, suits.powered(EntityBody.of(wear(zombie(), SECURITY)).worn(1)));
        expect("an empty slot is powered", false, suits.powered(EntityBody.of(zombie()).worn(1)));
    }

    // ---- what the sets give: NTM's effects on each tick, cut to the tier

    private void abilities() {
        // amplifiers: speed, jump, strength, regeneration, haste (-1: none)
        effects("bismuth (NTM: VII, VII, II)", BISMUTH, 2, 1, -1, 0, -1);
        effects("schrabidium (NTM: III, II, III)", SCHRABIDIUM, 2, 1, 1, -1, 2);
        effects("cmb (NTM: III, strength V)", CMB, 2, -1, 1, -1, 2);
        effects("trenchmaster (NTM: I, II, III)", TRENCHMASTER, 0, 0, 1, -1, 1);
        effects("dieselsuit (NTM: III, III)", DIESEL, 1, 0, -1, -1, -1);
        effects("T-51b (NTM: strength I)", T51, -1, -1, 0, -1, -1);
        effects("RPA (NTM: strength IV)", RPA, -1, -1, 1, -1, -1);
        effects("DNS (NTM: strength X, haste VIII, jump III)", DNS, -1, 1, 1, -1, 7);

        Victim p = wear(player("dashes"), BISMUTH);
        EntityEffectHandler.onUpdate(p);
        expect("NTM's dashes of bismuth", 3, ((ArmorFSB) BISMUTH[1]).dashCount);
        expect("dashes in bismuth", 2, HbmPlayerProps.getData(p).getDashCount());
    }

    private void effects(String what, Item[] set, int speed, int jump, int strength, int regen, int haste) {
        Victim p = wear(player("abilities"), set);
        ((ArmorFSB) set[1]).handleTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.START, p));
        effect(what + ": speed", speed, p, Potion.moveSpeed);
        effect(what + ": jump", jump, p, Potion.jump);
        effect(what + ": strength", strength, p, Potion.damageBoost);
        effect(what + ": regeneration", regen, p, Potion.regeneration);
        effect(what + ": haste", haste, p, Potion.digSpeed);
    }

    private void effect(String what, int want, EntityLivingBase e, Potion potion) {
        PotionEffect got = e.getActivePotionEffect(potion);
        expect(what, want, got == null ? -1 : got.getAmplifier());
    }

    // ---- DNS without its invulnerability (NTM: a bullet called off, a blast of 10 down to 0.01)

    private void dns() {
        Victim p = wear(player("dns"), DNS);
        ArmorDNT plate = (ArmorDNT) DNS[1];
        DamageSource bullet = BulletConfig.getDamage(null, null, DamageClass.PHYSICAL), blast = BulletConfig.getDamage(null, null, DamageClass.EXPLOSIVE);
        LivingAttackEvent attack = new LivingAttackEvent(p, bullet, 10F);
        plate.handleAttack(attack);
        expect("DNS calls a bullet off", false, attack.isCanceled());
        for (DamageSource source : new DamageSource[] {bullet, blast}) {
            LivingHurtEvent hurt = new LivingHurtEvent(p, source, 10F);
            plate.handleHurt(hurt);
            expect("DNS itself leaves of 10, " + source.damageType, 10F, hurt.ammount);
        }
    }

    // ---- players through a set's thermal vision

    private void sight() {
        Victim a = wear(player("sight"), DNS), b = player("seen");
        EntityZombie m = zombie();
        expect("tier of DNS", 8, ArmorAbilities.tierOf(DNS[1]));
        expect("tier of the steam suit", 4, ArmorAbilities.tierOf(ModItems.steamsuit_plate));
        expect("tier of FAU", 8, ArmorAbilities.tierOf(FAU[1]));
        expect("tier of an iron chestplate", 0, ArmorAbilities.tierOf(Items.iron_chestplate));
        b.setPosition(x + 10.5, Y, z + 0.5);
        m.setPosition(x + 40.5, Y, z + 0.5);
        expect("DNS sees a player 10 blocks away", true, ArmorAbilities.thermalKeeps("tier8", 16, 8, a, b));
        expect("a tier 7 set does not", false, ArmorAbilities.thermalKeeps("tier8", 16, 7, a, b));
        expect("a mob 40 blocks away is NTM's", true, ArmorAbilities.thermalKeeps("tier8", 16, 4, a, m));
        wall(Blocks.tallgrass);
        expect("through grass", true, ArmorAbilities.thermalKeeps("tier8", 16, 8, a, b));
        wall(Blocks.stone);
        expect("through a wall", false, ArmorAbilities.thermalKeeps("tier8", 16, 8, a, b));
        wall(Blocks.air);
        b.setPosition(x + 16.6, Y, z + 0.5);
        expect("out of the range", false, ArmorAbilities.thermalKeeps("tier8", 16, 8, a, b));
        expect("VATS shows a player", false, ArmorAbilities.vatsKeeps("tier8", b));
        expect("VATS shows a mob", true, ArmorAbilities.vatsKeeps("tier8", m));
    }

    // two blocks across the line between the eyes
    private void wall(net.minecraft.block.Block block) {
        for (int dy = 0; dy < 3; dy++) level.setBlock(x + 5, Y + dy, z, block, block == Blocks.tallgrass ? 1 : 0, 2);
    }

    // ---- power armour

    private void powerArmor() {
        share("bare", 1F, player("power"));
        share("T-51b", 0.8F, wear(player("power"), T51));
        share("trenchmaster", 0.7F, wear(player("power"), TRENCHMASTER));
        share("RPA", 0.5F, wear(player("power"), RPA));
        share("DNS", 0.4F, wear(player("power"), DNS));
        share("Security", 1F, wear(player("power"), SECURITY));
        share("the diesel suit", 1F, wear(player("power"), DIESEL));
        expect("the spread of a zombie in T-51b", 0.8F, PowerArmor.spread(wear(zombie(), T51), "hbm:gun_g3"));
    }

    private void share(String what, float want, EntityPlayer p) {
        expect("the spread in " + what, want, PowerArmor.spread(p, "hbm:gun_g3"));
        expect("the recoil in " + what, want, PowerArmor.recoil(p));
        expect("the camera's recoil in " + what, want, PowerArmor.cameraRecoil(p));
    }

    // ---- the shield

    private void shield() {
        Victim p = player("shield");
        HbmPlayerProps props = HbmPlayerProps.getData(p);
        ItemFlask flask = (ItemFlask) ModItems.flask_infusion;
        ItemStack stack = new ItemStack(flask, 64, ItemFlask.EnumInfusion.SHIELD.ordinal());
        flask.onEaten(stack, level, p);
        expect("a flask: NTM's count", 5F, props.maxShield);
        expect("a flask: the most", 2F, props.getEffectiveMaxShield());
        expect("a flask: the shield", 2F, props.shield);
        for (int i = 0; i < 6; i++) flask.onEaten(stack, level, p);
        expect("seven flasks: the shield", 14F, props.shield);
        expect("an eighth can be drunk", true, drinks(flask, stack, p));
        flask.onEaten(stack, level, p);
        expect("eight flasks: the cap", 16F, props.shield);
        expect("a ninth can be drunk", false, drinks(flask, stack, p));

        wear(p, T51);
        ArmorModHandler.applyMod(p.inventory.armorInventory[2], new ItemStack(ModItems.australium_iii));
        expect("with the mod, still the cap", 16F, props.getEffectiveMaxShield());
        props.maxShield = 0F;
        expect("the mod alone", 10F, props.getEffectiveMaxShield());

        // 100 ticks after the last hit, then 0.002 times the ticks since
        props.shield = 0F;
        props.lastDamage = 1000;
        p.ticksExisted = 1100;
        EntityEffectHandler.onUpdate(p);
        expect("100 ticks after a hit", 0F, props.shield);
        p.ticksExisted = 1101;
        EntityEffectHandler.onUpdate(p);
        expect("101 ticks after a hit", 0.002F, props.shield);
        p.ticksExisted = 1150;
        EntityEffectHandler.onUpdate(p);
        expect("150 ticks after a hit", 0.102F, props.shield);
    }

    private boolean drinks(ItemFlask flask, ItemStack stack, Victim p) {
        p.using = false;
        flask.onItemRightClick(stack, level, p);
        return p.using;
    }

    // ---- medicine

    private void medicine() {
        Victim p = player("medicine");
        p.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(40);
        EntityZombie m = zombie();
        for (EntityLivingBase e : new EntityLivingBase[] {p, m}) {
            String who = e == p ? "oneself" : "another";
            inject(ModItems.syringe_metal_medx, p, e);
            PotionEffect r = e.getActivePotionEffect(Potion.resistance);
            expect("Med-X on " + who, "0 for 1200", r == null ? "none" : r.getAmplifier() + " for " + r.getDuration());
            e.removePotionEffect(Potion.resistance.id);
            inject(ModItems.syringe_metal_psycho, p, e);
            r = e.getActivePotionEffect(Potion.resistance);
            expect("Psycho on " + who + " is NTM's", "0 for 2400", r == null ? "none" : r.getAmplifier() + " for " + r.getDuration());

            e.setHealth(1F);
            inject(ModItems.syringe_metal_stimpak, p, e);
            expect("a stimpak on " + who + " at once", 6F, e.getHealth());
            e.setHealth(1F);
            inject(ModItems.syringe_metal_super, p, e);
            expect("a super stimpak on " + who + " at once", 1F, e.getHealth());
            expect("its slowness", true, e.isPotionActive(Potion.moveSlowdown));
            // the first tick through the game's own event
            FMLCommonHandler.instance().onPostServerTick();
            expect("after a tick", 1F + 25F / 240F, e.getHealth());
            heal(119);
            expect("after half of it", 13.5F, e.getHealth());
            // another one: the more of the two left, not on top
            inject(ModItems.syringe_metal_super, p, e);
            heal(240);
            expect("another one, whole", 38.5F, e.getHealth());
            e.setHealth(1F);
            heal(5);
            expect("nothing after it", 1F, e.getHealth());
        }
    }

    private static void heal(int ticks) {
        BalanceKit.Events events = new BalanceKit.Events();
        for (int i = 0; i < ticks; i++) events.tick(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
    }

    private void inject(Item syringe, EntityPlayer p, EntityLivingBase e) {
        for (int i = 0; i < p.inventory.mainInventory.length; i++) p.inventory.mainInventory[i] = null;
        // NTM may hold a second one back for a while (potion sickness)
        for (Object o : new ArrayList<Object>(e.getActivePotionEffects())) e.removePotionEffect(((PotionEffect) o).getPotionID());
        ItemStack stack = new ItemStack(syringe, 2);
        if (e == p) syringe.onItemRightClick(stack, level, p);
        else syringe.hitEntity(stack, e, p);
        expect("used " + syringe.getUnlocalizedName(), 1, stack.stackSize);
    }

    // ---- hits: a player's shot of no pair of the gun table, so the formula's alone

    private void hits() {
        if (CoreServices.load(Hurts.class, null) == null || CoreServices.load(HurtNow.class, null) == null
                || CoreServices.load(CapNow.class, null) == null || CoreServices.load(FinalShots.class, null) == null) {
            LOG.warn("NOT RUN: the hits (this build has no damage ports: Hurts, HurtNow, CapNow, FinalShots)");
            return;
        }
        Victim shooter = player("shooter");
        EntityArrow round = new EntityArrow(level);
        DamageSource bullet = BulletConfig.getDamage(round, shooter, DamageClass.PHYSICAL), laser = BulletConfig.getDamage(round, shooter, DamageClass.LASER),
                electric = BulletConfig.getDamage(round, shooter, DamageClass.ELECTRIC), claws = DamageSource.causeMobDamage(zombie());

        // the flesh of a hit of 10: 8 + 6·(1 − e^(−2/6)) = 9.70081. T-51b: S 23, tau 4, so b 0.10, d 0.12
        // rho = 10/23, m = 0.1 + 0.78·rho³/(1 + rho³) = 0.159239; a zombie's own two points of armour: 23/25
        hit("a bullet on a zombie in T-51b", 1.544751 * 23 / 25, wear(zombie(), T51), bullet);
        hit("a bullet on a player in T-51b", 1.544751, wear(player("t51"), T51), bullet);
        gameHit("the same by the game's hurt", 1.544751, wear(player("t51"), T51), bullet);
        gameHit("the same on a zombie", 1.544751 * 23 / 25, wear(zombie(), T51), bullet);
        gameHit("claws by the game's hurt on a zombie in T-51b", 1.36, wear(zombie(), T51), claws);
        gameHit("claws by the game's hurt on a player in T-51b", 1.36, wear(player("t51"), T51), claws);
        // a beam: S·0.75, m 0.227183
        hit("a beam on a player in T-51b", 2.203859, wear(player("t51"), T51), laser);
        // 1.5 times on a powered chestplate: 15 at S·0.75, the flesh 12.131584, m 0.409417
        hit("electricity on a player in T-51b", 4.966874, wear(player("t51"), T51), electric);
        // not the formula's: NTM's (10 − 2)·0.85 and the set's 20 points, 5/25
        hit("claws on a zombie in T-51b", 1.36, wear(zombie(), T51), claws);
        // the FBI agent's ten points for the formula's hits, its vest's 20 for the others
        hit("a bullet on an FBI agent", 10 * 15 / 25D, agent(), bullet);
        hit("claws on an FBI agent", 10 * 5 / 25D, agent(), claws);
        // Security: S 56, tau 4, m 0.1044164
        hit("a bullet on an FBI agent in Security", 1.012925 * 15 / 25, wear(agent(), SECURITY), bullet);
        hit("a bullet on a player with no armour", 10, player("bare"), bullet);
    }

    private EntityFBI agent() {
        EntityFBI a = new EntityFBI(level);
        a.setLocationAndAngles(x + 0.5, Y, z + 0.5, 0F, 0F);
        for (int slot = 0; slot < 5; slot++) a.setCurrentItemOrArmor(slot, null);
        return a;
    }

    private void hit(String what, double want, EntityLivingBase e, DamageSource source) {
        float before = e.getHealth();
        EntityDamageUtil.attackEntityFromNT(e, source, 10F, true, false, 0D, 0F, 0F);
        expect(what, want, before - e.getHealth());
    }

    private void gameHit(String what, double want, EntityLivingBase e, DamageSource source) {
        float before = e.getHealth();
        if (e instanceof Victim v) v.gameHurt(source, 10F);
        else e.attackEntityFrom(source, 10F);
        expect(what, want, before - e.getHealth());
    }
}
