package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;

import acup.gunfeel.Config;
import acup.gunfeel.CoreServices;
import acup.gunfeel.EntityBody;
import acup.gunfeel.GripCommand;
import acup.gunfeel.GunDump;
import acup.gunfeel.RoundNumbers;
import acup.gunfeel.ammo.Duplex;
import acup.gunfeel.heat.OverheatBase;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGuns;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.IChatComponent;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * What core asks of NTM's guns (host.NtmGuns) on a mob's real ones in a running server, the table of all the guns
 * against lines of 26.2's, and /gunfeel. The numbers expected are 26.2's (src/test/gundata) and NTM's own set-up of the
 * guns (its XFactory classes).
 */
public final class NtmGunsCheck {
    private static final Logger LOG = LogManager.getLogger("NtmGunsCheck");
    private static final int Y = 215, MAIN = Body.MAIN_HAND, OFF = Body.OFF_HAND;

    // 26.2's lines of its own dump
    private static final String[] TABLE = {
            "hbm:gun_g3 0 0 hbm:ammo_standard_r556_ap 5 1 1.2500 1 1 1.2500 10 0.1500 0 1 0 0.0250 0.1250 10 2 1 true 3000 BULLET",
            "hbm:gun_g3 0 0 hbm:ammo_standard_r556_jhp 5 1 1.5000 1 1 1.5000 0 -0.2500 0 1 0 0.0250 0.1250 10 2 1 true 3000 BULLET",
            "hbm:gun_m2 0 0 hbm:ammo_standard_bmg50_du 7.5000 1 1.5000 1 1 1.2500 21 0.2500 0.0050 1 0 0.0250 0.1250 10 2 1 true 3000 BULLET",
            "hbm:gun_maresleg 0 0 hbm:ammo_standard_g12 16 1 0.1250 8 8 1.2500 2 0 0 1 0.0350 0.0250 0.1250 10 20 1 false 600 BULLET",
            "hbm:gun_am180 0 0 hbm:ammo_standard_p22_fmj 2 1 0.8000 1 1 1.2500 1 0.1000 0.0100 1 0 0.0250 0.1250 10 1 1 true 4425 BULLET",
            "hbm:gun_laser_pistol 0 0 hbm:ammo_standard_capacitor 25 1 1 1 1 1.2500 0 0 1 1 0 1 0.1250 10 5 1 false 500 BEAM",
            "hbm:gun_congolake 0 0 hbm:ammo_standard_g40_heat 20 1 0.5000 1 1 1.2500 0 0 0 1 0 0.0250 0.1250 2 24 1 false 400 BULLET",
            "hbm:gun_double_barrel 0 0 hbm:ammo_standard_g10_du 30 1 0.2500 10 10 1.2500 10 0.2000 0 1 0.0350 0.0250 0.1250 10 10 2 false 1000 BULLET",
            "hbm:gun_aberrator 0 0 hbm:ammo_secret_p35_800 100 1 1 1 1 1.2500 50 0.5000 0 1 0 0.0250 0.1250 10 13 1 false 2000 BEAM"};

    private final WorldServer level;
    private final NtmGuns guns = CoreServices.load(NtmGuns.class, NtmGuns.NONE);
    private final List<String> wrong = new ArrayList<>();

    private NtmGunsCheck(WorldServer level) {
        this.level = level;
    }

    public static void run(MinecraftServer server) throws java.io.IOException {
        NtmGunsCheck c = new NtmGunsCheck(server.worldServerForDimension(0));
        c.noGun();
        c.rifle();
        c.keys();
        c.belt();
        c.others();
        c.table();
        c.command();
        if (!c.wrong.isEmpty()) throw new AssertionError(String.join("\n", c.wrong));
    }

    private void expect(String what, Object want, Object got) {
        boolean same = want instanceof Number a && got instanceof Number b ? Math.abs(a.doubleValue() - b.doubleValue()) < 1E-5 : want.equals(got);
        LOG.info("{}: {}", what, got);
        if (!same) wrong.add(what + ": " + got + ", not " + want);
    }

    private void expect(String what, double[] want, float[] got) {
        LOG.info("{}: {}", what, Arrays.toString(got));
        for (int i = 0; i < want.length; i++) if (Math.abs(want[i] - got[i]) > 1E-5) wrong.add(what + "[" + i + "]: " + got[i] + ", not " + want[i]);
    }

    private EntityZombie mob(Item item) {
        ChunkCoordinates at = level.getSpawnPoint();
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(at.posX + 0.5, Y, at.posZ + 0.5, 0F, 0F);
        m.setCurrentItemOrArmor(0, item == null ? null : new ItemStack(item));
        return m;
    }

    private static Body holding(EntityZombie m) {
        return EntityBody.of(m);
    }

    // ---- hands without a gun

    private void noGun() {
        expect("the port is given", "acup.gunfeel.NtmGunsPort", guns.getClass().getName());
        empty("an empty hand", holding(mob(null)), MAIN);
        empty("a bow", holding(mob(Items.bow)), MAIN);
        empty("a gun, the off hand", holding(mob(ModItems.gun_g3)), OFF);
        empty("no living body", EntityBody.of(new EntityItem(level, 0, Y, 0, new ItemStack(ModItems.gun_g3))), MAIN);
    }

    private void empty(String what, Body b, int hand) {
        expect(what + ": a gun", false, guns.isGun(b, hand));
        expect(what + ": loaded", -1, guns.loaded(b, hand));
        expect(what + ": capacity", 0, guns.capacity(b, hand));
        expect(what + ": state", -1, guns.state(b, hand));
        expect(what + ": bullet", false, guns.bullet(b, hand, new float[NtmGuns.B_COUNT]));
        expect(what + ": rounds", -1, guns.rounds(b, hand, new int[4]));
        expect(what + ": aiming", false, guns.aiming(b, hand));
        expect(what + ": heat's gun", -1, guns.heatGun(b, hand));
        expect(what + ": settle", NtmGuns.NO_ROUNDS, guns.settle(b, hand, now -> 1));
        expect(what + ": fill", NtmGuns.NO_ROUNDS, guns.fill(b, hand));
        expect(what + ": reach", 0, guns.reach(b, hand));
        expect(what + ": the longest delay", 0, guns.maxDelay(b, hand));
    }

    // ---- a rifle with a magazine

    private static final int ALL = (1 << NtmGuns.R_COUNT) - 1;

    private void rifle() {
        EntityZombie m = mob(ModItems.gun_g3);
        Body b = holding(m);
        expect("G3: a gun", true, guns.isGun(b, MAIN));
        expect("G3: capacity", 30, guns.capacity(b, MAIN));
        expect("G3: filled", 30, guns.fill(b, MAIN));
        expect("G3: loaded", 30, guns.loaded(b, MAIN));
        expect("G3: settled from", 30, guns.settle(b, MAIN, now -> now - 13));
        expect("G3: settled to", 17, guns.loaded(b, MAIN));

        float[] r = new float[NtmGuns.R_COUNT];
        guns.receiver(b, MAIN, ALL, r);
        // reload(50): begin 50, a cycle 50, no end, no cocking
        expect("G3: receiver", new double[] {0, 1, 0.025, 5, 2, 50, 0, 0, 0}, r);
        Arrays.fill(r, -7F);
        guns.receiver(b, MAIN, 1 << NtmGuns.R_BASE_DAMAGE | 1 << NtmGuns.R_RELOAD_BEGIN, r);
        expect("G3: two of the receiver's", new double[] {-7, -7, -7, 5, -7, 50, -7, -7, -7}, r);

        double[] at = new double[3];
        expect("G3: a muzzle", true, guns.muzzle(b, MAIN, false, at));
        expect("G3: the muzzle", "[1.0, -0.15625, -0.25]", Arrays.toString(at));
        guns.muzzle(b, MAIN, true, at);
        expect("G3: the muzzle scoped", "[1.0, -0.15625, 0.0]", Arrays.toString(at));

        traits("G3", b, 30, 1, 2, 1, 10, 0, 1);
        int[] rounds = new int[8];
        int n = guns.rounds(b, MAIN, rounds);
        // (the mod's own last: Duplex)
        expect("G3: rounds", List.of(XFactory556mm.r556_sp, XFactory556mm.r556_fmj, XFactory556mm.r556_jhp, XFactory556mm.r556_ap, Duplex.r556()),
                Arrays.stream(rounds, 0, n).mapToObj(RoundNumbers::round).toList());
        int[] two = {0, 0};
        expect("G3: rounds counted past the array", 5, guns.rounds(b, MAIN, two));
        expect("G3: the AP loaded", NtmGuns.LOAD_SINGLE, guns.loadRound(b, MAIN, RoundNumbers.number(XFactory556mm.r556_ap)));
        float[] shot = new float[NtmGuns.B_COUNT];
        expect("G3: a bullet", true, guns.bullet(b, MAIN, shot));
        expect("G3: the AP's numbers", new double[] {10, 0, 1, 1.25, 0}, shot);
        expect("G3: a round NTM does not list", NtmGuns.LOAD_UNLISTED, guns.loadRound(b, MAIN, 1_000_000));
        expect("G3: the AP stays", true, guns.bullet(b, MAIN, shot) && shot[NtmGuns.B_DAMAGE_MULT] == 1.25F);

        expect("G3: not aiming", false, guns.aiming(b, MAIN));
        ItemGunBaseNT.setIsAiming(m.getHeldItem(), true);
        expect("G3: aiming", true, guns.aiming(b, MAIN));
        expect("G3: no barrel that heats", -1, guns.heatGun(b, MAIN));
        // the shot's 2, the reload's 50
        expect("G3: reach", 52, guns.reach(b, MAIN));
        expect("G3: the longest delay", 2, guns.maxDelay(b, MAIN));

        ItemGunBaseNT.GunState[] states = {ItemGunBaseNT.GunState.IDLE, ItemGunBaseNT.GunState.RELOADING, ItemGunBaseNT.GunState.COOLDOWN,
                ItemGunBaseNT.GunState.JAMMED, ItemGunBaseNT.GunState.DRAWING};
        for (int i = 0; i < states.length; i++) {
            ItemGunBaseNT.setState(m.getHeldItem(), 0, states[i]);
            expect("G3: state " + states[i], i, guns.state(b, MAIN));
        }
    }

    private void traits(String what, Body b, int capacity, double... want) {
        float[] t = new float[NtmGuns.T_COUNT];
        expect(what + ": the fire traits' capacity", capacity, guns.fireTraits(b, MAIN, t));
        expect(what + ": the fire traits", want, t);
    }

    // ---- a mob's keys

    private void keys() {
        ChunkCoordinates at = level.getSpawnPoint();
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) level.setBlock(at.posX + dx, Y - 1, at.posZ + dz, Blocks.stone);
        try {
            EntityZombie m = mob(ModItems.gun_g3);
            Body b = holding(m);
            guns.fill(b, MAIN);
            ItemStack gun = m.getHeldItem();
            ItemGunBaseNT.setState(gun, 0, ItemGunBaseNT.GunState.IDLE);
            Set<Object> before = new HashSet<>(level.loadedEntityList);
            guns.key(b, MAIN, NtmGuns.PRIMARY, true);
            expect("the trigger down: rounds", 29, guns.loaded(b, MAIN));
            expect("the trigger down: the state", NtmGuns.COOLDOWN, guns.state(b, MAIN));
            List<EntityBulletBaseMK4> flying = new ArrayList<>();
            for (Object e : level.loadedEntityList) if (!before.contains(e) && e instanceof EntityBulletBaseMK4 bullet) flying.add(bullet);
            expect("the trigger down: bullets in the world", 1, flying.size());
            for (EntityBulletBaseMK4 e : flying) {
                expect("the bullet is the mob's", true, e.getThrower() == m);
                // a G3's 5 with the SP's 1, the balance's 1.47 for the pair
                expect("the bullet's damage", 7.35, e.damage);
                e.setDead();
            }
            ItemGunBaseNT.setState(gun, 0, ItemGunBaseNT.GunState.IDLE);
            guns.key(b, MAIN, NtmGuns.PRIMARY, true);
            expect("the trigger held: no second press", 29, guns.loaded(b, MAIN));
            guns.key(b, MAIN, NtmGuns.PRIMARY, false);
            ItemGunBaseNT.setState(gun, 0, ItemGunBaseNT.GunState.IDLE);
            guns.key(b, MAIN, NtmGuns.RELOAD, true);
            expect("the reload key: the state", NtmGuns.RELOADING, guns.state(b, MAIN));
            expect("the reload key: the timer", 50, ItemGunBaseNT.getTimer(gun, 0));
            String said = "nothing";
            try {
                guns.key(b, MAIN, 2, true);
            } catch (IllegalArgumentException e) {
                said = e.getMessage();
            }
            expect("another key", "key 2", said);
        } finally {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) level.setBlockToAir(at.posX + dx, Y - 1, at.posZ + dz);
        }
    }

    // ---- a belt

    private void belt() {
        EntityZombie m = mob(ModItems.gun_m2);
        Body b = holding(m);
        expect("M2: rounds of a belt are not counted", -1, guns.loaded(b, MAIN));
        expect("M2: capacity", 0, guns.capacity(b, MAIN));
        expect("M2: fill", -1, guns.fill(b, MAIN));
        expect("M2: settle", NtmGuns.NO_ROUNDS, guns.settle(b, MAIN, now -> 1));
        traits("M2", b, 0, 1, 2, 1, 10, 0, 0);
        int[] rounds = new int[16];
        int n = guns.rounds(b, MAIN, rounds);
        List<BulletConfig> all = Arrays.stream(rounds, 0, n).mapToObj(RoundNumbers::round).toList();
        expect("M2: takes the DU", true, all.contains(XFactory50.bmg50_du));
        expect("M2: the SP first", true, all.get(0) == XFactory50.bmg50_sp);
        expect("M2: the DU loaded", NtmGuns.LOAD_BELT, guns.loadRound(b, MAIN, RoundNumbers.number(XFactory50.bmg50_du)));
        expect("M2: the belt's type", XFactory50.bmg50_du.id, MagazineBelt.getMagType(m.getHeldItem()));
        expect("M2: locked", 1, ItemGunBaseNT.getValueInt(m.getHeldItem(), "gunfeel_ammolock"));
        expect("M2: heats", OverheatBase.Gun.M2.ordinal(), guns.heatGun(b, MAIN));
        expect("M2: a cold barrel", 0, guns.heat(b, MAIN, level.getTotalWorldTime()));
    }

    // ---- shells loaded one by one, lasers, two barrels, two guns

    private void others() {
        Body b = holding(mob(ModItems.gun_maresleg));
        // reload(22, 10, 13, 0) for 6 shells: 20 + 22 + 5 x 10 + 13
        expect("Mare's Leg: reach", 105, guns.reach(b, MAIN));
        guns.loadRound(b, MAIN, RoundNumbers.number(com.hbm.items.weapon.sedna.factory.XFactory12ga.g12));
        float[] shot = new float[NtmGuns.B_COUNT];
        guns.bullet(b, MAIN, shot);
        expect("Mare's Leg: the buckshot", new double[] {10, 0.035, 8, 0.125, 0}, shot);
        traits("Mare's Leg", b, 6, 0, 20, 1, 10, 0, 1);
        // reload(16, 16, 16, 0) for 4 grenades: 24 + 16 + 3 x 16 + 16
        expect("Congo Lake: reach", 104, guns.reach(holding(mob(ModItems.gun_congolake)), MAIN));
        traits("Laser Pistol", holding(mob(ModItems.gun_laser_pistol)), 30, 0, 5, 1, 10, 1, 1);
        expect("AM-180: heats", OverheatBase.Gun.AM180.ordinal(), guns.heatGun(holding(mob(ModItems.gun_am180)), MAIN));
        expect("two Mare's Legs: the longest delay", 20, guns.maxDelay(holding(mob(ModItems.gun_maresleg_akimbo)), MAIN));
        float[] t = new float[NtmGuns.T_COUNT];
        Body shredder = holding(mob(ModItems.gun_autoshotgun_shredder));
        int[] shells = new int[16];
        int kinds = guns.rounds(shredder, MAIN, shells);
        for (int i = 0; i < kinds; i++) {
            guns.loadRound(shredder, MAIN, shells[i]);
            guns.fireTraits(shredder, MAIN, t);
            expect("Shredder: its beam is a laser, round " + i, 1, t[NtmGuns.T_LASER]);
        }
        expect("Shredder: rounds, 26.2's 6 and the anthrax", 7, kinds);
        // lightning is a beam, not a laser
        guns.fireTraits(holding(mob(ModItems.gun_tesla_cannon)), MAIN, t);
        expect("Tesla Cannon: no laser", 0, t[NtmGuns.T_LASER]);
        // every gun of NTM's answers all of it
        int seen = 0;
        for (Object item : Item.itemRegistry) {
            if (!(item instanceof ItemGunBaseNT gun)) continue;
            seen++;
            Body h = holding(mob(gun));
            try {
                guns.loaded(h, MAIN);
                guns.capacity(h, MAIN);
                guns.state(h, MAIN);
                guns.bullet(h, MAIN, shot);
                guns.receiver(h, MAIN, ALL, new float[NtmGuns.R_COUNT]);
                guns.muzzle(h, MAIN, false, new double[3]);
                guns.fireTraits(h, MAIN, t);
                guns.rounds(h, MAIN, new int[4]);
                guns.fill(h, MAIN);
                guns.reach(h, MAIN);
                guns.maxDelay(h, MAIN);
            } catch (RuntimeException e) {
                wrong.add(gun.getUnlocalizedName() + " threw " + e);
                LOG.error(gun.getUnlocalizedName(), e);
            }
        }
        expect("NTM's guns asked, 60 and more", true, seen >= 60);
    }

    // ---- the table

    private void table() throws java.io.IOException {
        List<String> lines = GunDump.lines();
        for (String line : TABLE) expect("26.2's line of " + line.substring(0, line.indexOf(" ", line.indexOf("ammo"))), true, lines.contains(line.replace(' ', '\t')));
        GunDump.write(java.nio.file.Path.of("guns.tsv"));
    }

    // ---- /gunfeel (the client's; its words and settings are the same anywhere)

    private static final class Said implements ICommandSender {
        final List<String> lines = new ArrayList<>();

        @Override public String getCommandSenderName() { return "check"; }
        @Override public IChatComponent func_145748_c_() { return new net.minecraft.util.ChatComponentText("check"); }
        @Override public void addChatMessage(IChatComponent c) { lines.add(c.getUnformattedText()); }
        @Override public boolean canCommandSenderUseCommand(int level, String command) { return false; }
        @Override public ChunkCoordinates getPlayerCoordinates() { return new ChunkCoordinates(); }
        @Override public World getEntityWorld() { return null; }
    }

    private void command() throws java.io.IOException {
        java.nio.file.Path file = java.nio.file.Path.of("config", "ntm-gunfeel.properties");
        byte[] before = java.nio.file.Files.exists(file) ? java.nio.file.Files.readAllBytes(file) : null;
        float volume = Config.hitVolume;
        String gait = Config.botRunGait;
        try {
            GripCommand c = new GripCommand();
            Said to = new Said();
            expect("/gunfeel: anyone's", true, c.canCommandSenderUseCommand(to));
            c.processCommand(to, new String[] {"hitvolume", "2.5"});
            expect("/gunfeel hitvolume 2.5", "Громкость попаданий: 2.5 (звук накладывается 3 раза)", to.lines.get(0));
            expect("the volume", 2.5, Config.hitVolume);
            c.processCommand(to, new String[] {"botrungait", "STRIDE"});
            expect("the gait", "stride", Config.botRunGait);
            c.processCommand(to, new String[] {"botrungait", "hop"});
            expect("no such gait", "Нет такого режима: hop (vanilla, tempo, stride)", to.lines.get(2));
            c.processCommand(to, new String[] {"quality", "low"});
            java.util.Properties p = new java.util.Properties();
            try (java.io.Reader r = java.nio.file.Files.newBufferedReader(file)) {
                p.load(r);
            }
            expect("the file", "2.5 stride low", p.getProperty("hitVolume") + " " + p.getProperty("botRunGait") + " " + p.getProperty("quality"));
            String no = "taken";
            try {
                c.processCommand(to, new String[] {"hitvolume", "5"});
            } catch (net.minecraft.command.CommandException e) {
                no = e.getMessage();
            }
            expect("/gunfeel hitvolume 5", "commands.generic.double.tooBig", no);
            boolean usage = false;
            try {
                c.processCommand(to, new String[0]);
            } catch (WrongUsageException e) {
                usage = true;
            }
            expect("/gunfeel alone: its usage", true, usage);
            expect("/gunfeel q<tab>", List.of("quality"), c.addTabCompletionOptions(to, new String[] {"q"}));
            expect("/gunfeel quality <tab>", List.of("high", "low", "medium", "realism"), c.addTabCompletionOptions(to, new String[] {"quality", ""}));
        } finally {
            Config.hitVolume = volume;
            Config.botRunGait = gait;
            if (before == null) java.nio.file.Files.deleteIfExists(file);
            else java.nio.file.Files.write(file, before);
        }
    }
}
