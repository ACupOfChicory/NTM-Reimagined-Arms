package acup.gunfeel;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.UUID;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blockentity.turret.TurretFritzBlockEntity;
import com.hbm.entity.ModEntities;
import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.entity.mob.FBIEntity;
import com.hbm.entity.mob.TaintCrabEntity;
import com.hbm.entity.projectile.ArtilleryRocketEntity;
import com.hbm.entity.projectile.ArtilleryShellEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.extprop.LivingHazards;
import com.hbm.handler.KeybindType;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.items.weapon.sedna.factory.XFactoryAccelerator;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;
import com.hbm.items.weapon.sedna.factory.XFactoryTurret;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineLiquidEngine;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.hbm.lib.ModifiedDamageSource;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * NTM's turrets and the fires a flamethrower leaves, on a player, against the balance's tables (turrets.tsv,
 * flamer-puddles.tsv, and last-hits.tsv: guns whose shots add up to exactly a player's or a mob's health; the core
 * tests' fixtures): ./gradlew runCheckScheme -PnoAssets. The game's own work from end to
 * end: a turret's block entity ticks and fires NTM's bullets, a flamethrower's shot lights the puddle; the settings
 * are the players' (no balance keys). Read is only the player's health, tick by tick: what a hit took, what a second in
 * a fire took, how long until dead.
 *
 * <p>Where it helps the game: a turret is handed its target (NTM's search passes NeoForge's fake players over), its
 * power and rounds do not end, a puddle is kept burning, balefire's radiation is taken off but where a case says so,
 * and it never rains but where a case asks for it (rain puts out all but balefire, as in NTM).
 *
 * <p>-PschemeMobs: only the turrets on mobs and guns on NTM's agent, each case's hits as a number and nothing to hold it
 * against. A turret's hit on a mob is to be NTM's: the same run with every system of the mod off (compat.Compat) gives
 * NTM's own number, and the two results are compared line by line.
 *
 * <p>-PschemePose: likewise the turrets on a mob whose body the server knows, as when a player looks at it: standing; and
 * all of it a head, all of it a leg, so that whatever hits it hits that part. NTM knows no parts, and a turret's hit on a mob
 * is NTM's: one number for all of them.
 *
 * <p>-PschemeLeft: likewise what else the balance leaves to NTM, on mobs and players: a mob's shot of no pair of the table
 * and a blow that pierces.
 *
 * <p>Uses nothing of the mod's own code, and what differs from one Minecraft to another is in {@link Game}: another
 * version's check is this file with its own Game.
 */
public final class SchemeCheck {
    public static final String PROPERTY = "ntmgunfeel.checkScheme";
    private static final BlockPos O = new BlockPos(0, 120, 0);
    private static final String SETTINGS = "ntm-gunfeel-server.properties";

    private SchemeCheck() {
    }

    private static final List<Case> CASES = new ArrayList<>();
    private static final List<String> LINES = new ArrayList<>();
    private static ServerLevel level;
    private static FakePlayer target, shooter;
    private static boolean ok = true;
    private static int now;
    private static float health;
    // the player's age after its last tick here; whether it is to be raining
    private static int age;
    private static boolean rain;

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY), tables = System.getProperty(PROPERTY + ".tables");
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            level = started.getServer().overworld();
            started.getServer().tickRateManager().requestGameToSprint(1_000_000_000);
            // a world's first rain is at a random tick of its first 180 000, the check lasts some 60 000
            weather("clear");
            for (int x = -12; x <= 12; x++) for (int z = -12; z <= 28; z++) level.setBlockAndUpdate(O.offset(x, -1, z), Blocks.BEDROCK.defaultBlockState());
            // the stage ticks by itself: a player's own ticket goes with the last case's player, and until the new one's is
            // through a turret's bullets hang where they were shot, to hit all at once then
            for (int x = -1; x <= 0; x++) for (int z = -1; z <= 1; z++) level.setChunkForced(x, z, true);
            try {
                // a run that stopped halfway may have left NTM's
                balance("arms");
                plan(Path.of(tables));
            } catch (Exception e) {
                crashed(file, e);
            }
            int[] at = {0}, drying = {0}, loading = {0};
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                try {
                    if (at[0] == CASES.size()) {
                        LINES.add(ok ? "ALL OK" : "SOME FAILED");
                        finish(file, ok ? 0 : 1);
                    }
                    if (at[0] == 0 && !ticks()) {
                        // (by the clock: the chunks load beside the ticks, which the sprint hurries)
                        if (++loading[0] > 1000) throw new IllegalStateException("the stage does not tick");
                        Thread.sleep(10);
                        return;
                    }
                    // a rainy case's rain passes before the next
                    if (!rain && level.isRaining()) {
                        if (++drying[0] > 400) throw new IllegalStateException("it rains and does not stop");
                        return;
                    }
                    drying[0] = 0;
                    // one that fails to run takes none of the others with it
                    try {
                        now = at[0];
                        if (CASES.get(at[0]).tick()) at[0]++;
                    } catch (Exception x) {
                        ok = false;
                        LINES.add("FAIL\tcase " + at[0]++ + ": " + x + " at " + x.getStackTrace()[0]);
                        clear();
                        dry();
                    }
                } catch (Throwable t) {
                    crashed(file, t);
                }
            });
        });
    }

    // whether the game ticks what is on the stage, at both its ends
    private static boolean ticks() {
        return level.isPositionEntityTicking(O.offset(-1, 0, -9)) && level.isPositionEntityTicking(O) && level.isPositionEntityTicking(O.offset(0, 0, 20));
    }

    private static void crashed(String file, Throwable t) {
        LINES.add("FAIL\tcrashed: " + t);
        for (StackTraceElement s : t.getStackTrace()) LINES.add("    at " + s);
        finish(file, 1);
    }

    private static void finish(String file, int code) {
        try {
            Files.createDirectories(Path.of(file).getParent());
            Files.write(Path.of(file), LINES, StandardCharsets.UTF_8);
        } catch (Exception e) {
            code = 1;
        }
        LINES.forEach(System.out::println);
        Runtime.getRuntime().halt(code);
    }

    private static void weather(String kind) {
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "weather " + kind + " 1000000");
    }

    private static void rain() {
        rain = true;
        weather("rain");
    }

    private static void dry() {
        if (rain) weather("clear");
        rain = false;
    }

    // the server's own file of settings; it is looked at once a second of the clock, which the sprint outruns
    private static void balance(String to) throws Exception {
        Files.writeString(FMLPaths.CONFIGDIR.get().resolve(SETTINGS), "balance = " + to + "\n");
        Thread.sleep(1500);
    }

    private static String f(double v) {
        return Double.isNaN(v) ? "-" : String.format(Locale.ROOT, "%.4f", v);
    }

    /** a line of the result: the game's numbers beside the table's (NaN: it has none), off by at most the share {@code hp} and the seconds {@code s} */
    private static void row(String what, double gameHp, double tableHp, double hp, double gameS, double tableS, double s, String note) {
        boolean good = (Double.isNaN(tableHp) || Math.abs(gameHp - tableHp) <= hp * tableHp + 1e-6) && (Double.isNaN(tableS) || Math.abs(gameS - tableS) <= s);
        ok &= good;
        LINES.add((good ? "OK" : "FAIL") + "\t" + what + "\tHP " + f(gameHp) + "\ttable " + f(tableHp) + "\ts " + f(gameS) + "\ttable " + f(tableS) + "\t" + note);
    }

    // ---------------------------------------------------------------- the cases

    private static void plan(Path tables) throws Exception {
        if (Boolean.getBoolean(PROPERTY + ".mobs")) {
            mobs();
            return;
        }
        if (Boolean.getBoolean(PROPERTY + ".pose")) {
            posed();
            return;
        }
        if (Boolean.getBoolean(PROPERTY + ".left")) {
            left();
            return;
        }
        LINES.add("# what\tHP a hit (a turret) or a second (a fire): the game, the table\tseconds until dead: the game, the table");
        List<String[]> turrets = table(tables.resolve("turrets.tsv")), fires = table(tables.resolve("flamer-puddles.tsv"));
        for (String set : new String[] {"none", "hev"}) {
            turret(turrets, "Sentry", "sentry", "9 мм SP", XFactory9mm.p9_sp, set, 4, 1);
            turret(turrets, "Sentry", "sentry", "9 мм AP", XFactory9mm.p9_ap, set, 4, 1);
            turret(turrets, "Friendly", "friendly", "5,56 AP", XFactory556mm.r556_ap, set, 5, 1);
            turret(turrets, "Chekhov", "chekhov", ".50 SP", XFactory50.bmg50_sp, set, 5, 1);
            turret(turrets, "Chekhov", "chekhov", ".50 AP", XFactory50.bmg50_ap, set, 5, 1);
            turret(turrets, "Jeremy", "jeremy", "240 мм фугас", XFactoryTurret.shell_normal, set, 18, 1);
            turret(turrets, "Jeremy", "jeremy", "240 мм APFSDS-T", XFactoryTurret.shell_ap, set, 18, 1);
            turret(turrets, "Tauon", "tauon", "уран", XFactoryAccelerator.tau_uranium, set, 5, 1);
            turret(turrets, "Maxwell", "maxwell", "без улучшений", null, set, 7, 1);
            // it hits by chance: the mean of many
            turret(turrets, "Howard", "howard", "20 мм DGK", XFactoryTurret.dgk_normal, set, 6, 20);
            turret(turrets, "Fritz", "fritz", "дизель", null, set, 4, 1);
            turret(turrets, "Fritz", "fritz", "balefire", null, set, 4, 1);
        }
        for (String set : new String[] {"none", "hev"}) {
            for (String fuel : new String[] {"diesel", "napalm", "balefire"}) CASES.add(new Puddle(fires, "flamer", fuel, set, By.PLAYER));
            CASES.add(new Puddle(fires, "flamer", "diesel", set, By.MOB));
            CASES.add(new Puddle(fires, "flamer", "napalm", set, By.BODY));
            for (String fuel : new String[] {"napalm", "balefire"}) CASES.add(new Lump(fires, "flamer", fuel, set, false));
            CASES.add(new Lump(fires, "flamer", "napalm", set, true));
            CASES.add(new Lump(fires, "flamer_daybreaker", "napalm", set, false));
        }
        CASES.add(new Radiation());
        for (boolean wet : new boolean[] {false, true}) for (String fuel : new String[] {"diesel", "balefire"}) CASES.add(new Toggle(fires, fuel, wet));
        for (String balance : new String[] {"arms", "ntm"}) CASES.add(new Drenched(fires, balance));
        List<String[]> kills = table(tables.resolve("last-hits.tsv"));
        for (String[] k : kills.subList(1, kills.size())) CASES.add(new LastHit(k[0].equals("mob"), k[1], k[2], k[3], Integer.parseInt(k[4])));
    }

    private static void seeMobs() {
        LINES.add("# what\tHP a hit (the middle one of them; a fire: of 15 s)\tthe least\tthe most\thits\ttimes it was to be hurt\tthe rounds shot");
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, LivingIncomingDamageEvent.class, e -> {
            if (CASES.get(now) instanceof MobHit c && c.mob == e.getEntity()) c.tries++;
        });
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (!e.getLevel().isClientSide() && e.getEntity() instanceof BulletBaseMK4Entity b && CASES.get(now) instanceof MobHit c) c.flown(b.config);
        });
    }

    private static void posed() {
        seeMobs();
        for (Pose pose : Pose.values()) for (String set : pose == Pose.STANDING ? new String[] {"none", "t51"} : new String[] {"none"}) {
            CASES.add(new MobHit("sentry", "9 mm AP", XFactory9mm.p9_ap, set, 4, pose));
            CASES.add(new MobHit("chekhov", ".50 AP", XFactory50.bmg50_ap, set, 5, pose));
            CASES.add(new MobHit("jeremy", "240 mm HE", XFactoryTurret.shell_normal, set, 18, pose));
            CASES.add(new MobHit("jeremy", "240 mm APFSDS-T", XFactoryTurret.shell_ap, set, 18, pose));
            CASES.add(new MobHit("richard", "HE", XFactoryRocket.rocket_ml[0], set, 14, pose));
            CASES.add(new MobHit("richard", "shaped", XFactoryRocket.rocket_ml[1], set, 14, pose));
            CASES.add(new MobHit("tauon", "uranium", XFactoryAccelerator.tau_uranium, set, 5, pose));
            CASES.add(new MobHit("maxwell", "", null, set, 7, pose));
            CASES.add(new MobHit("howard", "20 mm", XFactoryTurret.dgk_normal, set, 6, pose));
            CASES.add(new MobHit("fritz", "diesel", null, set, 4, pose));
            CASES.add(new MobHit("arty", "a shell", null, set, 13, pose));
            CASES.add(new MobHit("himars", "a rocket", null, set, 13, pose));
        }
    }

    /** what the server knows of a mob's body, in blocks from its feet */
    private enum Pose {
        STANDING(box("head", -.25, 1.5, -.25, .5, .5, .5), box("body", -.25, .75, -.125, .5, .75, .25), box("right_arm", -.5, .75, -.125, .25, .75, .25),
                box("left_arm", .25, .75, -.125, .25, .75, .25), box("right_leg", -.25, 0, -.125, .25, .75, .25), box("left_leg", 0, 0, -.125, .25, .75, .25)),
        HEAD(box("head", -.25, 0, -.25, .5, 2, .5)),
        LEG(box("left_leg", -.25, 0, -.25, .5, 2, .5));

        final List<ModelBox> boxes;

        Pose(ModelBox... boxes) {
            this.boxes = List.of(boxes);
        }

        private static ModelBox box(String part, double x, double y, double z, double wide, double high, double deep) {
            return new ModelBox(part, x, y, z, wide, 0, 0, 0, high, 0, 0, 0, deep);
        }

        String told() {
            return switch (this) {
                case STANDING -> ", its body known";
                case HEAD -> ", all a head";
                case LEG -> ", all a leg";
            };
        }
    }

    private static void mobs() {
        seeMobs();
        // a set's name with a dash: its plate and boots alone; the sets with a pool of ours are on a soldier of our AI's, whom
        // alone of the mobs the pools save
        for (String set : new String[] {"none", "t51-", "t51", "hev", "security", "dns", "fau", "euphemium"}) {
            CASES.add(new MobHit("sentry", "9 mm SP", XFactory9mm.p9_sp, set, 4));
            CASES.add(new MobHit("sentry", "9 mm AP", XFactory9mm.p9_ap, set, 4));
            CASES.add(new MobHit("sentry_damaged", "9 mm FMJ", XFactory9mm.p9_fmj, set, 4));
            CASES.add(new MobHit("friendly", "5.56 AP", XFactory556mm.r556_ap, set, 5));
            CASES.add(new MobHit("chekhov", ".50 SP", XFactory50.bmg50_sp, set, 5));
            CASES.add(new MobHit("chekhov", ".50 AP", XFactory50.bmg50_ap, set, 5));
            CASES.add(new MobHit("jeremy", "240 mm HE", XFactoryTurret.shell_normal, set, 18));
            CASES.add(new MobHit("jeremy", "240 mm explosive", XFactoryTurret.shell_explosive, set, 18));
            CASES.add(new MobHit("jeremy", "240 mm APFSDS-T", XFactoryTurret.shell_ap, set, 18));
            CASES.add(new MobHit("jeremy", "240 mm APFSDS-DU", XFactoryTurret.shell_du, set, 18));
            CASES.add(new MobHit("richard", "HE", XFactoryRocket.rocket_ml[0], set, 14));
            CASES.add(new MobHit("richard", "shaped", XFactoryRocket.rocket_ml[1], set, 14));
            CASES.add(new MobHit("tauon", "uranium", XFactoryAccelerator.tau_uranium, set, 5));
            CASES.add(new MobHit("maxwell", "", null, set, 7));
            CASES.add(new MobHit("howard", "20 mm", XFactoryTurret.dgk_normal, set, 6));
            CASES.add(new MobHit("howard_damaged", "", null, set, 6));
            CASES.add(new MobHit("fritz", "diesel", null, set, 4));
            CASES.add(new MobHit("fritz", "balefire", null, set, 4));
            CASES.add(new MobHit("arty", "a shell", null, set, 13));
            CASES.add(new MobHit("himars", "a rocket", null, set, 13));
        }
        // NTM's agent in its Security: a turret's shot, and a player's, which the balance's own share of armour is in
        CASES.add(new MobHit("jeremy", "240 mm APFSDS-T", XFactoryTurret.shell_ap, "agent", 18));
        CASES.add(new MobHit("sentry", "9 mm AP", XFactory9mm.p9_ap, "agent", 4));
        for (String gun : new String[] {"henry m44_ap", "autoshotgun g12_slug", "stg77 r556_ap"}) CASES.add(new MobHit("a player's", gun, null, "agent", 14));
    }

    private static void left() {
        LINES.add("# what\tHP a hit (the middle one of them)\tthe least\tthe most\thits\ttimes it was to be hurt\tthe rounds shot");
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, LivingIncomingDamageEvent.class, e -> {
            if (CASES.get(now) instanceof LeftHit c && c.victim == e.getEntity()) c.tries++;
        });
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (!e.getLevel().isClientSide() && e.getEntity() instanceof BulletBaseMK4Entity b && CASES.get(now) instanceof LeftHit c) c.rounds.add(StandRound.name(b.config));
        });
        for (Left by : Left.values()) {
            for (String set : new String[] {"none", "t51-", "t51", "hev", "security", "agent"}) CASES.add(new LeftHit(by, set, false));
            for (String set : new String[] {"none", "t51", "hev", "security"}) CASES.add(new LeftHit(by, set, true));
        }
    }

    private static List<String[]> table(Path file) throws Exception {
        List<String[]> rows = new ArrayList<>();
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) rows.add(line.split("\t", -1));
        return rows;
    }

    // a row of the first columns named: the number in the column of that name
    private static double cell(List<String[]> table, String column, String... keys) {
        int at = List.of(table.get(0)).indexOf(column);
        for (String[] row : table) if (List.of(row).subList(0, keys.length).equals(List.of(keys))) return Double.parseDouble(row[at]);
        throw new IllegalStateException("no row " + List.of(keys));
    }

    private static void turret(List<String[]> table, String name, String id, String ammo, BulletConfig config, String set, double dist, int times) {
        CASES.add(new Turret(name + " " + ammo + ", " + set, id, config, set, dist, times, cell(table, "our_hit", name, ammo, set), cell(table, "our_ttk", name, ammo, set)));
    }

    /** One case: a tick at a time after the game's own; true: done. */
    private abstract static class Case {
        int t;

        abstract boolean tick() throws Exception;
    }

    /** A turret on a player until dead, {@code times} over. */
    private static final class Turret extends Case {
        final String what, id, set;
        final BulletConfig ammo;
        final double dist, hitTable, secondsTable;
        final int times;
        TurretBaseNTBlockEntity turret;
        int done, first = -1, hits, lastTick;
        float last;
        double sum, seconds;
        long count;

        Turret(String what, String id, BulletConfig ammo, String set, double dist, int times, double hitTable, double secondsTable) {
            this.what = what;
            this.id = id;
            this.ammo = ammo;
            this.set = set;
            this.dist = dist;
            this.times = times;
            this.hitTable = hitTable;
            this.secondsTable = secondsTable;
        }

        @Override
        boolean tick() throws Exception {
            if (t++ == 0) {
                turret = block(id);
                Vec3 pivot = turret.getTurretPos();
                fresh(set, new Vec3(pivot.x, O.getY(), pivot.z + dist));
                first = -1;
                last = 0;
                hits = 0;
            }
            // the suit on, its attributes with it
            if (t < 10) {
                step();
                health = target.getHealth();
                return false;
            }
            turret.isOn = true;
            turret.setPower(turret.getMaxPower());
            if (ammo != null) turret.setItem(1, ammo.ammoStack().copyWithCount(64));
            if (turret instanceof TurretFritzBlockEntity fritz) {
                fritz.tank.setTankType(Game.fluid(what.contains("balefire") ? "balefire_fuel" : "diesel"));
                fritz.tank.setFill(fritz.tank.getMaxFill());
            }
            if (target.isAlive()) {
                turret.target = target;
                turret.tickServer();
            }
            LivingHazards.setRadiation(target, 0);
            float lost = step();
            if (lost > 0) {
                if (first < 0) first = t;
                else {
                    // the last hit is cut by what health is left: not counted
                    sum += last;
                    count++;
                }
                hits++;
                last = lost;
                lastTick = t;
            }
            if (target.isAlive() && t < 6000) return false;
            seconds += target.isAlive() ? Double.NaN : (lastTick - first) / 20.0;
            clear();
            t = 0;
            if (++done < times) return false;
            // one hit kills: that hit's all there is
            double hp = count == 0 ? last : sum / count;
            // the table's hit of the Fritz is a hand flamer's, with its misses and reloads: only its time is held against it
            boolean fritz = id.equals("fritz");
            double s = seconds / times;
            // spread throws some past
            row(what, hp, fritz ? Double.NaN : hitTable, 0.01, s, secondsTable, Math.max(0.15, secondsTable * (times > 1 ? 0.15 : 0.05)),
                    hits + " hits" + (times > 1 ? ", " + times + " times" : ""));
            return true;
        }
    }

    /** A turret on a mob, or a player's gun: what a hit takes of its health, the health back after each. */
    private static final class MobHit extends Case {
        private final String what, id, ammo, set;
        private final BulletConfig round;
        private final double dist;
        private final List<Float> hits = new ArrayList<>();
        // null: its body is not known, there is no part of it
        private final Pose pose;
        private TurretBaseNTBlockEntity turret;
        private Mob mob;
        private Vec3 at;
        private double burnt;
        private int tries;
        // NTM's names of the rounds shot in it
        private final TreeSet<String> by = new TreeSet<>();
        private String wrong;

        MobHit(String id, String ammo, BulletConfig round, String set, double dist) {
            this(id, ammo, round, set, dist, null);
        }

        MobHit(String id, String ammo, BulletConfig round, String set, double dist, Pose pose) {
            this.what = id + " " + ammo + " on a mob, " + set + (pose == null ? "" : pose.told());
            this.pose = pose;
            this.id = id;
            this.ammo = ammo;
            this.round = round;
            this.set = set;
            this.dist = dist;
        }

        /** what it deals is by chance: hits enough for the least and the most of them to come */
        private boolean chance() {
            return id.startsWith("howard") || id.equals("tauon");
        }

        // A round is shot. Not told by the hit: a turret is no shooter, and NTM's source of its hit names no round.
        private void flown(BulletConfig c) {
            by.add(StandRound.name(c));
            if (round != null && c != round) wrong = "shot " + StandRound.name(c) + ", not " + StandRound.name(round);
        }

        /** the Tauon and the Howard shoot no round, they hurt their target themselves by the one loaded */
        private boolean straight() {
            return id.equals("tauon") || id.equals("howard");
        }

        private boolean shells() {
            return id.equals("arty") || id.equals("himars");
        }

        private boolean pooled() {
            return set.equals("dns") || set.equals("fau") || set.equals("euphemium");
        }

        /** the mod's soldier of a mob, where the mod's AI is on (NTM's own numbers are of the same mob, plain) */
        private static void soldier(Mob mob) {
            try {
                Class<?> feature = Class.forName("acup.gunfeel.compat.Feature"), profile = Class.forName("acup.gunfeel.ai.AiProfile");
                if (!(boolean) feature.getMethod("on").invoke(feature.getField("MOB_AI").get(null))) return;
                Class.forName("acup.gunfeel.ai.AiBots").getMethod("attach", Mob.class, profile).invoke(null, mob, profile.getField("SOLDIER").get(null));
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        boolean tick() throws Exception {
            if (t++ == 0) {
                // (the player whom step() keeps is out of the way)
                fresh("none", new Vec3(8.5, O.getY(), -8.5));
                turret = shells() || id.contains("player") ? null : block(id);
                at = new Vec3(turret == null ? 0.5 : turret.getTurretPos().x, O.getY(), (turret == null ? 0.5 : turret.getTurretPos().z) + dist);
                if (set.equals("agent")) {
                    mob = new FBIEntity(ModEntities.FBI.get(), level);
                    mob.setNoAi(true);
                    Game.move(mob, at.x, at.y, at.z, 180, 0);
                    level.addFreshEntity(mob);
                    dress(mob, "security");
                } else {
                    mob = husk(at);
                    dress(mob, set.replace("-", ""));
                    if (set.endsWith("-")) for (EquipmentSlot off : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.LEGS}) mob.setItemSlot(off, ItemStack.EMPTY);
                }
                if (pooled()) soldier(mob);
                mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            }
            float lost = t < 20 ? 0 : mob.getMaxHealth() - mob.getHealth();
            if (!mob.isAlive()) throw new IllegalStateException(what + ": dead");
            if (wrong != null) throw new IllegalStateException(what + ": " + wrong);
            mob.setHealth(mob.getMaxHealth());
            mob.setDeltaMovement(Vec3.ZERO);
            // it shoots faster than a mob is hurt again: of a hit in between only what it has over the last one is dealt
            if (id.equals("tauon")) mob.invulnerableTime = 0;
            Game.move(mob, at.x, at.y, at.z, 180, 0);
            step();
            target.setHealth(health = target.getMaxHealth());
            // the suit on, its attributes with it
            if (t < 20) return false;
            if (lost > 1e-4F) hits.add(lost);
            burnt += lost;
            if (pose != null) {
                mob.setYBodyRot(180);
                ModelHits.put(level, mob, 180, pose.boxes);
                if (ModelHits.enabled() && !ModelHits.hasPose(mob)) throw new IllegalStateException(what + ": the pose is not taken");
            }
            boolean fire = id.equals("fritz");
            // (a set may stop a round whole, or the pool did)
            if (fire ? t < 320 : hits.size() < (chance() ? 200 : 9) && !(hits.isEmpty() && tries >= 150) && t < 6000) {
                fire();
                return false;
            }
            if (hits.size() < 3 && tries < 9) throw new IllegalStateException(what + ": " + hits.size() + " hits of " + tries);
            if (round != null && by.isEmpty()) throw new IllegalStateException(what + ": no round seen");
            if (hits.isEmpty()) hits.add(0F);
            List<Float> sorted = new ArrayList<>(hits);
            sorted.sort(null);
            LINES.add("MOB\t" + what + "\t" + f(fire ? burnt : sorted.get(sorted.size() / 2)) + "\t" + f(sorted.get(0)) + "\t" + f(sorted.get(sorted.size() - 1)) + "\t" + hits.size() + "\t" + tries + "\t" + (by.isEmpty() ? "-" : String.join(", ", by)));
            clear();
            return true;
        }

        private void fire() {
            if (shells()) {
                // from above, three blocks off: the turret's barrel and its way are not what is looked at
                if (t % 60 != 0) return;
                Vec3 over = at.add(0, 24, 3);
                if (id.equals("arty")) {
                    ArtilleryShellEntity shell = new ArtilleryShellEntity(ModEntities.ARTILLERY_SHELL.get(), level);
                    Game.move(shell, over.x, over.y, over.z, 0, 0);
                    shell.setThrowableHeading(0, -1, 0, 2F, 0F);
                    shell.setTarget(over.x, at.y, over.z);
                    shell.setType(0);
                    level.addFreshEntity(shell);
                } else {
                    ArtilleryRocketEntity rocket = new ArtilleryRocketEntity(ModEntities.HIMARS.get(), level);
                    // aslant: NTM's steering has no course for one that flies straight down
                    Game.move(rocket, over.x + 2, over.y, over.z + 2, 0, 0);
                    rocket.setThrowableHeading(-2, at.y - over.y, -2, 2F, 0F);
                    rocket.setTarget(over.x, at.y, over.z);
                    rocket.setType(0);
                    level.addFreshEntity(rocket);
                }
                return;
            }
            if (turret == null) {
                String[] gun = ammo.split(" ");
                if (t % 12 == 0) pull(shooter, gun[0], null, gun[1], mob.getBoundingBox().getCenter());
                return;
            }
            turret.isOn = true;
            turret.targetMobs = true;
            turret.setPower(turret.getMaxPower());
            if (round != null) turret.setItem(1, round.ammoStack().copyWithCount(64));
            if (turret instanceof TurretFritzBlockEntity fritz) {
                fritz.tank.setTankType(Game.fluid(ammo.equals("balefire") ? "balefire_fuel" : "diesel"));
                fritz.tank.setFill(fritz.tank.getMaxFill());
            }
            if (straight()) {
                BulletConfig loaded = turret.getFirstConfigLoaded();
                if (loaded != round) wrong = "loaded with " + StandRound.name(loaded);
                by.add("loaded " + StandRound.name(loaded));
            }
            turret.target = mob;
            // its damage is any number of a stretch on NTM 1.1.0, the least and the most never the same twice: the n-th hit has
            // the n-th seed, then a run of the mod and one of plain NTM are dealt the same (the seeds far apart, near ones roll alike)
            if (id.equals("tauon")) level.getRandom().setSeed((tries + 1) * 0x9E3779B97F4A7C15L);
            turret.tickServer();
        }
    }

    /** What the balance leaves to NTM (the Liberator: a gun of no line in its table); the last is the player's gun with the same round, which it does not (NTM's number is for reference). */
    private enum Left {
        CRAB("a taint crab's r762_fmj"), MOB_GUN("a mob's liberator g12_slug"), BLOW("a power armour's blow"), DRILL("the drill's hit"), PLAYER_GUN("a player's liberator g12_slug");

        final String what;

        Left(String what) {
            this.what = what;
        }
    }

    /** One of those on a mob or a player: what a hit takes of the health, the health back after each. */
    private static final class LeftHit extends Case {
        private final Left by;
        private final String what, set;
        private final boolean player;
        private final List<Float> hits = new ArrayList<>();
        private LivingEntity victim;
        private Mob from;
        private Vec3 at;
        private int tries;
        private final TreeSet<String> rounds = new TreeSet<>();

        LeftHit(Left by, String set, boolean player) {
            this.by = by;
            this.set = set;
            this.player = player;
            what = by.what + " on a " + (player ? "player, " : "mob, ") + set;
        }

        @Override
        boolean tick() {
            if (t++ == 0) {
                // past the ten blocks of the crab's own arcs; the drill reaches five
                at = new Vec3(0.5, O.getY(), by == Left.CRAB ? 14.5 : by == Left.DRILL ? 3.5 : 6.5);
                fresh(player ? set : "none", player ? at : new Vec3(8.5, O.getY(), -8.5));
                if (player) victim = target;
                else {
                    Mob mob = set.equals("agent") ? new FBIEntity(ModEntities.FBI.get(), level) : husk(at);
                    if (set.equals("agent")) {
                        mob.setNoAi(true);
                        Game.move(mob, at.x, at.y, at.z, 180, 0);
                        level.addFreshEntity(mob);
                    }
                    dress(mob, set.equals("agent") ? "security" : set.replace("-", ""));
                    if (set.endsWith("-")) for (EquipmentSlot off : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.LEGS}) mob.setItemSlot(off, ItemStack.EMPTY);
                    victim = mob;
                }
                victim.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                Vec3 stand = new Vec3(0.5, O.getY(), 2.5);
                if (by == Left.MOB_GUN) from = husk(stand);
                if (by == Left.CRAB) {
                    from = new TaintCrabEntity(ModEntities.TAINT_CRAB.get(), level);
                    from.setNoAi(true);
                    Game.move(from, stand.x, stand.y, stand.z, 0, 0);
                    level.addFreshEntity(from);
                }
            }
            step();
            if (!victim.isAlive()) throw new IllegalStateException(what + ": dead");
            float lost = t < 20 ? 0 : victim.getMaxHealth() - victim.getHealth();
            victim.setHealth(victim.getMaxHealth());
            victim.invulnerableTime = 0;
            if (!player) {
                victim.setDeltaMovement(Vec3.ZERO);
                Game.move(victim, at.x, at.y, at.z, 180, 0);
            }
            health = target.getHealth();
            // the suit on, its attributes with it
            if (t < 20) return false;
            if (lost > 1e-4F) hits.add(lost);
            if (hits.size() < 9 && !(hits.isEmpty() && tries >= 60) && t < 3000) {
                if (t % 12 == 0) hit(victim.getBoundingBox().getCenter());
                return false;
            }
            if (hits.size() < 3 && tries < 9) throw new IllegalStateException(what + ": " + hits.size() + " hits of " + tries);
            if (hits.isEmpty()) hits.add(0F);
            hits.sort(null);
            LINES.add("MOB\t" + what + "\t" + f(hits.get(hits.size() / 2)) + "\t" + f(hits.get(0)) + "\t" + f(hits.get(hits.size() - 1)) + "\t" + hits.size() + "\t" + tries + "\t" + (rounds.isEmpty() ? "-" : String.join(", ", rounds)));
            clear();
            return true;
        }

        private void hit(Vec3 center) {
            switch (by) {
                case CRAB -> {
                    Vec3 d = center.subtract(from.getEyePosition());
                    float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
                    Game.move(from, from.getX(), from.getY(), from.getZ(), yaw, pitch);
                    ((TaintCrabEntity) from).performRangedAttack(victim, 1F);
                }
                case MOB_GUN -> pull(from, "liberator", XFactory12ga.g12_slug, "", center);
                case PLAYER_GUN -> pull(shooter, "liberator", XFactory12ga.g12_slug, "", center);
                case DRILL -> pull(shooter, "drill", null, "", center);
                // as ArmorPAMeleeBase strikes with the heavy hand
                case BLOW -> victim.hurtServer(level, ModifiedDamageSource.of(shooter.damageSources().playerAttack(shooter), true, 0, 15F, 0.25F), 35F);
            }
        }
    }

    private enum By { PLAYER, MOB, BODY }

    /** A player stands in a flamethrower's puddle until dead. */
    private static class Puddle extends Case {
        final String what, gun, fuel, set;
        final By by;
        final double rate, seconds;
        FireLingeringEntity fire;
        Mob mob;
        int in, lastTick, shots;
        double sum, whole;
        String note = "";

        Puddle(List<String[]> table, String gun, String fuel, String set, By by) {
            this.what = switch (by) {
                case PLAYER -> "puddle of ";
                case MOB -> "puddle of a mob's ";
                case BODY -> "dead body's puddle, ";
            } + gun + " " + fuel + ", " + set;
            this.gun = gun;
            this.fuel = fuel;
            this.set = set;
            this.by = by;
            rate = cell(table, "our_hps", gun, "flame_" + fuel, set);
            seconds = cell(table, "our_s", gun, "flame_" + fuel, set);
        }

        // the player stands in the fire from here on
        boolean lit() {
            Vec3 at = new Vec3(0.5, O.getY(), 6.5);
            if (t++ == 0) {
                fresh(set, new Vec3(8.5, O.getY(), -8.5));
                if (by != By.PLAYER) mob = husk(by == By.MOB ? new Vec3(0.5, O.getY(), 2.5) : at);
            }
            if (fire == null) {
                if (t > 400) throw new IllegalStateException(what + ": no fire");
                if (by == By.BODY) {
                    // the stream kills it; the fires its shots lit on the ground till then are taken away, and the
                    // body's is the one where it stood
                    if (mob.isAlive()) {
                        fires().forEach(Entity::discard);
                        shot(shooter, gun, fuel, mob.getBoundingBox().getCenter());
                        shots++;
                    } else {
                        for (FireLingeringEntity x : fires()) if (Math.abs(x.getX() - at.x) < 1e-3 && Math.abs(x.getZ() - at.z) < 1e-3) fire = x;
                        if (fire == null) throw new IllegalStateException(what + ": dead of " + shots + " shots and no fire where it stood, " + fires().size() + " about");
                        note = "dead of " + shots + " shots, on tick " + t;
                    }
                } else {
                    shot(by == By.MOB ? mob : shooter, gun, fuel, at);
                    for (FireLingeringEntity x : fires()) if (x.position().distanceTo(at) < 1.5) fire = x;
                }
                if (fire != null) {
                    if (mob != null) mob.discard();
                    for (FireLingeringEntity x : fires()) if (x != fire) x.discard();
                    level.getEntitiesOfClass(BulletBaseMK4Entity.class, new AABB(O).inflate(64)).forEach(Entity::discard);
                    in = t + 5;
                }
            } else if (t == in) pin = fire.position();
            if (fire != null) fire.tickCount = 1;
            return fire != null && t > in;
        }

        @Override
        boolean tick() throws Exception {
            boolean burns = lit();
            LivingHazards.setRadiation(target, 0);
            float hp = step();
            if (!burns) {
                health = target.getHealth();
                return false;
            }
            sum += hp;
            // the hurt that kills is cut by what health is left: not counted, nor its ticks
            if (hp > 0 && target.isAlive()) {
                whole = sum;
                lastTick = t;
            }
            if (target.isAlive() && t - in < 6000) return false;
            row(what, whole / ((lastTick - in) / 20.0), rate, 0.03, (t - in) / 20.0, seconds, 0.6, note);
            clear();
            return true;
        }
    }

    /** Balefire's radiation as it is, in the puddle of a player with no suit: what the table leaves out. */
    private static final class Radiation extends Case {
        private int in;
        private FireLingeringEntity fire;

        @Override
        boolean tick() {
            Vec3 at = new Vec3(0.5, O.getY(), 6.5);
            if (t++ == 0) fresh("none", new Vec3(8.5, O.getY(), -8.5));
            if (fire == null) {
                shot(shooter, "flamer", "balefire", at);
                for (FireLingeringEntity x : fires()) if (x.position().distanceTo(at) < 1.5) fire = x;
                if (fire != null) in = t + 5;
            } else if (t == in) pin = fire.position();
            if (fire != null) fire.tickCount = 1;
            step();
            if (fire == null || target.isAlive() && t - in < 6000) return false;
            LINES.add("#\tpuddle of flamer balefire, none, radiation left on: dead in " + f((t - in) / 20.0) + " s with " + f(StandHurts.radiation(target)) + " RAD");
            clear();
            return true;
        }
    }

    /** One shot's fuel on a player's body (or passed on with the blow of a burning mob, the Daybreaker's: at the feet too): a second of its burning. */
    private static final class Lump extends Case {
        final String what, gun, fuel, set;
        final boolean blow;
        final double rate;
        Mob mob;
        int hit = -1;
        double sum;

        Lump(List<String[]> table, String gun, String fuel, String set, boolean blow) {
            what = (blow ? "a burning mob's blow, " : "one hit of ") + gun + " " + fuel + ", " + set;
            this.gun = gun;
            this.fuel = fuel;
            this.set = set;
            this.blow = blow;
            rate = cell(table, "our_hps", gun, "flame_" + fuel, set);
        }

        @Override
        boolean tick() {
            Vec3 at = new Vec3(0.5, O.getY(), 4.5);
            if (t++ == 0) {
                fresh(set, blow ? new Vec3(8.5, O.getY(), 4.5) : at);
                if (blow) mob = husk(at);
            }
            if (t < 10) {
                step();
                return false;
            }
            if (hit < 0) {
                if (t > 200) throw new IllegalStateException(what + ": no hit");
                LivingEntity on = blow ? mob : target;
                if (t % 5 == 0) shot(shooter, gun, fuel, on.getBoundingBox().getCenter());
                var props = NtmApi.hazards(on);
                if (props.fire > 0 || props.balefire > 0) {
                    level.getEntitiesOfClass(BulletBaseMK4Entity.class, new AABB(O).inflate(64)).forEach(Entity::discard);
                    if (blow) {
                        Vec3 p = target.position();
                        Game.move(mob, p.x - 1, p.y, p.z, -90, 0);
                        Game.strike(level, mob, target);
                        mob.discard();
                        fires().forEach(Entity::discard);
                    }
                    hit = t;
                }
            }
            LivingHazards.setRadiation(target, 0);
            float hp = step();
            if (hit < 0) return false;
            // two seconds for the shot's own burning to give way, then six
            if (t - hit == 40) target.setHealth(health = target.getMaxHealth());
            if (t - hit > 40) sum += hp;
            if (t - hit < 160) return false;
            row(what, sum / 6, rate, 0.03, Double.NaN, Double.NaN, 0, target.isAlive() ? "" : "dead");
            clear();
            return true;
        }
    }

    /** A player burns in a puddle, in the rain or not, as the balance is turned to NTM's and back. */
    private static final class Toggle extends Puddle {
        private final double[] took = new double[3];
        private final boolean wet;
        private int part;

        Toggle(List<String[]> table, String fuel, boolean wet) {
            super(table, "flamer", fuel, "none", By.PLAYER);
            this.wet = wet;
        }

        @Override
        boolean tick() throws Exception {
            boolean burns = lit();
            LivingHazards.setRadiation(target, 0);
            float hp = step();
            // NTM's balefire would kill it before the end
            target.setHealth(health = target.getMaxHealth());
            if (!burns) return false;
            if (wet && !rain) rain();
            if (wet && !target.isInWaterOrRain()) {
                in = t;
                return false;
            }
            // three seconds of each part for the last to be over, then eight
            int at = t - in - part * 220;
            if (at > 60) took[part] += hp;
            if (at < 220) return false;
            if (++part < 3) {
                balance(part == 1 ? "ntm" : "arms");
                return false;
            }
            boolean bale = fuel.equals("balefire"), out = wet && !bale;
            String where = what + (wet ? ", in the rain" : "");
            row(where + ", balance = arms", took[0] / 8, out ? 0 : rate, 0.01, Double.NaN, Double.NaN, 0, "8 s");
            row("the same turned to balance = ntm", took[1] / 8, out ? 0 : bale ? 5 : 1, 0.01, Double.NaN, Double.NaN, 0,
                    "8 s; NTM's fire: 2 HP every 40 ticks, balefire: 5 HP every 20");
            row("the same turned back to balance = arms", took[2] / 8, out ? 0 : rate, 0.01, Double.NaN, Double.NaN, 0, "8 s");
            clear();
            dry();
            return true;
        }
    }

    /** A player burns of one hit, and the rain starts before it has burnt out. */
    private static final class Drenched extends Case {
        private final double rate;
        private final String balance;
        private int hit = -1, wet = -1;
        private double dry, sum;

        Drenched(List<String[]> table, String balance) {
            this.balance = balance;
            // NTM's: 2 HP every 40 ticks
            rate = balance.equals("ntm") ? 1 : cell(table, "our_hps", "flamer", "flame_napalm", "none");
        }

        @Override
        boolean tick() throws Exception {
            if (t++ == 0) {
                balance(balance);
                fresh("none", new Vec3(0.5, O.getY(), 4.5));
            }
            if (t >= 10 && hit < 0) {
                if (t > 200) throw new IllegalStateException("no hit");
                if (t % 5 == 0) shot(shooter, "flamer", "napalm", target.getBoundingBox().getCenter());
                if (NtmApi.hazards(target).fire > 0) {
                    level.getEntitiesOfClass(BulletBaseMK4Entity.class, new AABB(O).inflate(64)).forEach(Entity::discard);
                    hit = t;
                }
            }
            float hp = step();
            target.setHealth(health = target.getMaxHealth());
            if (hit < 0) return false;
            // the lump burns ten seconds: two for the shot's own burning, four dry, and what is left in the rain
            if (t > hit + 40 && t <= hit + 120) dry += hp;
            if (t == hit + 120) rain();
            if (t > hit + 120 && wet < 0 && target.isInWaterOrRain()) wet = t;
            // (what had been burning is dealt on the first tick of the rain)
            if (wet > 0 && t > wet + 1 && t <= hit + 195) sum += hp;
            if (t < hit + 195) return false;
            if (wet < 0) throw new IllegalStateException("no rain");
            row("one hit of flamer napalm, none, balance = " + balance, dry / 4, rate, 0.01, Double.NaN, Double.NaN, 0, "4 s, dry");
            row("the same as it rains", sum / ((t - wet - 1) / 20.0), 0, 0, Double.NaN, Double.NaN, 0, (t - wet - 1) + " ticks of rain, the lump had them left to burn");
            if (balance.equals("ntm")) balance("arms");
            clear();
            dry();
            return true;
        }
    }

    /** A gun shoots a player or a mob in the body until dead: with the table's last shot, not one before it nor one after. */
    private static final class LastHit extends Case {
        private final boolean mob;
        private final String what, gun, ammo, set;
        private final int want, pace;
        private Mob husk;
        private float had;
        private int shots, missed, elsewhere;
        private double hit, before, took;
        /** FAU's pool has been hit: until then the game knows none */
        private boolean opened;

        LastHit(boolean mob, String gun, String ammo, String set, int want) {
            this.mob = mob;
            this.gun = gun;
            this.ammo = ammo;
            this.set = set;
            this.want = want;
            // a rocket is long on its way
            pace = gunHits() ? 12 : 60;
            what = gun + "." + ammo + " on a " + (mob ? "mob" : "player") + ", " + set;
        }

        @Override
        boolean tick() {
            // past a pistol's and an SMG's close range, before any fall-off
            Vec3 at = new Vec3(0.5, O.getY(), 14.5);
            if (t++ == 0) {
                fresh(mob ? "none" : set, mob ? new Vec3(8.5, O.getY(), -8.5) : at);
                if (mob) {
                    husk = husk(at);
                    dress(husk, set);
                }
            }
            step();
            LivingEntity on = mob ? husk : target;
            if (mob) Game.move(husk, at.x, at.y, at.z, 180, 0);
            // the suit on, its attributes with it
            if (t < 20) {
                whole(on);
                return false;
            }
            float has = on.getHealth() + pool(on);
            took += had - has;
            had = has;
            if ((t - 20) % pace != 0 && on.isAlive()) return false;
            if (shots > 0 && on.isAlive()) {
                double one = one(on);
                if (took == 0) {
                    shots--;
                    missed++;
                } else if (took > 0 && Math.abs(took - one) > one * 0.01 && ++elsewhere < 10 && gunHits()) {
                    // a leg, an arm, the head: from the start
                    shots = 0;
                    whole(on);
                } else if (took > 0 && hit == 0) hit = took;
            }
            took = 0;
            if (on.isAlive() && missed < 40 && shots < want + 5) {
                before = had;
                shots++;
                pull(shooter, gun, null, ammo, on.getBoundingBox().getCenter());
                return false;
            }
            row(what, hit, gunHits() ? one(on) : Double.NaN, 1e-4, on.isAlive() ? Double.POSITIVE_INFINITY : shots, want, 0,
                    "shots, not seconds; " + f(before) + " HP before the last, " + missed + " missed, " + elsewhere + " elsewhere on the body");
            clear();
            return true;
        }

        private float size() {
            return set.equals("fau") ? 40 : 0;
        }

        /** what is left of the set's pool: the shots that empty it are the table's too */
        private float pool(LivingEntity on) {
            float left = size() == 0 ? 0 : left(on);
            opened |= !Float.isNaN(left);
            return !Float.isNaN(left) ? left : opened ? 0 : size();
        }

        // (by names: this also runs as a mod by itself, beside the mod)
        private static float left(LivingEntity on) {
            try {
                Class<?> pools = Class.forName("acup.gunfeel.EuphImmunity"), kits = Class.forName("acup.gunfeel.EuphImmunityBase$Kit");
                var pool = pools.getDeclaredMethod("poolOf", kits, LivingEntity.class);
                pool.setAccessible(true);
                return (float) pool.invoke(null, kits.getField("FAU").get(null), on);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        private static void forget(LivingEntity on) {
            try {
                Class.forName("acup.gunfeel.EuphImmunity").getMethod("forget", LivingEntity.class).invoke(null, on);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }

        private void whole(LivingEntity on) {
            if (size() > 0) forget(on);
            opened = false;
            on.setHealth(on.getMaxHealth());
            had = on.getMaxHealth() + size();
        }

        private double one(LivingEntity on) {
            return (on.getMaxHealth() + size()) / (double) want;
        }

        // the table's shots are its hits' (a launcher's last one is more than what is left)
        private boolean gunHits() {
            return !ammo.startsWith("rocket");
        }
    }

    // ---------------------------------------------------------------- the stage

    private static Vec3 pin;

    // a new player in the set, at full health; and one who shoots
    private static void fresh(String set, Vec3 at) {
        target = Game.player(level, "schemeTarget");
        shooter = Game.player(level, "schemeShooter");
        shooter.setInvulnerable(true);
        Game.move(shooter, 0.5, O.getY(), 0.5, 0, 0);
        pin = at;
        dress(target, set);
        target.setHealth(health = target.getMaxHealth());
        age = -1;
    }

    private static void dress(LivingEntity on, String set) {
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        String[] parts = {"_helmet", "_plate", "_legs", "_boots"};
        if (!set.equals("none")) for (int i = 0; i < 4; i++) {
            Item item = Game.item(set + parts[i]);
            ItemStack stack = new ItemStack(item);
            if (item instanceof ModArmorItem armor && armor.isPowered()) armor.setCharge(stack, armor.maxPower(stack));
            on.setItemSlot(slots[i], stack);
        }
    }

    private static void clear() {
        target.discard();
        shooter.discard();
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(O).inflate(96))) if (!(e instanceof FakePlayer)) e.discard();
    }

    /** The player's own tick (a fake one's is empty): NTM's burning on it, the suit. What health it lost since the last. */
    private static float step() {
        Game.move(target, pin.x, pin.y, pin.z, 180, 0);
        if (target.isInWaterOrRain() && !rain) throw new IllegalStateException("it rains");
        if (!ticks()) throw new IllegalStateException("the stage does not tick");
        target.setDeltaMovement(Vec3.ZERO);
        target.setOnGround(true);
        target.fallDistance = 0;
        // no healing of its own, no hunger
        target.getFoodData().setFoodLevel(17);
        target.getFoodData().setSaturation(0);
        if (target.invulnerableTime > 0) target.invulnerableTime--;
        // the level counts a fake player's ticks too; NTM's fire hurts by that count
        if (target.tickCount == age) target.tickCount++;
        age = target.tickCount;
        if (target.isAlive()) target.doTick();
        Game.move(target, pin.x, pin.y, pin.z, 180, 0);
        target.setDeltaMovement(Vec3.ZERO);
        float lost = health - target.getHealth();
        health = target.getHealth();
        return lost > 1e-5F ? lost : 0;
    }

    private static List<FireLingeringEntity> fires() {
        return level.getEntitiesOfClass(FireLingeringEntity.class, new AABB(O).inflate(64));
    }

    private static Mob husk(Vec3 at) {
        Mob mob = Game.husk(level);
        mob.setNoAi(true);
        Game.move(mob, at.x, at.y, at.z, 0, 0);
        level.addFreshEntity(mob);
        return mob;
    }

    private static TurretBaseNTBlockEntity block(String id) throws ReflectiveOperationException {
        Block block = Game.block("turret_" + id);
        StringBuilder name = new StringBuilder("com.hbm.blockentity.turret.Turret");
        for (String word : id.split("_")) name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        var turret = (TurretBaseNTBlockEntity) Class.forName(name.append("BlockEntity").toString()).getConstructor(BlockPos.class, BlockState.class).newInstance(O, block.defaultBlockState());
        turret.setLevel(level);
        return turret;
    }

    /** One pull of the trigger of NTM's gun {@code gun}, loaded with {@code fuel}, at the point {@code at}. */
    private static void shot(LivingEntity from, String gun, String fuel, Vec3 at) {
        boolean day = gun.endsWith("daybreaker");
        BulletConfig ammo = switch (fuel) {
            case "diesel" -> day ? XFactoryFlamer.flame_daybreaker_diesel : XFactoryFlamer.flame_diesel;
            case "napalm" -> day ? XFactoryFlamer.flame_daybreaker_napalm : XFactoryFlamer.flame_napalm;
            default -> day ? XFactoryFlamer.flame_daybreaker_balefire : XFactoryFlamer.flame_balefire;
        };
        pull(from, gun, ammo, null, at);
    }

    /** The same with the round {@code ammo}, or, null, the one named {@code name}, and aimed. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void pull(LivingEntity from, String gun, BulletConfig ammo, String name, Vec3 at) {
        Vec3 d = at.subtract(from.getEyePosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        Game.move(from, from.getX(), from.getY(), from.getZ(), yaw, pitch);
        from.setYHeadRot(yaw);
        from.setYBodyRot(yaw);
        // nothing ticks the shooter: it would shoot as one in a jump, and the bullets go past a target without a model
        // (NTM's margin around it is 0 in a bullet's first ticks)
        from.setOnGround(true);
        ItemStack stack = new ItemStack(Game.item("gun_" + gun));
        GunBaseNTItem item = (GunBaseNTItem) stack.getItem();
        for (var r : NtmApi.receivers(item.getConfig(stack, 0), stack)) {
            Magazine magazine = r.getMagazine(stack);
            // the drill: it has fuel, no rounds
            if (magazine instanceof MagazineLiquidEngine) {
                magazine.setAmount(stack, magazine.getCapacity(stack));
                continue;
            }
            BulletConfig round = ammo;
            if (round == null) for (BulletConfig b : ((MagazineSingleTypeBase) magazine).acceptedBullets)
                if (BuiltInRegistries.ITEM.getKey(b.ammoStack().getItem()).getPath().endsWith(name)) round = b;
            if (round == null) throw new IllegalStateException(gun + " takes no " + name);
            magazine.setType(stack, round);
            // NTM's magazine fires the first round of its own in place of one it does not take, and says nothing
            if (magazine instanceof MagazineSingleTypeBase && magazine.getType(stack, new SimpleContainer(1)) != round) throw new IllegalStateException(gun + " does not take " + StandRound.name(round));
            magazine.setAmount(stack, magazine instanceof MagazineSingleTypeBase m ? m.capacity : 30);
        }
        GunBaseNTItem.setState(stack, 0, GunBaseNTItem.GunState.IDLE);
        GunBaseNTItem.setTimer(stack, 0, 0);
        GunBaseNTItem.setIsDrawn(stack, true);
        GunBaseNTItem.setIsEquipped(stack, true);
        if (name != null) GunBaseNTItem.setIsAiming(stack, true);
        from.setItemSlot(EquipmentSlot.MAINHAND, stack);
        item.handleKeybind(from, new SimpleContainer(1), stack, KeybindType.GUN_PRIMARY, true);
        item.handleKeybind(from, new SimpleContainer(1), stack, KeybindType.GUN_PRIMARY, false);
    }

    // ---------------------------------------------------------------- the version's

    /** What differs from one Minecraft to another. */
    private static final class Game {
        static Item item(String id) {
            return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath("hbm", id));
        }

        static Block block(String id) {
            return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath("hbm", id));
        }

        static net.minecraft.world.level.material.Fluid fluid(String id) {
            return BuiltInRegistries.FLUID.getValue(Identifier.fromNamespaceAndPath("hbm", id));
        }

        static void move(Entity e, double x, double y, double z, float yaw, float pitch) {
            e.snapTo(x, y, z, yaw, pitch);
        }

        static Mob husk(ServerLevel level) {
            return EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
        }

        static void strike(ServerLevel level, Mob mob, LivingEntity at) {
            mob.doHurtTarget(level, at);
        }

        /** a player whom others may hurt, in the world */
        static FakePlayer player(ServerLevel level, String name) {
            FakePlayer p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), name)) {
                @Override
                public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {
                    return true;
                }

                // a player whose client has not loaded takes no damage
                @Override
                public boolean isInvulnerableTo(ServerLevel world, DamageSource source) {
                    return isInvulnerableToBase(source);
                }
            };
            p.setGameMode(GameType.SURVIVAL);
            level.addNewPlayer(p);
            p.connection.markClientLoaded();
            p.setInvulnerable(false);
            return p;
        }
    }
}
