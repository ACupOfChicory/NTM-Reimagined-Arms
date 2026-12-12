package acup.gunfeel.dev;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.config.ServerConfig;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.inventory.OreDictManager;
import com.hbm.inventory.OreDictManager.DictFrame;
import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.NTMMaterial;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ItemModInsert;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;
import com.hbm.items.machine.ItemMold;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmo;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumAmmoSecret;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumModSpecial;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.hbm.items.weapon.sedna.factory.XFactory44;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.hbm.util.DamageResistanceHandler;
import com.mojang.authlib.GameProfile;

import acup.gunfeel.BalanceGuns;
import acup.gunfeel.BalanceKit;
import acup.gunfeel.CoreServices;
import acup.gunfeel.GunMechanismRecipes;
import acup.gunfeel.GunWeight;
import acup.gunfeel.RoundNumbers;
import acup.gunfeel.ServerSettings;
import acup.gunfeel.host.RoundTable;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.DamageSource;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;

/**
 * The guns' balance in a running server: the rounds' names against the table's, shots and hits of NTM's own guns and
 * rounds, the receivers, hbmServer.json's bases, the recipes, the mechanisms, the guns' weight, the inserts. The numbers
 * expected are NTM's (its factories) times the table's lines, worked out by hand.
 */
public final class GunBalanceCheck {
    private static final Logger LOG = LogManager.getLogger("GunBalanceCheck");
    private static final int Y = 220;
    /** the mod's own rounds, not among NTM's */
    private static final Set<String> NOT_NTMS = Set.of("bmg50_nuclear", "g12_rubber_slug", "g12_shock", "r556_duplex", "r762_duplex");

    private final WorldServer level;
    private final double x, z;
    private final List<String> wrong = new ArrayList<>();

    private GunBalanceCheck(WorldServer level) {
        this.level = level;
        x = level.getSpawnPoint().posX + 0.5;
        z = level.getSpawnPoint().posZ + 0.5;
    }

    public static void run(MinecraftServer server) {
        GunBalanceCheck c = new GunBalanceCheck(server.worldServerForDimension(0));
        try {
            settings(Map.of());
            c.names();
            c.shots();
            c.hits();
            c.receivers();
            c.config();
            c.compatibility();
            c.mechanisms();
            c.recipes();
            c.weight();
            c.kit();
        } finally {
            ServerSettings.useRemote(null);
            tick();
        }
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    private void expect(String what, Object want, Object got) {
        boolean same = want instanceof Number a && got instanceof Number b ? Math.abs(a.doubleValue() - b.doubleValue()) < 1E-4 : java.util.Objects.equals(want, got);
        LOG.info("{}: {}", what, got);
        if (!same) wrong.add(what + ": " + got + ", not " + want);
    }

    /** the settings as a client gets them from a server, at once; the mod's own for the keys not given */
    private static void settings(Map<String, String> keys) {
        ServerSettings.useRemote(new ServerSettings.Snapshot("", keys, Map.of(), ""));
        tick();
    }

    private static void tick() {
        new BalanceGuns.Ticks().server(new TickEvent.ServerTickEvent(TickEvent.Phase.END));
    }

    private static final Map<String, String> NTMS = Map.of("balance", "ntm", "gunMechanismRecipes", "false");

    // ---- names

    private void names() {
        RoundTable table = CoreServices.load(RoundTable.class, RoundTable.MISSING);
        Set<String> there = new HashSet<>();
        int standard = 0, secret = 0;
        for (BulletConfig b : BulletConfig.configs) {
            int n = RoundNumbers.number(b);
            String name = table.name(n);
            there.add(name);
            if (b.ammo == null) {
                same("a round with no item", "config_" + b.id, name);
                continue;
            }
            if (table.name(n) != name) wrong.add(name + ": not the same name object again");
            if (b.ammo.item == ModItems.ammo_standard) {
                same("standard " + b.id, EnumAmmo.values()[b.ammo.meta].name().toLowerCase(Locale.ROOT), name);
                standard++;
            } else if (b.ammo.item == ModItems.ammo_secret) {
                same("secret " + b.id, "secret_" + EnumAmmoSecret.values()[b.ammo.meta].name().toLowerCase(Locale.ROOT), name);
                secret++;
            } else {
                LOG.info("round {}: {}", b.id, name);
            }
        }
        LOG.info("{} rounds: {} standard, {} secret", BulletConfig.configs.size(), standard, secret);
        expect("the .50 FMJ", "bmg50_fmj", BalanceGuns.ammoName(XFactory50.bmg50_fmj));
        expect("the black .50", "secret_bmg50_black", BalanceGuns.ammoName(XFactory50.bmg50_black));
        expect("NTM has rounds of both kinds", true, standard > 80 && secret >= 8);
        String lost;
        try {
            lost = table.name(1_000_000);
        } catch (RuntimeException e) {
            lost = "thrown";
        }
        expect("a number of no round", "thrown", lost);
        Set<String> guns = new HashSet<>(), rounds = new HashSet<>();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(GunBalanceCheck.class.getResourceAsStream("/ntmgunfeel-balance-guns.tsv"), StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null;) {
                String[] f = line.split("\t");
                if (line.startsWith("#") || f.length < 3) continue;
                guns.add(f[0].trim());
                rounds.add(f[1].trim());
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        guns.removeIf(g -> item("gun_" + g) instanceof ItemGunBaseNT);
        expect("the table's guns NTM has not", Set.of(), guns);
        rounds.remove("*");
        rounds.removeAll(there);
        rounds.removeAll(NOT_NTMS);
        expect("the table's rounds NTM has not", Set.of(), rounds);
    }

    private void same(String what, String want, String got) {
        if (!want.equals(got)) wrong.add(what + ": " + got + ", not " + want);
    }

    private static Item item(String name) {
        return (Item) Item.itemRegistry.getObject("hbm:item." + name);
    }

    // ---- shots and hits

    private FakePlayer holding(Item gun) {
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.nameUUIDFromBytes("gunbalance".getBytes()), "gunbalance"));
        p.setLocationAndAngles(x, Y, z, 0F, 0F);
        p.inventory.currentItem = 0;
        p.inventory.setInventorySlotContents(0, gun == null ? null : new ItemStack(gun));
        return p;
    }

    /** a bullet of base damage 10 */
    private float shot(Item gun, BulletConfig b) {
        return new EntityBulletBaseMK4(holding(gun), b, 10F, 0F, 0D, 0D, 0D).damage;
    }

    private void shots() {
        expect("G3 5.56 FMJ", 10 * 0.8 * 1.65, shot(ModItems.gun_g3, XFactory556mm.r556_fmj));
        expect("G3 5.56 AP", 10 * 1.25 * 0.748, shot(ModItems.gun_g3, XFactory556mm.r556_ap));
        expect("grease gun 9 mm FMJ", 10 * 0.8 * 2.65, shot(ModItems.gun_greasegun, XFactory9mm.p9_fmj));
        expect("protege .44 black powder", 10 * 0.75 * 2, shot(ModItems.gun_heavy_revolver_protege, XFactory44.m44_bp));
        expect("no gun in the hand", 10 * 0.8, shot(null, XFactory556mm.r556_fmj));
        expect("a stick in the hand", 10 * 0.8, shot(Items.stick, XFactory556mm.r556_fmj));
        EntityZombie mob = new EntityZombie(level);
        mob.setLocationAndAngles(x, Y, z, 0F, 0F);
        mob.setCurrentItemOrArmor(0, new ItemStack(ModItems.gun_g3));
        expect("a mob's G3", 10 * 0.8 * 1.65, new EntityBulletBaseMK4(mob, XFactory556mm.r556_fmj, 10F, 0F, 0D, 0D, 0D).damage);
        // a piece of a burst shell: NTM gives it its whole damage, the round's own and the table's are in it
        expect("a submunition", 10, new EntityBulletBaseMK4(level, holding(ModItems.gun_g3), XFactory556mm.r556_fmj, 10F, 0F, 0D, 0D, 1D, x, Y, z).damage);
        // NTM's own trigger: base 5, a new gun's wear 1
        expect("a click of the G3", List.of(5 * 0.8 * 1.65), fired());
        settings(NTMS);
        expect("NTM's: G3 5.56 FMJ", 10 * 0.8, shot(ModItems.gun_g3, XFactory556mm.r556_fmj));
        expect("NTM's: a click of the G3", List.of(5 * 0.8), fired());
        settings(Map.of());
    }

    private void expect(String what, List<Double> want, List<Double> got) {
        expect(what + ", bullets", want.size(), got.size());
        for (int i = 0; i < want.size() && i < got.size(); i++) expect(what, want.get(i), got.get(i));
    }

    /** the damage of the bullets one click of a G3 with 5.56 FMJ puts into the world */
    private List<Double> fired() {
        FakePlayer p = holding(ModItems.gun_g3);
        ItemStack stack = p.getHeldItem();
        ItemGunBaseNT gun = (ItemGunBaseNT) stack.getItem();
        GunConfig config = gun.getConfig(stack, 0);
        MagazineSingleTypeBase mag = (MagazineSingleTypeBase) config.getReceivers(stack)[0].getMagazine(stack);
        mag.setType(stack, XFactory556mm.r556_fmj);
        mag.setAmount(stack, 20);
        ItemGunBaseNT.setState(stack, 0, GunState.IDLE);
        ItemGunBaseNT.setIsDrawn(stack, true);
        Set<Object> before = new HashSet<>(level.loadedEntityList);
        Lego.clickReceiver(stack, new ItemGunBaseNT.LambdaContext(config, p, p.inventory, 0), 0);
        List<Double> out = new ArrayList<>();
        for (Object e : new ArrayList<Object>(level.loadedEntityList)) {
            if (before.contains(e) || !(e instanceof EntityBulletBaseMK4 b)) continue;
            out.add((double) b.damage);
            b.setDead();
        }
        return out;
    }

    /** what NTM's hurt of the dummy was given */
    public static final class Seen {
        final EntityZombie dummy;
        float damage = Float.NaN, neg = Float.NaN, pen = Float.NaN;

        Seen(EntityZombie dummy) {
            this.dummy = dummy;
        }

        @SubscribeEvent
        public void hurt(LivingAttackEvent e) {
            if (e.entityLiving != dummy) return;
            damage = e.ammount;
            neg = DamageResistanceHandler.currentPDT;
            pen = DamageResistanceHandler.currentPDR;
        }
    }

    private void hit(String what, Item gun, BulletConfig b, double damage, double neg, double pen) {
        FakePlayer p = holding(gun);
        EntityZombie dummy = new EntityZombie(level);
        dummy.setLocationAndAngles(x, Y, z + 4, 0F, 0F);
        dummy.getEntityAttribute(SharedMonsterAttributes.maxHealth).setBaseValue(1000);
        dummy.setHealth(1000F);
        level.spawnEntityInWorld(dummy);
        Seen seen = new Seen(dummy);
        MinecraftForge.EVENT_BUS.register(seen);
        try {
            if (b.pType == BulletConfig.ProjectileType.BEAM) new EntityBulletBeamBase(p, b, 10F, 0F, 0D, 0D, 0D);
            else {
                // in the world: a hit stops it, and that is sent to those who track it
                EntityBulletBaseMK4 bullet = new EntityBulletBaseMK4(p, b, 10F, 0F, 0D, 0D, 0D);
                level.spawnEntityInWorld(bullet);
                b.onEntityHit.accept(bullet, new MovingObjectPosition(dummy));
                level.removeEntity(bullet);
            }
        } finally {
            MinecraftForge.EVENT_BUS.unregister(seen);
            level.removeEntity(dummy);
        }
        expect(what + ": damage", damage, seen.damage);
        expect(what + ": threshold negation", neg, seen.neg);
        expect(what + ": piercing", pen, seen.pen);
    }

    private void hits() {
        // the table's 20 and 0.15 on the round's 7 and 0.1
        hit("Penance .50 FMJ", ModItems.gun_amat_penance, XFactory50.bmg50_fmj, 10 * 0.8 * 2, 27, 0.25);
        hit("AMAT .50 FMJ of NTM's numbers", null, XFactory50.bmg50_fmj, 10 * 0.8, 7, 0.1);
        // 26.2's thresholds 10 and 15 with the table's 30 and 20
        Item glory = ModItems.gun_laser_pistol_morning_glory;
        hit("Morning Glory", glory, XFactoryEnergy.energy_emerald, 10 * XFactoryEnergy.energy_emerald.damageMult * 2, 40, 0.5);
        hit("Morning Glory, overcharge", glory, XFactoryEnergy.energy_emerald_overcharge, 10 * XFactoryEnergy.energy_emerald_overcharge.damageMult * 2, 35, 0.5);
        settings(NTMS);
        hit("NTM's Morning Glory", glory, XFactoryEnergy.energy_emerald, 10 * XFactoryEnergy.energy_emerald.damageMult, 50, 0.5);
        settings(Map.of());
    }

    // ---- receivers

    private static Receiver receiver(String gun) {
        ItemStack stack = new ItemStack(item("gun_" + gun));
        return ((ItemGunBaseNT) stack.getItem()).getConfig(stack, 0).getReceivers(stack)[0];
    }

    private static int capacity(String gun) {
        ItemStack stack = new ItemStack(item("gun_" + gun));
        return receiver(gun).getMagazine(stack).getCapacity(stack);
    }

    private static List<Object> numbers(String gun) {
        ItemStack stack = new ItemStack(item("gun_" + gun));
        Receiver r = receiver(gun);
        return List.of(r.getDelayAfterFire(stack), r.getRefireOnHold(stack), capacity(gun), r.getBaseDamage(stack));
    }

    private void receivers() {
        String[] guns = {"autoshotgun_heretic", "am180", "amat_penance", "amat_subtlety", "mas36", "laser_pistol_morning_glory", "aberrator", "aberrator_eott", "g3"};
        settings(NTMS);
        List<List<Object>> ntm = new ArrayList<>();
        for (String g : guns) ntm.add(numbers(g));
        LOG.info("NTM's: {}", ntm);
        settings(Map.of());
        for (int i = 0; i < guns.length; i++) {
            List<Object> want = new ArrayList<>(ntm.get(i));
            switch (guns[i]) {
                case "autoshotgun_heretic" -> {
                    want.set(0, 12);
                    want.set(1, false);
                    want.set(2, 24);
                }
                case "am180" -> {
                    want.set(0, 3);
                    want.set(2, 60);
                }
                case "amat_penance" -> want.set(0, 15);
                case "amat_subtlety", "mas36" -> want.set(0, 17);
                case "laser_pistol_morning_glory" -> want.set(3, 40F);
                case "aberrator" -> want.set(2, 9);
                case "aberrator_eott" -> want.set(2, 8);
                default -> {
                }
            }
            expect(guns[i] + ": pause, auto, magazine, base", want, numbers(guns[i]));
        }
        settings(NTMS);
        for (int i = 0; i < guns.length; i++) expect(guns[i] + ", NTM's again", ntm.get(i), numbers(guns[i]));
        settings(Map.of());
    }

    private static float glory() {
        return receiver("laser_pistol_morning_glory").getBaseDamage(new ItemStack(ModItems.gun_laser_pistol_morning_glory));
    }

    // NTM's default is 30, the balance's base 40
    private void config() {
        float def = XFactoryEnergy.GUN_MORNING_GLORY_DAMAGE.get();
        expect("NTM's default", 30, def);
        try {
            XFactoryEnergy.GUN_MORNING_GLORY_DAMAGE.set(60F);
            tick();
            expect("Morning Glory, the number of hbmServer.json doubled", 80, glory());
            settings(NTMS);
            expect("NTM's with it", 60, glory());
            settings(Map.of());
            expect("the balance's again", 80, glory());
            XFactoryEnergy.GUN_MORNING_GLORY_DAMAGE.set(0F);
            tick();
            expect("Morning Glory, the number 0", 0, glory());
        } finally {
            XFactoryEnergy.GUN_MORNING_GLORY_DAMAGE.set(def);
            tick();
        }
        expect("Morning Glory, the default again", 40, glory());
    }

    private void compatibility() {
        ServerConfig.DAMAGE_COMPATIBILITY_MODE.set(true);
        try {
            tick();
            expect("compatibility mode: the G3's shot", 10 * 0.8, shot(ModItems.gun_g3, XFactory556mm.r556_fmj));
            expect("compatibility mode: Morning Glory's base", 30, glory());
            expect("compatibility mode: its round's threshold", 50, XFactoryEnergy.energy_emerald.armorThresholdNegation);
        } finally {
            ServerConfig.DAMAGE_COMPATIBILITY_MODE.set(false);
            tick();
        }
        expect("after it: Morning Glory's base", 40, glory());
        expect("after it: its round's threshold", 10, XFactoryEnergy.energy_emerald.armorThresholdNegation);
        expect("after it: the overcharge's", 15, XFactoryEnergy.energy_emerald_overcharge.armorThresholdNegation);
    }

    // ---- mechanisms and recipes

    private void mechanisms() {
        Map<String, NTMMaterial> five = Map.of(OreDictManager.STEEL.mechanism(), Mats.MAT_STEEL, OreDictManager.DURA.mechanism(), Mats.MAT_DURA,
                OreDictManager.DESH.mechanism(), Mats.MAT_DESH, OreDictManager.FERRO.mechanism(), Mats.MAT_FERRO, OreDictManager.TCALLOY.mechanism(), Mats.MAT_TCALLOY);
        five.forEach((ore, mat) -> {
            List<ItemStack> all = OreDictionary.getOres(ore);
            expect(ore + " in the ore dictionary", 1, all.size());
            if (all.isEmpty()) return;
            expect(ore + " is NTM's part", true, all.get(0).getItem() == ModItems.part_mechanism && all.get(0).getItemDamage() == mat.id);
            ItemStack cast = null;
            for (ItemMold.Mold m : ItemMold.molds) if (m instanceof ItemMold.MoldShape s && s.shape == MaterialShapes.MECHANISM) cast = m.getOutput(mat);
            expect(ore + " from the mold", true, cast != null && cast.getItem() == ModItems.part_mechanism && cast.getItemDamage() == mat.id);
            expect(ore + ": its name", false, all.get(0).getDisplayName().contains("."));
            LOG.info("{}: {}", ore, all.get(0).getDisplayName());
        });
    }

    private static Object one(Object of) {
        if (of instanceof String ore) {
            List<ItemStack> all = OreDictionary.getOres(ore);
            if (all.isEmpty()) throw new IllegalStateException("nothing in the ore dictionary is " + ore);
            ItemStack s = all.get(0).copy();
            if (s.getItemDamage() == OreDictionary.WILDCARD_VALUE) s.setItemDamage(0);
            return s;
        }
        if (of instanceof Item i) return new ItemStack(i);
        if (of instanceof net.minecraft.block.Block b) return new ItemStack(b);
        return of;
    }

    /** what the crafting table gives for the shape (rows, then letter and thing in turns); "" for nothing */
    private String craft(Object... of) {
        InventoryCrafting grid = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer p) {
                return true;
            }
        }, 3, 3);
        List<String> rows = new ArrayList<>();
        int at = 0;
        while (of[at] instanceof String row) {
            rows.add(row);
            at++;
        }
        Map<Character, Object> things = new java.util.HashMap<>();
        for (; at < of.length; at += 2) things.put((Character) of[at], one(of[at + 1]));
        for (int r = 0; r < rows.size(); r++)
            for (int c = 0; c < rows.get(r).length(); c++)
                if (rows.get(r).charAt(c) != ' ') grid.setInventorySlotContents(r * 3 + c, ((ItemStack) things.get(rows.get(r).charAt(c))).copy());
        ItemStack made = CraftingManager.getInstance().findMatchingRecipe(grid, level);
        return made == null ? "" : Item.itemRegistry.getNameForObject(made.getItem()).replace("hbm:item.", "");
    }

    private static final Object WOOL = new ItemStack(Blocks.wool, 1, 14);

    private static ItemStack circuit(EnumCircuitType type) {
        return DictFrame.fromOne(ModItems.circuit, type);
    }

    // the balance's, of 26.2's recipe files
    private String helmet(EnumCircuitType c) {
        return craft("W W", "W W", "SCS", 'W', WOOL, 'S', OreDictManager.STEEL.ingot(), 'C', circuit(c));
    }

    private String teslaOurs(DictFrame mechanism) {
        return craft("PCP", "BRB", "MGE", 'P', OreDictManager.CMB.plateWelded(), 'C', ModItems.coil_copper, 'B', OreDictManager.ANY_RESISTANTALLOY.heavyBarrel(),
                'R', OreDictManager.ANY_RESISTANTALLOY.heavyReceiver(), 'M', mechanism.mechanism(), 'G', OreDictManager.ANY_PLASTIC.grip(), 'E', circuit(EnumCircuitType.QUANTUM));
    }

    private String teslaNtms(DictFrame mechanism) {
        return craft("CCC", "BRB", "MGE", 'C', ModItems.coil_copper, 'B', OreDictManager.ANY_RESISTANTALLOY.heavyBarrel(),
                'R', OreDictManager.ANY_RESISTANTALLOY.heavyReceiver(), 'M', mechanism.mechanism(), 'G', OreDictManager.ANY_PLASTIC.grip(), 'E', circuit(EnumCircuitType.ADVANCED));
    }

    private String revolver(DictFrame mechanism) {
        return craft("BRM", "  G", 'B', OreDictManager.STEEL.lightBarrel(), 'R', OreDictManager.STEEL.lightReceiver(), 'M', mechanism.mechanism(), 'G', OreDictManager.WOOD.grip());
    }

    private String charger(Object rubber) {
        return craft("MMM", "BBL", "GG ", 'M', OreDictManager.STEEL.mechanism(), 'B', OreDictManager.STEEL.heavyBarrel(), 'G', OreDictManager.STEEL.grip(), 'L', rubber);
    }

    private void recipes() {
        int size = CraftingManager.getInstance().getRecipeList().size();
        expect("diesel helmet, basic circuit", "dieselsuit_helmet", helmet(EnumCircuitType.BASIC));
        expect("diesel helmet, analog circuit", "", helmet(EnumCircuitType.ANALOG));
        Item armor = ModItems.plate_armor_titanium;
        ItemStack basic = circuit(EnumCircuitType.BASIC), quantum = circuit(EnumCircuitType.QUANTUM);
        String steel = OreDictManager.STEEL.ingot(), cast = OreDictManager.DURA.plateCast();
        expect("diesel chestplate", "dieselsuit_plate", craft("WHW", "CDC", "SHS", 'W', WOOL, 'S', steel, 'C', basic, 'D', com.hbm.blocks.ModBlocks.machine_diesel, 'H', cast));
        expect("diesel leggings", "dieselsuit_legs", craft("MHM", "S S", "WHW", 'W', WOOL, 'S', steel, 'M', ModItems.motor, 'H', cast));
        expect("T-51 chestplate", "t51_plate", craft("MPM", "TBT", "PCP", 'M', ModItems.motor, 'P', armor, 'T', ModItems.gas_empty, 'B', ModItems.titanium_plate, 'C', basic));
        expect("T-51 leggings", "t51_legs", craft("MPM", "PBP", "PCP", 'M', ModItems.motor, 'P', armor, 'B', ModItems.titanium_legs, 'C', basic));
        expect("T-51 boots", "t51_boots", craft("PCP", "PBP", 'P', armor, 'B', ModItems.titanium_boots, 'C', basic));
        Supplier<String> medxOurs = () -> craft(" N ", "PSP", " N ", 'N', Items.quartz, 'P', ModItems.plate_polymer, 'S', ModItems.syringe_metal_empty),
                medxNtms = () -> craft(" N ", "NSN", " N ", 'N', Items.quartz, 'S', ModItems.syringe_metal_empty);
        expect("Med-X", "syringe_metal_medx", medxOurs.get());
        expect("Med-X of NTM's", "", medxNtms.get());
        expect("Tau", "gun_tau", craft("PRD", "PTT", "GMS", 'P', ModItems.plate_dineutronium, 'R', OreDictManager.BIGMT.lightReceiver(), 'D', quantum,
                'T', ModItems.coil_magnetized_tungsten, 'G', OreDictManager.ANY_HARDPLASTIC.grip(), 'M', OreDictManager.BIGMT.mechanism(), 'S', OreDictManager.ANY_HARDPLASTIC.stock()));
        expect("Lasrifle", "gun_lasrifle", craft("DLC", "BRS", "MG ", 'D', ModItems.crystal_schraranium, 'L', DictFrame.fromOne(ModItems.weapon_mod_special, EnumModSpecial.SCOPE),
                'C', quantum, 'B', OreDictManager.ANY_BISMOIDBRONZE.lightBarrel(), 'R', OreDictManager.ANY_BISMOIDBRONZE.lightReceiver(),
                'S', OreDictManager.ANY_HARDPLASTIC.stock(), 'M', OreDictManager.BIGMT.mechanism(), 'G', OreDictManager.ANY_HARDPLASTIC.grip()));
        expect("Tesla Cannon, saturnite", "gun_tesla_cannon", teslaOurs(OreDictManager.BIGMT));
        expect("Tesla Cannon, weapon steel", "", teslaOurs(OreDictManager.WEAPONSTEEL));
        expect("light revolver, steel", "gun_light_revolver", revolver(OreDictManager.STEEL));
        expect("light revolver, gunmetal", "", revolver(OreDictManager.GUNMETAL));
        expect("charge thrower, leather", "gun_charge_thrower", charger(Items.leather));
        expect("charge thrower, rubber", "gun_charge_thrower", charger(OreDictManager.ANY_RUBBER.ingot()));
        GunMechanismRecipes.RECIPES.forEach((gun, swap) -> mechanism(gun, GunMechanismRecipes.BALANCE.getOrDefault(gun, swap.to())));

        settings(Map.of("gunMechanismRecipes", "false"));
        expect("no mechanisms: Tesla Cannon, weapon steel", "gun_tesla_cannon", teslaOurs(OreDictManager.WEAPONSTEEL));
        expect("no mechanisms: light revolver, gunmetal", "gun_light_revolver", revolver(OreDictManager.GUNMETAL));
        expect("no mechanisms: light revolver, steel", "", revolver(OreDictManager.STEEL));
        settings(Map.of("balance", "ntm"));
        expect("NTM's balance: Tesla Cannon, technetium steel", "gun_tesla_cannon", teslaNtms(OreDictManager.TCALLOY));
        expect("NTM's balance: Tesla Cannon of ours", "", teslaOurs(OreDictManager.BIGMT));
        settings(NTMS);
        expect("NTM's: Tesla Cannon, weapon steel", "gun_tesla_cannon", teslaNtms(OreDictManager.WEAPONSTEEL));
        expect("NTM's: diesel helmet, analog circuit", "dieselsuit_helmet", helmet(EnumCircuitType.ANALOG));
        expect("NTM's: diesel helmet, basic circuit", "", helmet(EnumCircuitType.BASIC));
        expect("NTM's: Med-X", "syringe_metal_medx", medxNtms.get());
        GunMechanismRecipes.RECIPES.forEach((gun, swap) -> mechanism(gun, swap.from()));
        settings(Map.of());
        expect("and back: Med-X", "syringe_metal_medx", medxOurs.get());
        expect("and back: Tesla Cannon", "gun_tesla_cannon", teslaOurs(OreDictManager.BIGMT));
        expect("recipes in all", size, CraftingManager.getInstance().getRecipeList().size());
    }

    /** every recipe of the gun takes this mechanism and no other */
    private void mechanism(String gun, String material) {
        Map<String, DictFrame> names = Map.of("steel", OreDictManager.STEEL, "gun_metal", OreDictManager.GUNMETAL, "dura_steel", OreDictManager.DURA, "workers_alloy", OreDictManager.DESH,
                "ferrouranium", OreDictManager.FERRO, "weapon_steel", OreDictManager.WEAPONSTEEL, "tc_alloy", OreDictManager.TCALLOY, "saturnite", OreDictManager.BIGMT);
        int recipes = 0;
        for (Object r : CraftingManager.getInstance().getRecipeList()) {
            ItemStack out = ((IRecipe) r).getRecipeOutput();
            if (out == null || out.getItem() != item(gun)) continue;
            recipes++;
            Set<String> takes = new HashSet<>();
            if (r instanceof ShapedOreRecipe s) for (Object in : s.getInput())
                if (in instanceof List<?> l && !l.isEmpty() && ((ItemStack) l.get(0)).getItem() == ModItems.part_mechanism)
                    names.forEach((name, m) -> {
                        if (OreDictionary.getOres(m.mechanism()) == l) takes.add(name);
                    });
            if (!takes.equals(Set.of(material))) wrong.add(gun + "'s mechanism: " + takes + ", not " + material);
        }
        if (recipes != (gun.equals("gun_charge_thrower") ? 2 : 1)) wrong.add(gun + ": " + recipes + " recipes");
    }

    // ---- weight, kit

    private void weight() {
        expect("minigun: super heavy", -0.12, slowed(ModItems.gun_minigun, false));
        expect("AMAT: heavy", -0.06, slowed(ModItems.gun_amat, false));
        expect("G3: medium", 0, slowed(ModItems.gun_g3, false));
        expect("minigun in creative", 0, slowed(ModItems.gun_minigun, true));
        FakePlayer p = holding(ModItems.gun_minigun);
        double before = speed(p);
        weigh(p);
        weigh(p);
        p.inventory.setInventorySlotContents(0, new ItemStack(ModItems.gun_amat));
        weigh(p);
        expect("from the minigun to the AMAT", -0.06, speed(p) / before - 1);
        p.inventory.setInventorySlotContents(0, null);
        weigh(p);
        expect("out of the hand", before, speed(p));
        String text = GunWeight.text(GunWeight.gun(new ItemStack(ModItems.gun_minigun)));
        LOG.info("the minigun's line: {}", text);
        expect("the line names the kind, the weight and the cost", true, !text.contains("ntmgunfeel.") && text.contains("12%"));
    }

    private static double speed(FakePlayer p) {
        return p.getEntityAttribute(SharedMonsterAttributes.movementSpeed).getAttributeValue();
    }

    private static void weigh(FakePlayer p) {
        new GunWeight.Events().tick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, p));
    }

    private double slowed(Item gun, boolean creative) {
        FakePlayer p = holding(gun);
        p.capabilities.isCreativeMode = creative;
        double before = speed(p);
        weigh(p);
        return speed(p) / before - 1;
    }

    private void kit() {
        expect("XSAPI off a bullet", 100 * 0.9 * 0.9, insert((ItemModInsert) ModItems.insert_xsapi, new DamageSource("arrow").setProjectile()));
        expect("XSAPI off a blow", 100 * 0.9, insert((ItemModInsert) ModItems.insert_xsapi, new DamageSource("mob")));
        List<String> tip = new ArrayList<>();
        ((ItemModInsert) ModItems.insert_xsapi).addDesc(tip, new ItemStack(ModItems.insert_xsapi), null);
        expect("XSAPI's line", true, tip.toString().contains("-10% proj"));
        tip.clear();
        try {
            ((ItemModInsert) ModItems.insert_xsapi).addInformation(new ItemStack(ModItems.insert_xsapi), holding(null), tip, false);
        } catch (NoSuchMethodError e) {
            // a dedicated server's Item has no tooltips: NTM calls the game's after its own lines
        }
        expect("XSAPI's tooltip", true, tip.toString().contains("-10% projectile"));
        settings(NTMS);
        expect("NTM's XSAPI off a bullet", 100 * 0.9 * 0.75, insert((ItemModInsert) ModItems.insert_xsapi, new DamageSource("arrow").setProjectile()));
        settings(Map.of());
        expect("inserts: the floor", 0.9, BalanceKit.insertBulletsNow(0.75F));
    }

    private float insert(ItemModInsert insert, DamageSource source) {
        LivingHurtEvent e = new LivingHurtEvent(holding(null), source, 100F);
        insert.modDamage(e, new ItemStack(Items.iron_chestplate));
        return e.ammount;
    }
}
