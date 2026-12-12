package acup.gunfeel;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.hbm.blocks.ModBlocks;
import com.hbm.blocks.bomb.BlockLandmineFat;
import com.hbm.client.particle.VisualParticle;
import com.hbm.entity.ModEntities;
import com.hbm.entity.effect.EntityNukeTorex;
import com.hbm.entity.grenade.EntityGrenadeUniversal;
import com.hbm.entity.item.EntityTntNtm;
import com.hbm.entity.projectile.EntityArtilleryShell;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.entity.projectile.EntityChemical;
import com.hbm.items.weapon.ItemAmmoArty;
import com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.ItemGrenadeFuze.EnumGrenadeFuze;
import com.hbm.items.weapon.grenade.ItemGrenadeShell.EnumGrenadeShell;
import com.hbm.items.weapon.grenade.ItemGrenadeUniversal;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.hbm.particle.helper.CasingCreator;

import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeNet;
import acup.gunfeel.smoke.client.SmokeClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// runCheckClient -PparticleStand=<dir>: what particles cost a frame, source by source, through NTM's (and the mod's)
// own code on a flat field at clear noon, the HUD hidden, vsync and the frame limit off. Scenes: an NTM hand grenade
// (frag shell, HE filling) once and five at once; the white phosphorus grenade once and three (the mod's smoke on, as
// it ships); NTM's flamethrower (diesel) and chemical thrower (chlorine) for 10 s each from an armour stand, the camera
// at the thrower; four NTM 5.56 rifles at a stone wall for 10 s, their casings thrown as a gun does (CasingCreator), the
// mod's tracers and hit effects on; NTM's block of C4 (as semtex: a puff and a smoke a block it reached), its C4 charge
// and an HE artillery shell from 30 blocks; the Fat Mine from 40.
// The flamethrower once more at the thrower's own eye (flamerfp: the camera a player's, the flames out of the gun's
// muzzle as NTM's flamethrower has it, the thrower not drawn).
// Each scene twice a round: N as the game has it, X with every particle refused (ParticleEngine.createParticle and add
// cancelled, NTM's Flywheel visuals of them taken down): the frame without them. A scene with a trial a third time, T:
// N with a change the game does not have, to see what it would give (flamerfp "near": NTM's flames smaller near the
// camera, none within a block). Rounds alternate N first and X first. In the first round N and T are shot (<scene>-<mode>-<t>s.png). In N and
// T the particles' drawing is switched off every other 32 frames (ParticleEngine.extract cancelled; NTM's Flywheel visuals are
// still drawn), so drawn and hidden frames share the machine's load. Checks in N: C4's puffs at most BlastParticles.MAX;
// the rifles' lying casings asleep and falling into a hole dug under them; the phosphorus' sparks smoking none by 12 s,
// and PROBE lava sparks not the phosphorus' smoking by 14 s. Timers (the MixinParticleStand* mixins): the
// particle tick (all and by group), gathering them (extract, by group), handing them over (submit, by group), the quads'
// vertices (QuadParticleFeatureRenderer.prepareGroup) and their draw (executeGroup), Flywheel's frame and drawing.
// Census: every particle added, by class and by whose code made it (the first frame outside the game's, one in 8).
// Windows: before (−1.2…0 s), a burst's 0–3 s and 3–12 s, a stream's 2–10 s and 10–15 s.
// <dir>/runs.tsv (a row a window), groups.tsv, census.tsv, live.tsv (alive by class at a moment).
// -PparticleScenes=he1,wp3 only those, -PparticleRounds=1 once.
public final class ParticleStand {
    // (the switch is ParticleStandHooks': the mixins read that one, so this class is made only in the stand)
    static final String DIR = ParticleStandHooks.DIR;
    public static final boolean ENABLED = ParticleStandHooks.ON;
    private static final int Y = 100;
    private static final double GX = 0.5, GZ = 24.5;
    private static final double PRE = 1.5;
    private static final int STREAM_TICKS = 200;
    // fire-stick's spray: 2 s of napalm (the flamethrower's bullet otherwise: diesel)
    private static final int STICK_TICKS = 40;
    private static com.hbm.items.weapon.sedna.BulletConfig streamConfig;
    private static String streamName = "";
    private static final int ROUNDS = Integer.getInteger("ntmgunfeel.particleRounds", 3);
    private static final Set<String> ONLY = Set.copyOf(List.of(System.getProperty("ntmgunfeel.particleScenes", "").split(",")));

    private enum What { HE, WP, FLAMER, CHEM, GUNFIRE, C4_BLOCK, C4_CHARGE, ARTY, NUKE, FIRE }

    private static final String NEAR = "near";

    // count bursts (a row 4 or 8 blocks apart) or a stream of count throwers; the camera dist blocks short of the spot
    // and up blocks up (a stream: behind the thrower, fp at its eye); trial: the T run's change, or none
    private record Scene(String name, What what, int count, double dist, double up, boolean fp, String trial) {
        Scene(String name, What what, int count, double dist, double up) {
            this(name, what, count, dist, up, false, "");
        }

        boolean stream() {
            return what == What.FLAMER || what == What.CHEM || what == What.GUNFIRE || what == What.FIRE;
        }

        double end() {
            return stream() ? ("fire-lu-end".equals(name) ? 20 : course(name) ? (courseLong(name) ? 84 : 19) : 15) : what == What.WP ? 14 : 12;
        }
    }

    // -PstandBase=x,y,z,yaw,pitch: the fire scenes fire-base-* in a player's own world (the stand's world a copy of his),
    // round where he stood, as he looked: no field laid (his blocks kept), the camera there
    private static final double[] BASE = base();

    private static double[] base() {
        String v = System.getProperty("ntmgunfeel.standBase", "");
        if (v.isBlank()) return null;
        return java.util.Arrays.stream(v.split(",")).mapToDouble(Double::parseDouble).toArray();
    }

    private static boolean onBase(Scene s) {
        return BASE != null && (s.name.startsWith("fire-base-") || course(s.name));
    }

    private static boolean course(String name) {
        return name.startsWith("fire-course-");
    }

    private static boolean courseLong(String name) {
        return name.startsWith("fire-course-long-") || courseFar(name);
    }

    private static boolean courseFar(String name) {
        return name.equals("fire-course-far-n") || courseF9(name);
    }

    private static boolean courseF9(String name) {
        return name.equals("fire-course-f9-n");
    }

    // fire-course-f9: F9 presses made so far
    private static int f9Pressed;

    // fire-course: the server ticks it flies before it fires; its fuels in turn, COURSE_FUEL ticks each
    private static final int COURSE_WAIT = 80, COURSE_FUEL = 50;
    private static int courseWait;

    // fire-base-<d|n>-<fires>-<throwers>: by day or night, fires 0, 10, 20 or 40, flamethrowers 0, 5 or 10 (baseScene)
    private static java.util.stream.Stream<Scene> baseScenes() {
        List<Scene> l = new ArrayList<>();
        for (String dn : new String[] {"d", "n"}) for (int f : new int[] {0, 10, 20, 40}) for (int t : new int[] {0, 5, 10})
            l.add(new Scene("fire-base-" + dn + "-" + f + "-" + t, What.FIRE, t, 0, 0));
        // -w: his bots walking about with auto shotguns, none burning, none firing (the owner 12-03: his fall was with these)
        for (String dn : new String[] {"d", "n"}) for (int f : new int[] {0, 3, 10})
            l.add(new Scene("fire-base-" + dn + "-" + f + "-0-w", What.FIRE, 0, 0, 0));
        // fire-course-<d|n>: his own world as it is (the owner 12-03: «в мир course зайдите, взлетите и покрутитесь,
        // постреляйте из огнемётов ... и поменяйте режимы огня»): 10 blocks over where he stood, the eye turning round
        // once in 8 s all the scene; 4 s only flying (fly), then 10 s his flamethrower fired, its fuel changed every
        // 2.5 s (diesel, napalm, gas, balefire; stream), then 5 s after
        for (String dn : new String[] {"d", "n"}) l.add(new Scene("fire-course-" + dn, What.FIRE, 0, 0, 0));
        // fire-course-long-<d|n>: as fire-course, fired for 60 s (what builds up: the burning ground spreading), its
        // windows 15 s each, then 20 s after
        for (String dn : new String[] {"d", "n"}) l.add(new Scene("fire-course-long-" + dn, What.FIRE, 0, 0, 0));
        // fire-course-far-n (the owner 12-03: «ночью, от первого лица, смотрел и стрелял издалека»): standing where he
        // stood, the aim a little up and swung 20 degrees each side every 8 s, the fire lying 20 to 40 blocks on; as long;
        // fire-course-f9-n: the same with F9 pressed every 10 s from 10 s (his «стрелял, менял, потом стрелял и менял»)
        l.add(new Scene("fire-course-far-n", What.FIRE, 0, 0, 0));
        l.add(new Scene("fire-course-f9-n", What.FIRE, 0, 0, 0));
        return l.stream();
    }

    private static final List<Scene> SCENES = java.util.stream.Stream.concat(baseScenes(), java.util.stream.Stream.concat(java.util.stream.Stream.of(new Scene("he1", What.HE, 1, 15, 2.5),
            new Scene("he5", What.HE, 5, 15, 2.5), new Scene("wp1", What.WP, 1, 15, 2.5),
            new Scene("wp3", What.WP, 3, 15, 2.5), new Scene("flamer", What.FLAMER, 1, 0, 0),
            new Scene("flamerfp", What.FLAMER, 1, 0, 0, true, NEAR), new Scene("chem", What.CHEM, 1, 0, 0), new Scene("gunfire", What.GUNFIRE, 4, 0, 0),
            new Scene("c4block", What.C4_BLOCK, 1, 30, 4), new Scene("c4charge", What.C4_CHARGE, 1, 30, 4), new Scene("arty", What.ARTY, 1, 30, 4),
            new Scene("nuke", What.NUKE, 1, 40, 6),
            // the fire scenes (VoxelFire): one thrower; dist the camera: 0 behind the thrower, 1 over the scene, 2 the same at
            // midnight
            new Scene("fire-fp", What.FIRE, 1, 0, 0, true, ""), new Scene("fire-ov", What.FIRE, 1, 1, 0), new Scene("fire-on", What.FIRE, 1, 2, 0),
            // stage 2: no thrower; NTM's fires close by, mobs burning, a field on fire (fires, NTM's burning grass), by day and night
            new Scene("fire-pc", What.FIRE, 0, 3, 0), new Scene("fire-pn", What.FIRE, 0, 4, 0), new Scene("fire-mob", What.FIRE, 0, 5, 0),
            new Scene("fire-bp", What.FIRE, 0, 6, 0), new Scene("fire-bpn", What.FIRE, 0, 7, 0), new Scene("fire-bb", What.FIRE, 0, 8, 0),
            new Scene("fire-bbn", What.FIRE, 0, 9, 0),
            // the two fires of fire-pc from their side and above (the owner 11-19: is it 3D from any side), from high over
            // them, by day and night; the burning mobs at night
            new Scene("fire-pv", What.FIRE, 0, 10, 0), new Scene("fire-pvn", What.FIRE, 0, 11, 0), new Scene("fire-pt", What.FIRE, 0, 12, 0),
            new Scene("fire-ptn", What.FIRE, 0, 13, 0), new Scene("fire-mobn", What.FIRE, 0, 14, 0),
            // vanilla's fire on six husks (MixinEntityFireLook), by day and night
            new Scene("fire-van", What.FIRE, 0, 15, 0), new Scene("fire-vann", What.FIRE, 0, 16, 0),
            // a flamethrower's napalm sprayed for 2 s at a husk, which it sticks to (StickyFuel), by day and night
            new Scene("fire-stick", What.FIRE, 1, 17, 0), new Scene("fire-stickn", What.FIRE, 1, 18, 0),
            // the fires' light without LDL (the owner 11-19), at night: a burning husk walking a ring (the light moving,
            // the worst for rebuilds); a fire behind a stone wall, seen from the other side (does the light come through)
            new Scene("fire-walkn", What.FIRE, 0, 19, 0), new Scene("fire-walln", What.FIRE, 0, 20, 0),
            // the fires' light on items (the owner 11-23: «предметы не подсвечиваются, а мобы подсвечиваются»), at night: a
            // fire, two items lying by it, an item frame on a wall behind it, a zombie by it (the mob, lit)
            new Scene("fire-itemn", What.FIRE, 0, 20, 0),
            // the husk running its ring (in 2 s: a burning mob fleeing; the owner 11-19: NTM's flames seen off a burning one)
            new Scene("fire-runn", What.FIRE, 0, 19, 0),
            // the fire with glass (a fire behind a pane, one before a pane) and a fire behind a smoke cloud, at night: run
            // with -PsmokeFabulous(=chain) too, for "Fabulous!"'s transparency (Flywheel's OIT, the vanilla chain)
            new Scene("fire-glassn", What.FIRE, 0, 21, 0), new Scene("fire-smoken", What.FIRE, 0, 22, 0),
            new Scene("fire-smokebn", What.FIRE, 0, 23, 0),
            // a slime (a translucent mob: CrankShaft's OIT draws its outer layer late) and a fire: fire-sl-<b|f><n|f>[d], the
            // slime behind the fire (b: 2.5 blocks behind its middle; f: 8.5) or before it (f), at night or (d) by day;
            // it comes at 4 s (the owner 11-20: slimes were seen through the fire, however far behind it)
            new Scene("fire-sl-bn", What.FIRE, 0, 24, 0), new Scene("fire-sl-bf", What.FIRE, 0, 24, 0), new Scene("fire-sl-fn", What.FIRE, 0, 24, 0),
            new Scene("fire-sl-bnd", What.FIRE, 0, 24, 0), new Scene("fire-sl-fnd", What.FIRE, 0, 24, 0),
            // a fire and, from 4 s, one seven blocks behind it, at night or by day: fire-ff-<n|d> (the owner 11-20: the far
            // fire is not to be seen through a dense near one)
            new Scene("fire-ff-n", What.FIRE, 0, 24, 0), new Scene("fire-ff-d", What.FIRE, 0, 24, 0),
            // their control: the near fire alone, nothing coming (its frames at the same times)
            new Scene("fire-c-n", What.FIRE, 0, 24, 0), new Scene("fire-c-d", What.FIRE, 0, 24, 0),
            // many small fires at night, seen from high (the owner 11-20: with many single fires on the screen the light
            // flickered): fire-lt-<30|60|100>, a grid of them three blocks apart; how many blocks the fires' lights light
            // otherwise frame to frame, from 5 s to 12 s, the fires still
            new Scene("fire-lt-30", What.FIRE, 0, 24, 0), new Scene("fire-lt-60", What.FIRE, 0, 24, 0), new Scene("fire-lt-100", What.FIRE, 0, 24, 0),
            // and the camera's own player's stream swung over the thirty (the owner 11-21: the light flickered again):
            // fire-lt-30-s the stream's one light, -so its lights as before (one at every third slice's first drop)
            new Scene("fire-lt-30-s", What.FIRE, 0, 24, 0), new Scene("fire-lt-30-so", What.FIRE, 0, 24, 0),
            // the owner's load (12-03: «в обычном мире при обычной нагрузке … боты в броне, дым»): fire-load-<0|15|30|60|100>,
            // fire-lt's grid of fires by day among twelve husks in T51 (half of them burning), six zombies and two smoke
            // clouds; what a frame costs with Bob's fire at N against ours at 2N
            new Scene("fire-load-0", What.FIRE, 0, 24, 0), new Scene("fire-load-15", What.FIRE, 0, 24, 0), new Scene("fire-load-30", What.FIRE, 0, 24, 0),
            new Scene("fire-load-60", What.FIRE, 0, 24, 0), new Scene("fire-load-100", What.FIRE, 0, 24, 0),
            // fire-load-0's mobs from four blocks off the front row (NTM's suits near: ArmorInstances' picture)
            new Scene("fire-load-0n", What.FIRE, 0, 24, 0),
            // and wide ones (a napalm fight's ground: Bob's 6 by 6 lingering fire): fire-loadbig-<8|16|32>, seven blocks apart
            new Scene("fire-loadbig-8", What.FIRE, 0, 24, 0), new Scene("fire-loadbig-16", What.FIRE, 0, 24, 0), new Scene("fire-loadbig-32", What.FIRE, 0, 24, 0),
            // NTM's fire on NTM's mobs (glyphids, the nuclear creeper, the cyber crab, the undead soldier, the mask man)
            // and two of vanilla's, held still in a row (the owner 11-19: a fountain of fire here and there on NTM's
            // detailed models; it should burn evenly all over)
            new Scene("fire-nm", What.FIRE, 0, 33, 0),
            // explosions' particles (vanilla's and NTM's small one, as a grenade's) going off before a lingering fire,
            // by day and night (the owner 11-19: they took the fire away, it should show with them)
            new Scene("fire-boom", What.FIRE, 0, 34, 0), new Scene("fire-boomn", What.FIRE, 0, 35, 0),
            // the eye turned 90 and 180 degrees away from two lingering fires and a burning husk for 3 s and back (the
            // owner 11-19: the fire went out off screen and grew back slowly on return); run with EntityCulling too
            new Scene("fire-turn90", What.FIRE, 0, 36, 0), new Scene("fire-turn180", What.FIRE, 0, 37, 0),
            // forty lingering fires before the eye, it turned away from them 3 s and back (what they cost behind it, and
            // how fast they are back)
            new Scene("fire-turn180-many", What.FIRE, 0, 38, 0),
            // what the fire's depth passes cost (FireDraw), with them and without (nd): forty lingering fires as
            // fire-turn180-many's, the eye still; a hundred small ones as fire-lt-100's (and fire-lu-cost, -costnd: a stream)
            new Scene("fire-dc-many", What.FIRE, 0, 38, 0), new Scene("fire-dc-manynd", What.FIRE, 0, 38, 0),
            new Scene("fire-dc-lt", What.FIRE, 0, 24, 0), new Scene("fire-dc-ltnd", What.FIRE, 0, 24, 0),
            // NTM's small explosion only, every half second (both shots with its cloud before the fire)
            new Scene("fire-boomh", What.FIRE, 0, 36, 0), new Scene("fire-boomhn", What.FIRE, 0, 37, 0)), streamScenes()))
            .filter(s -> ONLY.contains("") || ONLY.contains(s.name)).toList();

    // the flamethrowers' stream (FireStream): fire-s-<fuel>-<view>, each fuel and gun (Mister Topaz's napalm, the
    // Daybreaker's napalm), from the thrower's eye (fp) and from its side (sd), by day; fpn and sn at night; fl and fln
    // from its side, the thrower aiming 20 degrees down into the floor. A stone wall at z 22, nine and a half blocks on
    // (SCENES is made before the fields below it: the fuels here)
    private static java.util.stream.Stream<Scene> streamScenes() {
        List<Scene> l = new ArrayList<>();
        for (String fuel : new String[] {"napalm", "gas", "diesel"})
            l.add(new Scene("fire-p-" + fuel + "-demo", What.FIRE, 1, 30, 0, true, ""));
        for (String target : new String[] {"fence", "bars", "minecart", "boat", "two"})
            l.add(new Scene("fire-p-gas-" + target, What.FIRE, target.equals("two") ? 2 : 1, 30, 0, !target.equals("two"), ""));
        for (String weather : new String[] {"water", "rain"})
            l.add(new Scene("fire-p-napalm-" + weather, What.FIRE, 1, 30, 0, true, ""));
        for (String f : new String[] {"diesel", "gas", "napalm", "bale", "topaz", "day"}) for (String v : new String[] {"fp", "fpn", "sd", "sn", "fl", "fln"})
            l.add(new Scene("fire-s-" + f + "-" + v, What.FIRE, 1, 30, 0, v.startsWith("fp"), ""));
        // the stream fired by the camera's own player (its aim sent the server as a player's is, so a tick or two behind):
        // fire-p-<fuel>-s its gun still, -w swung 30 degrees each side once a second (the owner 11-19: a still gun's
        // stream does not move at all)
        for (String f : new String[] {"diesel", "gas", "napalm", "bale", "topaz"}) for (String v : new String[] {"s", "w"})
            l.add(new Scene("fire-p-" + f + "-" + v, What.FIRE, 1, 30, 0, true, ""));
        // and the gas's at night: fire-p-gas-sn, -wn (the gas's from the 4th second 60 frames on end at 60 a second: burst)
        for (String v : new String[] {"sn", "wn"}) l.add(new Scene("fire-p-gas-" + v, What.FIRE, 1, 30, 0, true, ""));
        // napalm and balefire lobbed 40 degrees up (the owner 11-21: their falling lumps lay in the air): fire-p-<fuel>-lob
        for (String f : new String[] {"napalm", "bale"}) l.add(new Scene("fire-p-" + f + "-lob", What.FIRE, 1, 30, 0, true, ""));
        for (String f : new String[] {"gas", "napalm"})
            for (String v : new String[] {"w05", "w1", "w2", "w3", "w4", "w5", "m1"})
                l.add(new Scene("fire-p-" + f + "-" + v, What.FIRE, 1, 30, 0, true, ""));
        // the Daybreaker into burning ground (the owner 11-20: its fire did not lie over it): fire-d-<fuel>, the camera's own
        // player sets the ground eleven blocks on burning with its stream (napalm, diesel, balefire) swung about for 2.5 s,
        // then fires the Daybreaker of that fuel into the middle of it five times a second apart, the very spot each time;
        // fire-d-day the five shells only (its own fires the burning ground), fire-d-mix napalm's ground and balefire's shells
        for (String f : new String[] {"napalm", "diesel", "bale", "day", "mix"}) l.add(new Scene("fire-d-" + f, What.FIRE, 1, 30, 0, true, ""));
        // and with the flare's cap before the owner's +2 (11-20): fire-d-<fuel>-f1
        for (String f : new String[] {"napalm", "diesel", "bale"}) l.add(new Scene("fire-d-" + f + "-f1", What.FIRE, 1, 30, 0, true, ""));
        // the gas into a glass wall d blocks on (the owner 11-20: from afar its fire went through the glass, near it
        // stopped): fire-g-<d>, the camera's own player fires, its gun still
        for (String d : new String[] {"3", "8", "10", "15"}) l.add(new Scene("fire-g-" + d, What.FIRE, 1, 30, 0, true, ""));
        // a husk killed by the stream (napalm: its lumps fall into a lingering fire; diesel: its fire burns down where it
        // lies) and by the Daybreaker (its fire at the husk's feet), by day and (n) night, from the side as fire-stick
        for (String f : new String[] {"napalm", "diesel", "day"}) for (String v : new String[] {"", "n"})
            l.add(new Scene("fire-k-" + f + v, What.FIRE, 1, 31, 0));
        // napalm sprayed for 2 s at a block whose collision is not a full block's, five blocks on (the owner 11-19: the
        // stream ends where its bullets hit, the fire on what they hit): slabs, stairs, a fence, iron bars, a barrel
        // of NTM's, NTM's chemical plant, its large steam turbine, its diesel generator; from the side as fire-k
        // (here, not a field: SCENES is made before the fields below it)
        for (String f : new String[] {"slab", "stair", "fence", "pane", "barrel", "chem", "turbine", "diesel"}) l.add(new Scene("fire-h-" + f, What.FIRE, 1, 32, 0));
        // a block hanging three blocks up (1 or 3 wide), the stream at its side (s), each fuel, and napalm onto its top
        // (t) and its bottom (b): fire-h-fb<wide><at>-<fuel> (the owner 11-19: fire in the air round it; only on it, and
        // the burning drops off it)
        for (String v : new String[] {"1s", "3s"}) for (String f : new String[] {"diesel", "gas", "napalm", "bale"}) l.add(new Scene("fire-h-fb" + v + "-" + f, What.FIRE, 1, 32, 0));
        for (String v : new String[] {"1t", "1b"}) l.add(new Scene("fire-h-fb" + v + "-napalm", What.FIRE, 1, 32, 0));
        // the stream at a mob five blocks on, a vanilla one (v: a husk) and NTM's (n: a glyphid), gas and napalm:
        // fire-h-m<v|n>-<fuel> (the owner 11-19: the stream ends where the server's bullet hit the mob's model)
        for (String m : new String[] {"mv", "mn"}) for (String f : new String[] {"gas", "napalm"}) l.add(new Scene("fire-h-" + m + "-" + f, What.FIRE, 1, 32, 0));
        // fire over a burning fire (the owner 11-19: any fuel on any lies over it): fire-o-<fires><shot><d>, three lingering
        // fires in a row (0 none, b the Daybreaker's balefire's, n its napalm's) d blocks on from where the Daybreaker's
        // shell hits (b balefire, n napalm) at 4 s; s: a flamethrower's napalm sprayed onto them for 2 s instead
        for (String o : new String[] {"0b", "0n", "bb1", "bb3", "bb6", "bn1", "bn3", "bn6", "nb1", "nb3", "nb6", "nn1", "nn3", "nn6", "0s", "ns", "bs"})
            l.add(new Scene("fire-o-" + o, What.FIRE, o.endsWith("s") ? 1 : 0, 36, 0));
        // napalm's lumps, the server's (FireLumps; the owner 11-20: they hurt nothing, outlived the fire, stayed on a broken
        // block), at night from the stream's side: fire-lu-floor, -wall: 3 s of napalm into the floor (20 degrees down) or
        // at the wall, at 5 s the burning floor (a pit two deep) or the wall and the floor at its foot broken; fire-lu-end:
        // 3 s into the floor, till its fires are out (20 s); fire-lu-mob: 10 s at the wall from 1.5 blocks up over three
        // husks, at 4 s a fourth on a lump lying alone; fire-lu-cost, -cost0: 10 s into the floor, the lumps on and off
        for (String v : new String[] {"floor", "wall", "end", "mob", "cost", "cost0", "costnd"}) l.add(new Scene("fire-lu-" + v, What.FIRE, 1, 30, 0));
        return l.stream();
    }

    // fire-h: the thrower's pitch, down onto a slab's or a step's top, else level at a face
    private static float shapePitch(String name) {
        // fire-h-fb: level at the hanging block's side from two blocks up, down onto its top from four and a half, up at
        // its bottom from the floor
        if (name.startsWith("fire-h-fb")) return switch (name.charAt("fire-h-fb".length() + 1)) {
            case 't' -> 22F;
            case 'b' -> -18F;
            default -> -2F;
        };
        return switch (name.substring("fire-h-".length())) {
            case "slab" -> 13F;
            case "stair" -> 12F;
            // its front a block high
            case "diesel" -> 11F;
            default -> 3F;
        };
    }

    // fire-h: the shape, its face at about z 17 (the thrower's x -0.5, z 12.5)
    private static void shape(ServerLevel level, String name, LivingEntity thrower) {
        String what = name.substring("fire-h-".length());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        if (what.startsWith("mv") || what.startsWith("mn")) {
            // fire-h-m: the mob where fire-stick's husk is, facing the thrower, and the thrower aimed at its middle
            // (a napalm bullet falls about 0.2 on the way: aimed that much higher)
            var type = what.startsWith("mv") ? EntityTypes.HUSK : ModEntities.GLYPHID.get();
            var mob = (net.minecraft.world.entity.Mob) type.create(level, EntitySpawnReason.COMMAND);
            mob.snapTo(GX - 1, Y, GZ - 7, 180F, 0F);
            mob.setYBodyRot(180F);
            mob.setYHeadRot(180F);
            mob.setNoAi(true);
            mob.setInvulnerable(true);
            mob.setSilent(true);
            level.addFreshEntity(mob);
            STAND_MOBS.add(mob);
            double from = thrower.getEyeY() - 0.25, to = Y + mob.getBbHeight() * 0.5 + (what.endsWith("napalm") ? 0.2 : 0), way = (GZ - 7) - (thrower.getZ() + 0.5);
            float pitch = (float) Math.toDegrees(Math.atan2(from - to, way));
            thrower.setXRot(pitch);
            thrower.xRotO = pitch;
            GunFeel.LOGGER.info(String.format(Locale.ROOT, "[particlestand] shape %s mob %s height %.2f pitch %.1f", what, type.toShortString(), mob.getBbHeight(), pitch));
            return;
        }
        if (what.startsWith("fb")) {
            // stone hanging at Y + 3, its face toward the thrower at z 17: 1 wide over the thrower's x, or 3
            int wide = what.charAt(2) - '0';
            for (int x = -1 - wide / 2; x <= -1 + wide / 2; x++) level.setBlock(p.set(x, Y + 3, 17), Blocks.STONE.defaultBlockState(), 2);
            return;
        }
        switch (what) {
            case "slab" -> {
                var slab = Blocks.SMOOTH_STONE_SLAB.defaultBlockState();
                for (int x = -2; x <= 0; x++) for (int z = 15; z <= 19; z++) level.setBlock(p.set(x, Y, z), slab, 2);
            }
            case "stair" -> {
                // the low step toward the thrower
                var stair = Blocks.STONE_STAIRS.defaultBlockState().setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.SOUTH);
                for (int x = -2; x <= 0; x++) level.setBlock(p.set(x, Y, 17), stair, 2);
                for (int x = -2; x <= 0; x++) level.setBlock(p.set(x, Y, 18), Blocks.STONE.defaultBlockState(), 2);
            }
            case "fence", "pane" -> {
                // ones that neither burn (an oak fence does, NTM's napalm lights it) nor break (NTM's bullets break glass)
                var b = ("fence".equals(what) ? Blocks.NETHER_BRICK_FENCE : Blocks.IRON_BARS).defaultBlockState();
                for (int y = Y; y < Y + 3; y++) for (int x = -3; x <= 1; x++) level.setBlock(p.set(x, y, 17), b, 2);
                // their links to each other
                for (int y = Y; y < Y + 3; y++) for (int x = -3; x <= 1; x++)
                    level.setBlock(p.set(x, y, 17), net.minecraft.world.level.block.Block.updateFromNeighbourShapes(b, level, p), 2);
            }
            case "barrel" -> {
                for (int y = Y; y < Y + 2; y++) level.setBlock(p.set(-1, y, 17), com.hbm.blocks.ModBlocks.BARREL_STEEL.get().defaultBlockState(), 3);
            }
            case "chem", "turbine", "diesel" -> {
                net.minecraft.world.level.block.Block b = switch (what) {
                    case "chem" -> com.hbm.blocks.ModBlocks.MACHINE_CHEMICAL_PLANT.get();
                    case "turbine" -> com.hbm.blocks.ModBlocks.MACHINE_LARGE_TURBINE.get();
                    default -> com.hbm.blocks.ModBlocks.MACHINE_DIESEL.get();
                };
                // as a player at the thrower puts it down there facing it (NTM's setPlacedBy puts the machine's middle
                // where it goes, its cells round it; a player's only)
                BlockPos at = new BlockPos(-1, Y, "diesel".equals(what) ? 17 : 18);
                try {
                    var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(level);
                    player.snapTo(-0.5, Y, 12.5, 0F, 0F);
                    var st = b.getStateForPlacement(new net.minecraft.world.item.context.BlockPlaceContext(level, player, net.minecraft.world.InteractionHand.MAIN_HAND,
                            new net.minecraft.world.item.ItemStack(b), new net.minecraft.world.phys.BlockHitResult(new Vec3(-0.5, Y, at.getZ() + 0.5), net.minecraft.core.Direction.UP, at, false)));
                    if (st == null) st = b.defaultBlockState();
                    level.setBlock(at, st, 3);
                    b.setPlacedBy(level, at, level.getBlockState(at), player, new net.minecraft.world.item.ItemStack(b));
                } catch (Throwable t) {
                    GunFeel.LOGGER.warn("[particlestand] shape {} not placed", what, t);
                }
            }
            default -> {
            }
        }
        // where the stream meets it (level at a man's chest, from the thrower) and its top over the middle
        var collider = net.minecraft.world.level.ClipContext.Block.COLLIDER;
        var dry = net.minecraft.world.level.ClipContext.Fluid.NONE;
        BlockHitResult face = level.clip(new net.minecraft.world.level.ClipContext(new Vec3(-0.5, Y + 1.2, 13), new Vec3(-0.5, Y + 1.2, 26), collider, dry, thrower));
        BlockHitResult top = level.clip(new net.minecraft.world.level.ClipContext(new Vec3(-0.5, Y + 6, 17.25), new Vec3(-0.5, Y - 1, 17.25), collider, dry, thrower));
        GunFeel.LOGGER.info(String.format(Locale.ROOT, "[particlestand] shape %s face z %.3f y %.2f %s top y %.3f %s", what, face.getLocation().z, face.getLocation().y - Y,
                level.getBlockState(face.getBlockPos()).getBlock(), top.getLocation().y - Y, level.getBlockState(top.getBlockPos()).getBlock()));
    }

    private static boolean night(String name) {
        if (demo(name)) return true;
        return NIGHT.contains(name) || (name.startsWith("fire-s-") || name.startsWith("fire-k-")) && name.endsWith("n") || name.startsWith("fire-sl-") && !name.endsWith("d") || "fire-ff-n".equals(name) || "fire-c-n".equals(name) || name.startsWith("fire-lt-")
                || name.startsWith("fire-lu-") || name.startsWith("fire-dc-") || name.startsWith("fire-base-n-") || name.startsWith("fire-course-n") || name.startsWith("fire-course-long-n") || courseFar(name) || name.startsWith("fire-p-") && name.endsWith("n");
    }

    private static com.hbm.items.weapon.sedna.BulletConfig streamConfig(String name) {
        if (name.startsWith("fire-lu-")) return XFactoryFlamer.flame_napalm;
        if (name.startsWith("fire-h-fb") || name.startsWith("fire-h-m")) return switch (name.substring(name.lastIndexOf('-') + 1)) {
            case "diesel" -> XFactoryFlamer.flame_diesel;
            case "gas" -> XFactoryFlamer.flame_gas;
            case "bale" -> XFactoryFlamer.flame_balefire;
            default -> XFactoryFlamer.flame_napalm;
        };
        if (name.startsWith("fire-stick") || name.startsWith("fire-h-") || name.startsWith("fire-o-")) return XFactoryFlamer.flame_napalm;
        if (name.startsWith("fire-g-")) return XFactoryFlamer.flame_gas;
        if (name.startsWith("fire-d-")) return switch (dFuel(name)) {
            case "diesel" -> XFactoryFlamer.flame_diesel;
            case "bale" -> XFactoryFlamer.flame_balefire;
            default -> XFactoryFlamer.flame_napalm;
        };
        if (!name.startsWith("fire-s-") && !name.startsWith("fire-k-") && !name.startsWith("fire-p-")) return XFactoryFlamer.flame_diesel;
        // (fire-k's night ones end in n: no fuel's name does)
        return switch (name.split("-")[2].replaceAll("n$", "")) {
            case "gas" -> XFactoryFlamer.flame_gas;
            case "napalm" -> XFactoryFlamer.flame_napalm;
            case "bale" -> XFactoryFlamer.flame_balefire;
            case "topaz" -> XFactoryFlamer.flame_topaz_napalm;
            case "day" -> XFactoryFlamer.flame_daybreaker_napalm;
            default -> XFactoryFlamer.flame_diesel;
        };
    }

    // N the game's, X no particle, T N with the scene's trial
    private enum Mode { N, X, T }

    // look and light: VoxelFire's (the fire scenes' variants; "ntm" and "none" elsewhere)
    // (tune: TEMPORARY, the owner's F10 (FireTuneCheck.standTune): one setting at its least or most, "" X2223's)
    private record Run(Scene scene, Mode mode, int round, String look, String light, String tune) {
        Run(Scene scene, Mode mode, int round, String look, String light) {
            this(scene, mode, round, look, light, "");
        }

        Run(Scene scene, Mode mode, int round) {
            this(scene, mode, round, "ntm", "none");
        }

        String variant() {
            return mode == Mode.X ? "X" : look + ("none".equals(light) ? "" : "+" + light) + (tune.isEmpty() ? "" : "+" + tune);
        }

        String label() {
            return scene.what == What.FIRE ? scene.name + "-" + variant() + "-" + round : scene.name + "-" + mode + "-" + round;
        }

        boolean refused() {
            return mode == Mode.X;
        }

        String trial() {
            return mode == Mode.T ? scene.trial : "";
        }
    }

    // the fire scene's variants: look[+light] (VoxelFire: look ntm or new, light auto, ldl, own or none), -PfireLooks
    private static final List<String> FIRE_LOOKS = List.of(System.getProperty("ntmgunfeel.fireLooks", "ntm,new+auto").split(","));

    // ---------------------------------------------------------------- what the mixins feed (client thread)

    /** Every other 32 frames of an N run: ParticleEngine.extract skipped. */
    public static boolean hide;
    // -Dntmgunfeel.standNoHide=true: every frame drawn whole (FPS and its 1% low of the frames as played, 12-04)
    private static final boolean NO_HIDE = Boolean.getBoolean("ntmgunfeel.standNoHide");
    /** An X run: every particle refused. */
    public static boolean refuse;
    // a T run's trial ("" none)
    private static String trial = "";

    // a window's sums
    private static final class Acc {
        final String name;
        final double from, to;
        // a frame's wall time, and the render thread's CPU time in it
        final List<Long> drawn = new ArrayList<>(), hidden = new ArrayList<>(), drawnCpu = new ArrayList<>(), hiddenCpu = new ArrayList<>();
        long tickNs, extractNs, submitNs, prepareNs, executeNs, fwFrameNs, fwRenderNs;
        int ticks, extracts, fwFrames;
        // the GPU's time (GL_TIMESTAMP pairs) of the quad particles' draw and of Flywheel's, in drawn and in hidden frames
        long gpuQuadsDrawn, gpuFwDrawn, gpuFwHidden, gpuFireDrawn, gpuLightDrawn;
        // the whole frame's on the GPU (RenderFrameEvent Pre to Post, GL_TIMESTAMP), every frame
        long gpuFrameNs;
        int gpuFrames;
        int gpuDrawn, gpuHidden;
        // NTM's fire as cubes (VoxelFire): its frame on the CPU, cubes drawn, its lights, mobs burning, LDL's light changes
        long fireCells, ldlLive, fireBuildNs, fireInst, fireLights, fireMobs, fireModel, marks0 = -1, marks1, rebuilds0 = -1, rebuilds1;
        int fireFrames, ldlChanges0 = -1, ldlChanges1;

        void gpu(boolean hid, long quads, long fw, long fire, long light, long whole) {
            gpuFrameNs += whole;
            gpuFrames++;
            if (hid) {
                gpuFwHidden += fw;
                gpuHidden++;
            } else {
                gpuQuadsDrawn += quads;
                gpuFwDrawn += fw;
                gpuFireDrawn += fire;
                gpuLightDrawn += light;
                gpuDrawn++;
            }
        }
        long aliveSum;
        int aliveSamples, aliveMax;
        long spawned, refused;
        // group -> {tick ns, ticks, extract ns, extracts, submit ns, submits, alive sum, alive samples}
        final Map<String, long[]> groups = new TreeMap<>();

        Acc(String name, double from, double to) {
            this.name = name;
            this.from = from;
            this.to = to;
        }

        long[] group(String g) {
            return groups.computeIfAbsent(g, k -> new long[8]);
        }
    }

    private static Acc cur;
    // a frame's group render states to their groups' names (submit runs after extract)
    private static final Map<Object, String> STATES = new IdentityHashMap<>();
    // a run's census: particle class -> {added, by NTM's code, by the mod's, by the game's, by another mod's} (the
    // makers one in 8)
    private static final Map<String, long[]> CENSUS = new TreeMap<>();
    private static long adds;
    private static final StackWalker WALKER = StackWalker.getInstance();

    public static void ticked(long ns, Map<?, ? extends ParticleGroup<?>> groups) {
        if (trial.equals(NEAR)) near(groups);
        Acc a = cur;
        if (a == null) return;
        a.tickNs += ns;
        a.ticks++;
        int all = 0;
        for (ParticleGroup<?> g : groups.values()) {
            int n = g.size();
            all += n;
            long[] s = a.group(name(g));
            s[6] += n;
            s[7]++;
        }
        a.aliveSum += all;
        a.aliveSamples++;
        a.aliveMax = Math.max(a.aliveMax, all);
    }

    public static void groupTicked(Object group, long ns) {
        Acc a = cur;
        if (a == null) return;
        long[] s = a.group(name(group));
        s[0] += ns;
        s[1]++;
    }

    public static void extracted(long ns) {
        Acc a = cur;
        if (a == null) return;
        a.extractNs += ns;
        a.extracts++;
    }

    public static void groupExtracted(Object group, Object state, long ns) {
        String n = name(group);
        STATES.put(state, n);
        Acc a = cur;
        if (a == null) return;
        long[] s = a.group(n);
        s[2] += ns;
        s[3]++;
    }

    public static void submitted(Object state, long ns) {
        String n = STATES.getOrDefault(state, name(state));
        Acc a = cur;
        if (a == null) return;
        a.submitNs += ns;
        long[] s = a.group(n);
        s[4] += ns;
        s[5]++;
    }

    public static void prepared(long ns) {
        Acc a = cur;
        if (a != null) a.prepareNs += ns;
    }

    public static void executed(long ns) {
        Acc a = cur;
        if (a != null) a.executeNs += ns;
    }

    public static void flywheelFrame(long ns) {
        Acc a = cur;
        if (a == null) return;
        a.fwFrameNs += ns;
        a.fwFrames++;
    }

    public static void flywheelRender(long ns) {
        Acc a = cur;
        if (a != null) a.fwRenderNs += ns;
    }

    // ---------------------------------------------------------------- the near trial

    /** near: NTM's flames full size from 2.5 blocks off the camera, none within 1 (their quad size, which NTM's visual reads). */
    private static final double NEAR_NONE = 1.0, NEAR_FULL = 2.5;
    private static final Map<Particle, Float> BASE_SIZE = new IdentityHashMap<>();
    private static Field quadSize;

    private static void near(Map<?, ? extends ParticleGroup<?>> groups) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
        try {
            if (quadSize == null) {
                quadSize = net.minecraft.client.particle.SingleQuadParticle.class.getDeclaredField("quadSize");
                quadSize.setAccessible(true);
            }
            BASE_SIZE.keySet().removeIf(p -> !p.isAlive());
            for (ParticleGroup<?> g : groups.values()) for (Particle p : queue(g)) {
                if (!(p instanceof com.hbm.client.particle.ParticleFlamethrower f) || !p.isAlive()) continue;
                Float base = BASE_SIZE.get(p);
                if (base == null) BASE_SIZE.put(p, base = quadSize.getFloat(f));
                double d = cam.distanceTo(p.getBoundingBox().getCenter());
                double k = Math.clamp((d - NEAR_NONE) / (NEAR_FULL - NEAR_NONE), 0, 1);
                quadSize.setFloat(f, (float) (base * k));
            }
        } catch (Exception e) {
            ClientSmoke.check(false, "частицы: near " + e);
            trial = "";
        }
    }

    // ---------------------------------------------------------------- the GPU's time (OpenGL only), read back frames later

    /** Parts timed on the GPU: the quad particles' draw (executeGroup), Flywheel's (render, renderOit). */
    public static final int GPU_QUADS = ParticleStandHooks.Probe.GPU_QUADS, GPU_FLYWHEEL = ParticleStandHooks.Probe.GPU_FLYWHEEL, GPU_FIRE = 2, GPU_LIGHT = 3, GPU_FRAME = 4;
    private static boolean gpu;
    private static final java.util.ArrayDeque<Integer> POOL = new java.util.ArrayDeque<>();
    private static final int[] OPEN = {-1, -1, -1, -1, -1};
    private static final List<int[]> FRAME_QUERIES = new ArrayList<>();

    private record Pending(Acc acc, boolean hidden, List<int[]> queries) {
    }

    private static final java.util.ArrayDeque<Pending> PENDING = new java.util.ArrayDeque<>();

    public static void gpuBegin(int part) {
        if (!gpu || OPEN[part] >= 0) return;
        int id = query();
        org.lwjgl.opengl.GL33.glQueryCounter(id, org.lwjgl.opengl.GL33.GL_TIMESTAMP);
        OPEN[part] = id;
    }

    public static void gpuEnd(int part) {
        if (!gpu || OPEN[part] < 0) return;
        int id = query();
        org.lwjgl.opengl.GL33.glQueryCounter(id, org.lwjgl.opengl.GL33.GL_TIMESTAMP);
        FRAME_QUERIES.add(new int[] {part, OPEN[part], id});
        OPEN[part] = -1;
    }

    private static int query() {
        Integer id = POOL.poll();
        return id != null ? id : org.lwjgl.opengl.GL15.glGenQueries();
    }

    // the last frame's queries to wait, the frames whose results are in summed into their windows (8 frames behind at most)
    private static void gpuFrame(Acc a, boolean hid) {
        if (!gpu) return;
        PENDING.add(new Pending(a, hid, new ArrayList<>(FRAME_QUERIES)));
        FRAME_QUERIES.clear();
        while (!PENDING.isEmpty()) {
            Pending p = PENDING.peek();
            boolean ready = true;
            for (int[] q : p.queries)
                if (org.lwjgl.opengl.GL15.glGetQueryObjecti(q[2], org.lwjgl.opengl.GL15.GL_QUERY_RESULT_AVAILABLE) == 0) {
                    ready = false;
                    break;
                }
            if (!ready && PENDING.size() < 8) break;
            PENDING.poll();
            long quads = 0, fw = 0, fire = 0, light = 0, whole = 0;
            for (int[] q : p.queries) {
                long d = org.lwjgl.opengl.GL33.glGetQueryObjecti64(q[2], org.lwjgl.opengl.GL15.GL_QUERY_RESULT)
                        - org.lwjgl.opengl.GL33.glGetQueryObjecti64(q[1], org.lwjgl.opengl.GL15.GL_QUERY_RESULT);
                if (q[0] == GPU_QUADS) quads += d;
                else if (q[0] == GPU_FIRE) fire += d;
                else if (q[0] == GPU_LIGHT) light += d;
                else if (q[0] == GPU_FRAME) whole += d;
                else fw += d;
                POOL.add(q[1]);
                POOL.add(q[2]);
            }
            if (p.acc != null) p.acc.gpu(p.hidden, quads, fw, fire, light, whole);
        }
    }

    /** ParticleEngine.createParticle: true to refuse it (an X run). */
    public static boolean refused(ParticleOptions options) {
        if (!refuse) return false;
        Acc a = cur;
        if (a != null) a.refused++;
        census("type " + BuiltInRegistries.PARTICLE_TYPE.getKey(options.getType()), -1);
        return true;
    }

    /** ParticleEngine.add: true to refuse it (an X run: its Flywheel visual taken down); else counted. */
    public static boolean added(Particle p) {
        if (refuse) {
            Acc a = cur;
            if (a != null) a.refused++;
            census(p.getClass().getName(), -1);
            p.remove();
            if (p instanceof VisualParticle v) v.removeVisual();
            return true;
        }
        Acc a = cur;
        if (a != null) a.spawned++;
        census(p.getClass().getName(), adds++ % 8 == 0 ? maker() : -1);
        return false;
    }

    private static void census(String cls, int maker) {
        long[] c = CENSUS.computeIfAbsent(cls, k -> new long[5]);
        c[0]++;
        if (maker >= 0) {
            c[1 + maker]++;
            MAKERS.computeIfAbsent(cls, k -> new TreeMap<>()).merge(makerFrame, 1L, Long::sum);
        }
    }

    // particle class -> the frame that made it (class#method) -> how many (sampled)
    private static final Map<String, Map<String, Long>> MAKERS = new TreeMap<>();
    private static String makerFrame = "";

    private static final String[] INFRA = {"java.", "jdk.", "sun.", "net.minecraft.", "com.mojang.", "org.spongepowered.", "com.llamalad7.",
            "net.neoforged.", "io.netty.", "it.unimi.", "com.google.", "dev.engine_room.", "net.caffeinemc.", "net.irisshaders.", "net.raphimc.",
            "acup.gunfeel.ParticleStand"};

    // whose code made the particle: 0 NTM's, 1 the mod's, 2 the game's, 3 another mod's
    private static int maker() {
        StackWalker.StackFrame f = WALKER.walk(s -> s.filter(fr -> {
            String n = fr.getClassName();
            for (String p : INFRA) if (n.startsWith(p)) return false;
            return true;
        }).findFirst().orElse(null));
        String c = f == null ? "" : f.getClassName();
        makerFrame = f == null ? "(game)" : c + "#" + f.getMethodName();
        return c.isEmpty() ? 2 : c.startsWith("com.hbm.") ? 0 : c.startsWith("acup.gunfeel.") ? 1 : 3;
    }

    private static String origin(String cls) {
        return cls.startsWith("com.hbm.") ? "ntm" : cls.startsWith("acup.gunfeel.") ? "ours" : cls.startsWith("net.minecraft.") ? "vanilla"
                : cls.startsWith("type ") ? "refused" : "other";
    }

    private static String name(Object o) {
        String n = o.getClass().getName();
        int dot = n.lastIndexOf('.');
        return (n.startsWith("com.hbm.") ? "ntm:" : n.startsWith("net.minecraft.") ? "mc:" : n.startsWith("acup.gunfeel.") ? "ours:" : "")
                + n.substring(dot + 1);
    }

    // ---------------------------------------------------------------- the run

    private static final List<Run> RUNS = new ArrayList<>();
    private static int run, phase, frameNo;
    private static long startedAt, last;
    private static boolean wasHidden;
    private static int window, sampled;
    private static final List<String> ROWS = new ArrayList<>(), GROUPS = new ArrayList<>(), CENSUS_ROWS = new ArrayList<>(),
            LIVE = new ArrayList<>();
    private static String savedQuality;
    // the server's: the stream's throwers, ticks left to fire
    private static final List<LivingEntity> THROWERS = new ArrayList<>();
    private static volatile What streaming;
    private static volatile boolean FP;
    private static volatile int streamLeft;
    private static Fluid chlorine;
    private static String casing;

    private ParticleStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        mc.options.enableVsync().set(false);
        mc.options.framerateLimit().set(260);
        // -PsmokeFabulous(=chain): improved transparency, with Flywheel's OIT or (chain) the vanilla transparency chain
        String fabulous = System.getProperty("ntmgunfeel.smokeFabulous", "false");
        if (!fabulous.equals("false")) mc.options.improvedTransparency().set(true);
        if (fabulous.equals("chain")) SmokeCloudStand.flywheelTerrainOff();
        GunFeel.LOGGER.info("[particlestand] improved transparency {} ({})", mc.options.improvedTransparency().get(), fabulous);
        if (!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
        savedQuality = Config.smokeQuality;
        Config.smokeQuality = "high";
        for (int r = 0; r < ROUNDS; r++) for (Scene s : SCENES) {
            if (s.what == What.FIRE) {
                boolean xFirst = r % 2 == 1;
                // the first: a run not counted, so that the fire's shaders and buffers are made before anything is measured
                if (r == 0 && RUNS.stream().noneMatch(x -> x.scene.what == What.FIRE)) RUNS.add(new Run(s, Mode.N, 0, "warm", "own"));
                // X and every variant, the variants turned round by one each round
                if (xFirst) RUNS.add(new Run(s, Mode.X, r, "off", "none"));
                for (int k = 0; k < FIRE_LOOKS.size(); k++) {
                    String[] v = FIRE_LOOKS.get((k + r) % FIRE_LOOKS.size()).split("\\+");
                    RUNS.add(new Run(s, Mode.N, r, v[0], v.length > 1 ? v[1] : "none", v.length > 2 ? v[2] : ""));
                }
                if (!xFirst) RUNS.add(new Run(s, Mode.X, r, "off", "none"));
                continue;
            }
            List<Mode> modes = new ArrayList<>(s.trial.isEmpty() ? List.of(Mode.N, Mode.X) : List.of(Mode.N, Mode.T, Mode.X));
            if (r % 2 == 1) java.util.Collections.reverse(modes);
            for (Mode m : modes) RUNS.add(new Run(s, m, r));
        }
        acup.gunfeel.fire.VoxelFire.cubesBegin = () -> gpuBegin(GPU_FIRE);
        acup.gunfeel.fire.VoxelFire.cubesEnd = () -> gpuEnd(GPU_FIRE);
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            var source = server.createCommandSourceStack().withSuppressedOutput();
            server.getCommands().performPrefixedCommand(source, "time set noon");
            server.getCommands().performPrefixedCommand(source, "weather clear");
            var rules = level.getGameRules();
            rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME, false, server);
            rules.set(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER, false, server);
            rules.set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, server);
            // NTM's burning grass neither spreads nor burns out between runs
            rules.set(net.minecraft.world.level.gamerules.GameRules.RANDOM_TICK_SPEED, 0, server);
            field(level);
            server.getPlayerList().getPlayers().getFirst().setGameMode(GameType.SPECTATOR);
            chlorine = BuiltInRegistries.FLUID.getValue(Identifier.fromNamespaceAndPath("hbm", "chlorine"));
            casing = XFactory556mm.r556_fmj.casing.getName();
        }).join();
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.tick.LevelTickEvent.Pre.class, e -> {
            if (e.getLevel() instanceof ServerLevel level && level == level.getServer().overworld()) {
                stream(level);
                luTick(level);
                gasPast(level);
                bulletArcs(level);
                walk();
                boom(level);
            }
        });
        try {
            Files.createDirectories(Path.of(DIR));
        } catch (Exception e) {
            ClientSmoke.check(false, "частицы: папка " + DIR + ": " + e);
        }
        ROWS.add("run\twindow\tfps\tframe_ms\tdrawn_ms\tdrawn_p95\tdrawn_p99\tdrawn_n\thidden_ms\thidden_p95\thidden_n\talive_avg\talive_max"
                + "\tspawned_s\trefused_s\ttick_ms\ttick_ms_s\textract_ms\tsubmit_ms\tprepare_ms\texecute_ms\tfw_frame_ms\tfw_render_ms\tload"
                + "\tcpu_ms\tdrawn_cpu\thidden_cpu\tgpu_quads_ms\tgpu_fw_drawn_ms\tgpu_fw_hidden_ms\tgpu_n"
                + "\tgpu_fire_ms\tgpu_light_ms\tfire_build_ms\tfire_inst\tfire_lights\tfire_mobs\tldl_changes_s\tfire_model\tlight_marks_s\trebuilds_s\tfire_cells\tldl_live\tlow1_ms\tgpu_frame_ms\tcpu_p99");
        GROUPS.add("run\twindow\tgroup\talive_avg\ttick_us\textract_us\tsubmit_us");
        CENSUS_ROWS.add("run\tclass\torigin\tadded\tmade_by_ntm\tmade_by_ours\tmade_by_game\tmade_by_other\tmakers");
        LIVE.add("run\tt_s\tclass\talive\tflywheel\tasleep");
        run = 0;
        phase = 0;
        last = System.nanoTime();
        lastCpu = MX.getCurrentThreadCpuTime();
        warmUntil = last + 8_000_000_000L;
        // the GPU's time where the game draws with OpenGL 3.3 (the render thread's context)
        try {
            gpu = org.lwjgl.opengl.GL.getCapabilities().OpenGL33;
        } catch (Throwable t) {
            gpu = false;
        }
        GunFeel.LOGGER.info("[particlestand] {} runs, GPU timing {}", RUNS.size(), gpu);
    }

    private static final java.lang.management.ThreadMXBean MX = java.lang.management.ManagementFactory.getThreadMXBean();
    private static long lastCpu, warmUntil;

    // the floor: lime concrete a block under Y, air 20 up; what a blast broke laid again (the same block is no change)
    private static void field(ServerLevel level) {
        if (BASE != null) return;
        var floor = Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIME).defaultBlockState();
        var air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -48; x <= 48; x++) for (int z = -24; z <= 64; z++) {
            for (int y = Y - 4; y < Y - 1; y++) if (level.getBlockState(p.set(x, y, z)) != floor) level.setBlock(p, floor, 2);
            if (level.getBlockState(p.set(x, Y - 1, z)) != floor) level.setBlock(p, floor, 2);
            for (int y = Y; y <= Y + 20; y++) if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, air, 2);
        }
    }

    // the server's tick: each thrower of a stream fires (the flamethrower and the chemical thrower a blob a tick, a rifle
    // a round every 2 ticks with its casing)
    // fire-walkn: the husk a step on round its ring, burning (NTM's fire) all the way
    // fire-boom: every 15 ticks an explosion's particles before the fire (two blocks short of it, a block either side by
    // turns), vanilla's and NTM's small one by turns; fire-boomh: NTM's small one only, every 10 ticks
    private static boolean booming, boomNtm;
    private static int booms;

    private static void boom(ServerLevel level) {
        int every = boomNtm ? 10 : 15;
        if (!booming || ++booms % every != 0) return;
        int k = booms / every;
        double x = 0.5 + (k % 2 == 0 ? -1 : 1), z = 16.5;
        if (!boomNtm && k % 4 < 2) level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, x, Y + 0.8, z, 3, 0.4, 0.3, 0.4, 0);
        else com.hbm.particle.helper.ExplosionCreator.composeEffectSmall(level, x, Y + 0.8, z);
    }

    private static void walk() {
        LivingEntity w = walker;
        if (w == null) return;
        if (w.isRemoved()) {
            walker = null;
            return;
        }
        double a = 2 * Math.PI * (++walked % walkTicks) / walkTicks;
        float yaw = (float) Math.toDegrees(a);
        w.snapTo(0.5 + WALK_R * Math.cos(a), Y, 18.5 + WALK_R * Math.sin(a), yaw, 0F);
        w.setYBodyRot(yaw);
        w.setYHeadRot(yaw);
        com.hbm.extprop.HbmLivingProps.getData(w).fire = 600;
    }

    private static void stream(ServerLevel level) {
        What w = streaming;
        if (w == null || streamLeft <= 0 || THROWERS.isEmpty()) return;
        if (courseWait > 0) {
            courseWait--;
            return;
        }
        int tick = STREAM_TICKS - streamLeft;
        if (course(streamName)) streamConfig = switch (tick / COURSE_FUEL % 4) {
            case 0 -> XFactoryFlamer.flame_diesel;
            case 1 -> XFactoryFlamer.flame_napalm;
            case 2 -> XFactoryFlamer.flame_gas;
            default -> XFactoryFlamer.flame_balefire;
        };
        // fire-lu-end, -cost: the thrower swung 25 degrees each side every two seconds (its lumps lie apart)
        boolean swing = "fire-lu-end".equals(streamName) || streamName.startsWith("fire-lu-cost");
        for (LivingEntity t : THROWERS) {
            if (swing) {
                float yaw = 25F * (float) Math.sin(2 * Math.PI * tick / 40.0);
                t.setYRot(yaw);
                t.setYHeadRot(yaw);
                t.yRotO = yaw;
            }
            switch (w) {
                // at the eye: out of the muzzle as NTM's flamethrower fires (its receiver's offset 0.75 on, 0.0625 down, 0.25 aside)
                case FLAMER, FIRE -> {
                    // the stream scenes as the guns fire: the spread NTM's gun gives its bullet (Lego.calcSpread: the
                    // flamethrowers' none of their own, the ammo's times 1: gas and Topaz 0.05, the rest none; the bullet
                    // takes no other), Topaz two a tick, the Daybreaker one in ten ticks
                    boolean own = streamName.startsWith("fire-s-") || streamName.startsWith("fire-k-") || streamName.startsWith("fire-h-") || streamName.startsWith("fire-p-")
                            || streamName.startsWith("fire-d-") || streamName.startsWith("fire-g-") || streamName.startsWith("fire-lu-") || ltStream(streamName) || course(streamName);
                    if (own && streamConfig == XFactoryFlamer.flame_daybreaker_napalm && tick % 10 != 0) continue;
                    int n = own && streamConfig == XFactoryFlamer.flame_topaz_napalm ? 2 : 1;
                    float spread = own ? streamConfig.spread : 0.05F;
                    for (int k = 0; k < n; k++) {
                        var bullet = FP ? new EntityBulletBaseMK4(t, streamConfig, 10F, spread, -0.25, -0.0625, 0.75)
                                : new EntityBulletBaseMK4(t, streamConfig, 10F, spread, 0, -0.25, 0.5);
                        // Both looks start at the demo's muzzle, including NTM's server-owned impacts.
                        if (demo(streamName)) bullet.setPos(demoPoint(-2.15, 1.2, 0));
                        level.addFreshEntity(bullet);
                    }
                }
                case CHEM -> {
                    EntityChemical chem = new EntityChemical(ModEntities.CHEMICAL.get(), level, t, 0, 0, 0);
                    chem.setFluid(chlorine);
                    level.addFreshEntity(chem);
                }
                case GUNFIRE -> {
                    if (tick % 2 != 0) continue;
                    level.addFreshEntity(new EntityBulletBaseMK4(t, XFactory556mm.r556_fmj, 8F, 0.02F, 0, -0.1, 0.5));
                    CasingCreator.composeEffect(level, t.getX() + 0.12, t.getEyeY() - 0.125, t.getZ() + 0.5, 0F, 0F, 0.0, 0.18, -0.12, 0.01,
                            (float) level.getRandom().nextGaussian() * 5F, 12.5F + level.getRandom().nextFloat() * 5F, casing, false, 0, 0, 0);
                }
                default -> {
                }
            }
        }
        streamLeft--;
    }

    private static void setUp(Run r) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            field(level);
            Scene s = r.scene;
            if (s.stream()) {
                // fire-p: the camera's own player fires
                if ((s.name.startsWith("fire-p-") && !s.name.endsWith("-two") && !demo(s.name)) || s.name.startsWith("fire-d-") || s.name.startsWith("fire-g-")
                        || ltStream(s.name) || course(s.name)) THROWERS.add(server.getPlayerList().getPlayers().getFirst());
                else if (!onBase(s)) for (int i = 0; i < s.count; i++) {
                    double x = s.count == 1 ? GX - 1 : GX - 3 + 2 * i;
                    var stand = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
                    // fire-h-fb: the thrower held up (it has no gravity) level with the hanging block's side, over its top
                    double up = "fire-lu-mob".equals(s.name) ? 1.5 : !s.name.startsWith("fire-h-fb") ? 0 : switch (s.name.charAt("fire-h-fb".length() + 1)) {
                        case 't' -> 4.5;
                        case 'b' -> 0;
                        default -> 2.0;
                    };
                    boolean down = s.name.startsWith("fire-s-") && s.name.contains("-fl") || s.name.startsWith("fire-o-")
                            || s.name.startsWith("fire-lu-") && !"fire-lu-wall".equals(s.name) && !"fire-lu-mob".equals(s.name);
                    stand.snapTo(x, Y + up, GZ - 12, 0F, down ? 20F : s.name.startsWith("fire-h-") ? shapePitch(s.name) : 0F);
                    if (demo(s.name)) {
                        Vec3 look = new Vec3(Math.cos(Math.toRadians(5)), Math.sin(Math.toRadians(5)), 0);
                        Vec3 feet = demoPoint(-2.15, 1.2, 0).subtract(look).add(0, 0.32 - stand.getEyeHeight(), -0.28);
                        stand.snapTo(feet.x, feet.y, feet.z, -90F, -5F);
                    }
                    stand.setYHeadRot(stand.getYRot());
                    stand.setNoGravity(true);
                    // the camera in it; the fire scenes' thrower never drawn
                    if (s.fp || s.what == What.FIRE) stand.setInvisible(true);
                    level.addFreshEntity(stand);
                    THROWERS.add(stand);
                }
                if (s.what == What.GUNFIRE) {
                    var stone = Blocks.STONE.defaultBlockState();
                    for (int x = -12; x <= 12; x++) for (int y = Y; y < Y + 6; y++) level.setBlock(new BlockPos(x, y, (int) GZ + 8), stone, 2);
                }
                if (s.what == What.FIRE) fireScene(level, s, r);
            }
        }).join();
    }

    // the fire scenes, at noon or (fire-on, -pn, -pvn, -ptn, -mobn, -bpn, -bbn) midnight.
    //   fire-fp, -ov, -on: the thrower (the stream's armour stand) at (-0.5, Y, 12.5) firing +z into a stone wall at z 22;
    //     NTM's phosphorus fire (a lingering fire, type 2, 6x6, as the WP grenade lays it) at (5.5, Y, 17.5); ten vanilla
    //     fire blocks on netherrack at x -9..0, z 19 (vanilla's in every look; not in X: the frame without any fire)
    //   fire-pc, -pn: NTM's phosphorus fire 6x6 at (3.5, Y, 19.5) and a napalm one 3x3 at (-3, Y, 18), seven blocks off
    //   fire-pv, -pvn: the same from their side, above; fire-pt, -ptn: from high over them
    //   fire-mob, -mobn: six husks held still at z 18, NTM's burning on them (fire, fire, phosphorus, phosphorus, balefire,
    //     black fire); fire-van, -vann: the same husks on vanilla's fire
    //   fire-bp, -bpn: forty small fires (2x1, 3x1, napalm) across the field, as the flamethrower leaves them
    //   fire-bb, -bbn: a hundred blocks of NTM's burning grass in the floor (not in X: the floor's concrete)
    private static final Set<String> NIGHT = Set.of("fire-on", "fire-pn", "fire-pvn", "fire-ptn", "fire-mobn", "fire-vann", "fire-stickn", "fire-bpn", "fire-bbn",
            "fire-walkn", "fire-runn", "fire-walln", "fire-itemn", "fire-glassn", "fire-smoken", "fire-smokebn", "fire-boomn", "fire-boomhn");
    // fire-walkn's husk: a ring of WALK_R blocks round (0.5, 18.5) in WALK_TICKS (fire-runn's in RUN_TICKS)
    private static LivingEntity walker;
    private static int walked, walkTicks;
    private static final double WALK_R = 3;
    private static final int WALK_TICKS = 160, RUN_TICKS = 40;
    private static final List<Entity> STAND_MOBS = new ArrayList<>();

    // fire-base-<d|n>-<fires>-<throwers> (-PstandBase): before where he stood, across 70 degrees of his look, 6 to 24
    // blocks on, on the ground there (his floor, not a roof over it): <fires> of NTM's lingering fires 3 by 3 (the first
    // ten of twenty the same ten: Bob's N against ours 2N), twelve husks in T51 (every other burning) and six zombies,
    // two smoke clouds, and <throwers> armour stands in T51 on a ring of 10 about the middle (15 on), each firing NTM's
    // diesel flamethrower at the middle for 10 s
    private static void baseScene(ServerLevel level, Scene s) {
        if (course(s.name)) return;
        String[] p = s.name.split("-");
        int fires = Integer.parseInt(p[3]);
        boolean walk = s.name.endsWith("-w");
        double yaw = Math.toRadians(BASE[3]), fx = -Math.sin(yaw), fz = Math.cos(yaw);
        java.util.Random at = new java.util.Random(0x6A5E);
        for (int k = 0; k < fires; k++) {
            double[] q = sector(at, fx, fz);
            var f = new com.hbm.entity.effect.EntityFireLingering(level).setArea(1.5F, 1F).setDuration(400).setType(0);
            f.setPos(q[0], ground(level, q[0], q[1]), q[1]);
            level.addFreshEntity(f);
        }
        String[] t51 = {"hbm:t51_helmet", "hbm:t51_plate", "hbm:t51_legs", "hbm:t51_boots"};
        net.minecraft.world.entity.EquipmentSlot[] slots = {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
        java.util.Random mobs = new java.util.Random(0x30B5);
        for (int k = 0; k < 18; k++) {
            double[] q = sector(mobs, fx, fz);
            var mob = (k < 12 ? EntityTypes.HUSK : EntityTypes.ZOMBIE).create(level, EntitySpawnReason.COMMAND);
            mob.snapTo(q[0], ground(level, q[0], q[1]), q[1], (float) BASE[3] + 180F + 20 * k, 0F);
            mob.setNoAi(!walk);
            mob.setInvulnerable(true);
            mob.setSilent(true);
            mob.setPersistenceRequired();
            if (k < 12) suit(mob, t51, slots);
            if (walk) mob.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new net.minecraft.world.item.ItemStack(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.parse("hbm:gun_autoshotgun"))));
            level.addFreshEntity(mob);
            STAND_MOBS.add(mob);
            if (k < 12 && k % 2 == 0 && !walk) com.hbm.extprop.HbmLivingProps.getData(mob).fire = 100000;
        }
        double cx = BASE[0] + 15 * fx, cz = BASE[2] + 15 * fz, cy = ground(level, cx, cz);
        acup.gunfeel.smoke.SmokeClouds.spawn(level, new Vec3(cx - 4 * fz, cy + 0.5, cz + 4 * fx), new Vec3(0, 0.2, 0).add(-fx, 0, -fz).normalize(),
                acup.gunfeel.smoke.SmokeKind.SMOKE, 1F);
        acup.gunfeel.smoke.SmokeClouds.spawn(level, new Vec3(cx + 4 * fz, cy + 0.5, cz - 4 * fx), new Vec3(0, 0.2, 0).add(fx, 0, fz).normalize(),
                acup.gunfeel.smoke.SmokeKind.SMOKE, 1F);
        for (int i = 0; i < s.count; i++) {
            // on the ring's far half and its sides (none between the camera and the middle)
            double a = yaw + Math.PI / 2 + Math.PI * (i + 0.5) / s.count;
            double x = cx - 10 * Math.sin(a), z = cz + 10 * Math.cos(a), y = ground(level, x, z);
            var stand = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
            float toward = (float) Math.toDegrees(Math.atan2(-(cx - x), cz - z));
            stand.snapTo(x, y, z, toward, 8F);
            stand.setYHeadRot(toward);
            stand.setNoGravity(true);
            suit(stand, t51, slots);
            level.addFreshEntity(stand);
            THROWERS.add(stand);
        }
    }

    private static void suit(LivingEntity mob, String[] items, net.minecraft.world.entity.EquipmentSlot[] slots) {
        for (int e = 0; e < items.length; e++)
            mob.setItemSlot(slots[e], new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.parse(items[e]))));
    }

    // a point before him: 6 to 24 blocks on, within 35 degrees of his look
    private static double[] sector(java.util.Random r, double fx, double fz) {
        double d = 6 + 18 * r.nextDouble(), a = Math.toRadians(70) * (r.nextDouble() - 0.5);
        double dx = fx * Math.cos(a) - fz * Math.sin(a), dz = fz * Math.cos(a) + fx * Math.sin(a);
        return new double[] {BASE[0] + d * dx, BASE[2] + d * dz};
    }

    // his floor there: the nearest height to where he stood (12 up or down at most) with room for a man over something
    // solid (his floor, not a roof over it)
    private static double ground(ServerLevel level, double x, double z) {
        int bx = net.minecraft.util.Mth.floor(x), bz = net.minecraft.util.Mth.floor(z), b = net.minecraft.util.Mth.floor(BASE[1]);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i <= 24; i++) {
            int y = b + ((i & 1) == 0 ? -i / 2 : (i + 1) / 2);
            boolean free = level.getBlockState(p.set(bx, y, bz)).getCollisionShape(level, p).isEmpty()
                    && level.getBlockState(p.set(bx, y + 1, bz)).getCollisionShape(level, p).isEmpty();
            if (free && !level.getBlockState(p.set(bx, y - 1, bz)).getCollisionShape(level, p).isEmpty()) return y;
        }
        return BASE[1];
    }

    private static void lingering(ServerLevel level, double x, double z, float w, float h, int type) {
        var f = new com.hbm.entity.effect.EntityFireLingering(level).setArea(w, h).setDuration(400).setType(type);
        f.setPos(x, Y, z);
        level.addFreshEntity(f);
    }

    // fire-o: where the shell hits, the fires' row d blocks on (the stream's: about where its bullets come down, pitch 20)
    private static final double OX = 0.5, OZ = 16.5;
    private static final double OVER_AT = 4;
    private static boolean overShot;
    private static int overMark;
    private static long[] overSpawned;
    private static long overBalls;

    private static void over(ServerLevel level, String name) {
        char fires = name.charAt(7);
        boolean stream = name.endsWith("s");
        double x = stream ? -0.5 : OX, z = stream ? 17 : OZ + (name.length() > 9 ? Integer.parseInt(name.substring(9)) : 0);
        if (fires != '0') for (int i = -1; i <= 1; i++) {
            if (fires == 'b') lingering(level, x + 8 * i, z, 7.5F, 2.5F, 1);
            else lingering(level, x + 8 * i, z, 6F, 2F, 0);
        }
        overShot = false;
        overMark = 0;
        overSpawned = acup.gunfeel.fire.VoxelFire.spawnedByRamp();
        overBalls = acup.gunfeel.fire.VoxelFire.ballCubes;
    }

    // fire-o: the Daybreaker's shell from three blocks over where it hits, straight down
    private static void overShoot(String name) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            var stand = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.COMMAND);
            stand.snapTo(OX, Y + 3, OZ, 0F, 90F);
            stand.setXRot(90F);
            stand.setNoGravity(true);
            stand.setInvisible(true);
            level.addFreshEntity(stand);
            STAND_MOBS.add(stand);
            var c = name.charAt(8) == 'b' ? XFactoryFlamer.flame_daybreaker_balefire : XFactoryFlamer.flame_daybreaker_napalm;
            level.addFreshEntity(new EntityBulletBaseMK4(stand, c, 10F, 0F, 0, 0, 0));
        });
    }

    // fire-o's numbers at a moment: the server's lingering fires (type, where, ticks left), the client's cubes born by
    // ramp since the last, the Daybreaker's fireballs' cubes since, its fuel by ramp
    private static final double[] OVER_MARKS = {OVER_AT - 1, OVER_AT - 0.05, OVER_AT + 0.5, OVER_AT + 1, OVER_AT + 2, OVER_AT + 4, OVER_AT + 6};

    private static void overMarks(Run r, double t) {
        if (overMark >= OVER_MARKS.length || t < OVER_MARKS[overMark]) return;
        double at = OVER_MARKS[overMark++];
        var server = Minecraft.getInstance().getSingleplayerServer();
        String fires = server.submit(() -> {
            StringBuilder b = new StringBuilder();
            int[] n = new int[5];
            for (Entity e : server.overworld().getEntities(ModEntities.FIRE_LINGERING.get(), e -> true)) {
                var f = (com.hbm.entity.effect.EntityFireLingering) e;
                n[Math.max(0, Math.min(4, f.getFireType()))]++;
                b.append(String.format(Locale.ROOT, " (%d %.1f %.1f %d)", f.getFireType(), f.getX(), f.getZ(), f.maxAge - f.tickCount));
            }
            return "lingering " + (n[0] + n[1] + n[2] + n[3] + n[4]) + " fire " + n[0] + " bale " + n[1] + b;
        }).join();
        long[] now = acup.gunfeel.fire.VoxelFire.spawnedByRamp();
        StringBuilder born = new StringBuilder();
        for (int i = 0; i < now.length; i++) born.append(i == 0 ? "" : ",").append(now[i] - overSpawned[i]);
        overSpawned = now;
        long balls = acup.gunfeel.fire.VoxelFire.ballCubes - overBalls;
        overBalls = acup.gunfeel.fire.VoxelFire.ballCubes;
        GunFeel.LOGGER.info(String.format(Locale.ROOT, "[particlestand] over %s t %.2f born %s ball %d cubes %d %s | %s", r.label(), at, born, balls,
                acup.gunfeel.fire.VoxelFire.cubesLast, acup.gunfeel.fire.VoxelFire.fuelReport(), fires));
    }

    // fire-d: the stream's ticks, when the first shell goes, how many; the eye's pitch spraying and for the shells (each
    // fired to come down D_FAR blocks on), the eye's tilt off the scene's pitch now
    private static final int D_STREAM = 50, D_SHOTS = 5;
    private static final double D_AT = 4, D_FAR = 11;
    private static float dStreamPitch, dShellPitch, tilt;
    private static int dShots, dMark;
    private static final int[] D_IDS = new int[D_SHOTS];
    private static long[] dSpawned;
    private static long dBalls, dFlared;
    private static final Map<Integer, Integer> D_LEFT = new HashMap<>();
    private static final double[] D_MARKS;

    static {
        List<Double> m = new ArrayList<>(List.of(D_AT - 0.5, D_AT - 0.05));
        for (int k = 0; k < D_SHOTS; k++) {
            m.add(D_AT + k + 0.5);
            m.add(D_AT + k + 0.95);
        }
        m.add(D_AT + 7);
        m.add(D_AT + 10);
        D_MARKS = m.stream().mapToDouble(Double::doubleValue).toArray();
    }

    private static void dSetUp() {
        // from the eye (its muzzle a sixteenth down and three quarters on), NTM's flame bullets: a block a tick and 0.02
        // of fall; the Daybreaker's shells two and 0.035
        double h = 1.7775 - 0.0625;
        dStreamPitch = landPitch(1.0, 0.02, h, D_FAR);
        dShellPitch = landPitch(2.0, 0.035, h, D_FAR);
        dShots = 0;
        dMark = 0;
        java.util.Arrays.fill(D_IDS, -1);
        D_LEFT.clear();
        dSpawned = acup.gunfeel.fire.VoxelFire.spawnedByRamp();
        dBalls = acup.gunfeel.fire.VoxelFire.ballCubes;
        dFlared = acup.gunfeel.fire.VoxelFire.flaredCells;
        GunFeel.LOGGER.info(String.format(Locale.ROOT, "[particlestand] dshot aim stream %.2f shell %.2f", dStreamPitch, dShellPitch));
    }

    // the pitch (degrees down) a bullet of speed v and fall g a tick, fired h over flat ground, comes down d blocks on at
    static float landPitch(double v, double g, double h, double d) {
        double lo = -30, hi = 60;
        for (int it = 0; it < 40; it++) {
            double mid = (lo + hi) / 2;
            if (landAt(v, g, h, mid) > d) lo = mid;
            else hi = mid;
        }
        return (float) ((lo + hi) / 2);
    }

    private static double landAt(double v, double g, double h, double pitch) {
        double a = Math.toRadians(pitch), vy = -v * Math.sin(a), vz = v * Math.cos(a), y = h - 0.75 * Math.sin(a), z = 0.75 * Math.cos(a);
        for (int k = 0; k < 400; k++) {
            y += vy;
            z += vz;
            vy -= g;
            if (y <= 0) return z;
        }
        return z;
    }

    // fire-d: the fuel of a scene's name (fire-d-<fuel>[-f1])
    private static String dFuel(String name) {
        String f = name.substring(7);
        return f.endsWith("-f1") ? f.substring(0, f.length() - 3) : f;
    }

    private static com.hbm.items.weapon.sedna.BulletConfig dShell(String name) {
        return switch (dFuel(name)) {
            case "diesel" -> XFactoryFlamer.flame_daybreaker_diesel;
            case "bale", "mix" -> XFactoryFlamer.flame_daybreaker_balefire;
            default -> XFactoryFlamer.flame_daybreaker_napalm;
        };
    }

    // fire-d: the camera's player fires the next shell (as the stream's: from its muzzle, its gun's spread)
    private static void dShoot(Run r, double t) {
        if (dShots >= D_SHOTS || t < D_AT + dShots) return;
        int k = dShots++;
        var c = dShell(r.scene.name);
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            var b = new EntityBulletBaseMK4(server.getPlayerList().getPlayers().getFirst(), c, 10F, c.spread, -0.25, -0.0625, 0.75);
            server.overworld().addFreshEntity(b);
            D_IDS[k] = b.getId();
        });
    }

    // fire-d's numbers at a moment: the ground's cubes born since the last (the fireballs' left out), the fireballs', the
    // cells the shells flared, the cubes drawn, the fuel by ramp; the server's lingering fires of the shells' type: all,
    // on the last shell's spot, new since the last, burning on longer since the last; where the last shell hit
    private static void dMarks(Run r, double t) {
        if (dMark >= D_MARKS.length || t < D_MARKS[dMark]) return;
        double at = D_MARKS[dMark++];
        String name = r.scene.name;
        int type = dFuel(name).equals("bale") || dFuel(name).equals("mix") ? 1 : 0;
        int last = -1;
        for (int k = D_SHOTS - 1; k >= 0 && last < 0; k--) last = D_IDS[k];
        int lastId = last;
        var server = Minecraft.getInstance().getSingleplayerServer();
        String fires = server.submit(() -> {
            double[] hit = lastId < 0 ? null : acup.gunfeel.fire.StickyFuel.STAND_IMPACTS.get(lastId);
            double hx = hit == null ? GX - 1 : hit[0], hz = hit == null ? GZ - 12 + D_FAR : hit[2];
            int n = 0, spot = 0, fresh = 0, longer = 0;
            for (Entity e : server.overworld().getEntities(ModEntities.FIRE_LINGERING.get(), e -> true)) {
                var f = (com.hbm.entity.effect.EntityFireLingering) e;
                if (f.getFireType() != type) continue;
                n++;
                double dx = f.getX() - hx, dz = f.getZ() - hz;
                if (dx * dx + dz * dz < 1) spot++;
                int left = f.maxAge - f.tickCount;
                Integer was = D_LEFT.put(f.getId(), left);
                if (was == null) fresh++;
                else if (left > was + 5) longer++;
            }
            return String.format(Locale.ROOT, "type %d fires %d spot %d new %d longer %d hit %s", type, n, spot, fresh, longer,
                    hit == null ? "-" : String.format(Locale.ROOT, "(%.2f %.2f %.2f)", hit[0], hit[1], hit[2]));
        }).join();
        long[] now = acup.gunfeel.fire.VoxelFire.spawnedByRamp();
        long born = 0;
        for (int i = 0; i < now.length; i++) born += now[i] - dSpawned[i];
        dSpawned = now;
        long balls = acup.gunfeel.fire.VoxelFire.ballCubes - dBalls, flared = acup.gunfeel.fire.VoxelFire.flaredCells - dFlared;
        dBalls = acup.gunfeel.fire.VoxelFire.ballCubes;
        dFlared = acup.gunfeel.fire.VoxelFire.flaredCells;
        GunFeel.LOGGER.info(String.format(Locale.ROOT, "[particlestand] dshot %s t %.2f shots %d ground %d ball %d flared %d cubes %d %s | %s", r.label(), at, dShots,
                born - balls, balls, flared, acup.gunfeel.fire.VoxelFire.cubesLast, acup.gunfeel.fire.VoxelFire.fuelReport(), fires));
        // one fireball a shell, where it hit (the owner 11-21: a second earlier on its way)
        int[] bursts = acup.gunfeel.fire.VoxelFire.standBursts();
        if ((r.look.equals("new") || r.look.equals("warm")) && bursts[0] > 0) streamCheck(r, "daybreaker_one_burst", bursts[1], bursts[1] == 1);
    }

    // fire-sl: the slime come
    private static boolean slimed;

    // ---------------------------------------------------------------- fire-lu: napalm's lumps (FireLumps)

    /** fire-lu: when the floor or wall is broken (s); the scenes whose stream is 3 s. */
    private static final double LU_BREAK = 5.0;
    private static final Set<String> LU_SHORT = Set.of("fire-lu-floor", "fire-lu-wall", "fire-lu-end");
    private static final List<String> DRIPS = new ArrayList<>(List.of(
            "сцена\tкадров\tполёт_ср\tкубиков_полёт_ср\tкубиков_полёт_мин\tстена_ср\tкубиков_стена_ср\tкубиков_стена_мин\tпол_ср\tкубиков_пол_ср"));
    private static final long[] dripCounts = new long[3], dripCubes = new long[3];
    private static final long[] dripMin = new long[3];
    private static int dripFrames;

    private static void dripReset() {
        acup.gunfeel.fire.FireDripProbe.take();
        java.util.Arrays.fill(dripCounts, 0);
        java.util.Arrays.fill(dripCubes, 0);
        java.util.Arrays.fill(dripMin, Integer.MAX_VALUE);
        dripFrames = 0;
    }

    private static void dripFrame() {
        long[] f = acup.gunfeel.fire.FireDripProbe.take();
        dripFrames++;
        for (int i = 0; i < 3; i++) {
            dripCounts[i] += f[3 * i];
            dripCubes[i] += f[3 * i + 1];
            if (f[3 * i] > 0) dripMin[i] = Math.min(dripMin[i], f[3 * i + 2]);
        }
    }

    private static void dripEnd(Run r) {
        StringBuilder row = new StringBuilder(r.label()).append('\t').append(dripFrames);
        for (int i = 0; i < 3; i++) {
            row.append(String.format(Locale.ROOT, "\t%.4f\t%.4f", dripCounts[i] / (double) Math.max(1, dripFrames),
                    dripCubes[i] / (double) Math.max(1, dripCounts[i])));
            if (i < 2) row.append('\t').append(dripCounts[i] == 0 ? "нет" : dripMin[i]);
        }
        DRIPS.add(row.toString());
        if (r.scene.name.equals("fire-lu-wall") && (r.look.equals("new") || r.look.equals("warm"))) {
            long floorCubes = acup.gunfeel.fire.VoxelFire.standWallDropFloorCubes;
            streamCheck(r, "wall_drops_burn_on_floor", floorCubes, floorCubes > 0);
        }
    }
    // the scene (the server's tick reads it), its clock (the client's frame sets it)
    private static volatile String luScene;
    private static volatile double luT;
    private static boolean luBroken, luLone;
    private static int luLogged;
    // the server's: ticks measured (1..11 s), their time and the lumps' (ns); the lingering fires and the lumps now; the
    // last tick (s) any fire burnt; the most lumps lying (the server's) once none did; when the last lump went
    private static volatile long luTicks, luTickNs, luLumpNs, luLumpNs0;
    private static volatile int luFires, luLying, luAlone, luAfterFire, luAfterFireAlone;
    private static volatile double luFireOut = -1, luLumpOut = -1;
    // the client's: the most lumps lying once the server's fires were out half a second
    private static int luClientAfter;
    private static LivingEntity luLoneHusk;
    private static final List<LivingEntity> LU_HUSKS = new ArrayList<>();
    // fire-lu-floor, -wall: NTM's fires over the broken blocks before and after, put out (the server's FireSupport); a
    // husk hung (no gravity) where the last one put out was, its NTM fire (HbmLivingProps) after: how often it grew,
    // the most, the fires whose squares still meet it
    private static volatile int luFiresBefore = -1, luFiresAfter = -1, luOut, luHuskRaised, luHuskMost, luHuskIn = -1;
    private static volatile LivingEntity luOutHusk;
    private static int luHuskLast;

    private static void luSetUp(ServerLevel level, String name) {
        luScene = name;
        luT = 0;
        luBroken = false;
        luLone = false;
        luLogged = 0;
        luTicks = luTickNs = luLumpNs = 0;
        luFires = luLying = luAlone = luAfterFire = luAfterFireAlone = 0;
        luFireOut = luLumpOut = -1;
        luClientAfter = 0;
        luLoneHusk = null;
        LU_HUSKS.clear();
        luFiresBefore = luFiresAfter = luHuskIn = -1;
        luOut = luHuskRaised = luHuskMost = luHuskLast = 0;
        acup.gunfeel.fire.VoxelFire.standOut = 0;
        luOutHusk = null;
        acup.gunfeel.fire.FireLumps.clear();
        acup.gunfeel.fire.FireLumps.standOff = "fire-lu-cost0".equals(name);
        if ("fire-lu-mob".equals(name)) for (double z : new double[] {15.5, 17.5, 19.5}) LU_HUSKS.add(luHusk(level, -0.5, z));
    }

    private static LivingEntity luHusk(ServerLevel level, double x, double z) {
        var husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
        husk.snapTo(x, Y, z, 180F, 0F);
        husk.setNoAi(true);
        husk.setInvulnerable(true);
        husk.setSilent(true);
        husk.setPersistenceRequired();
        level.addFreshEntity(husk);
        STAND_MOBS.add(husk);
        return husk;
    }

    // fire-lu: the broken blocks (blocks: x0, y0, z0, x1, y1, z1, the far corner in), one or two boxes
    private static int[][] luBoxes(String name) {
        // the floor where the stream (20 degrees down from x -0.5, z 12.5) burns, a pit two deep; the wall where it hits and
        // the floor at its foot
        if ("fire-lu-floor".equals(name)) return new int[][] {{-3, Y - 2, 14, 1, Y - 1, 20}};
        return new int[][] {{-3, Y, 22, 1, Y + 3, 22}, {-3, Y - 2, 19, 1, Y - 1, 21}};
    }

    // the server's tick in fire-lu: its time and the lumps' (1..11 s), the fires and lumps now, the lumps after the fires
    private static void luTick(ServerLevel level) {
        String name = luScene;
        if (name == null) return;
        double t = luT;
        var server = level.getServer();
        if (t >= 1 && t < 11) {
            long[] tt = server.getTickTimesNanos();
            luTickNs += tt[Math.floorMod(server.getTickCount() - 1, tt.length)];
            luTicks++;
            luLumpNs = acup.gunfeel.fire.FireLumps.standNanos - luLumpNs0;
        } else if (t < 1) luLumpNs0 = acup.gunfeel.fire.FireLumps.standNanos;
        // the hung husk's NTM fire, each tick: grown again (a fire or a lump set it) after it was put there
        LivingEntity hung = luOutHusk;
        if (hung != null) {
            var props = com.hbm.extprop.HbmLivingProps.getData(hung);
            int f = Math.max(props.fire, props.balefire);
            if (f > luHuskLast) luHuskRaised++;
            luHuskLast = f;
            luHuskMost = Math.max(luHuskMost, f);
            if (luHuskIn < 0) luHuskIn = acup.gunfeel.fire.FireSupport.standFires(level, hung.getBoundingBox());
        }
        if (server.getTickCount() % 5 != 0) return;
        int fires = level.getEntities(ModEntities.FIRE_LINGERING.get(), e -> true).size();
        int[] n = acup.gunfeel.fire.FireLumps.standLying(level, null);
        luFires = fires;
        luLying = n[0];
        luAlone = n[2];
        if (fires > 0) luFireOut = t;
        if (n[0] > 0) luLumpOut = t;
        if (t > 3.5 && fires == 0 && luFireOut >= 0) {
            luAfterFire = Math.max(luAfterFire, n[1]);
            luAfterFireAlone = Math.max(luAfterFireAlone, n[2]);
        }
        // fire-lu-mob: at 4 s a husk on a lump lying alone
        if ("fire-lu-mob".equals(name) && t >= 4 && !luLone) {
            Vec3 at = acup.gunfeel.fire.FireLumps.standLone(level);
            if (at != null) {
                luLone = true;
                luLoneHusk = luHusk(level, at.x, at.z);
            }
        }
    }

    // the client's frame in fire-lu: the break (the server's), the box's fire before and after it; the client's lumps
    // after the fires
    private static void luFrame(Run r, double t) {
        String name = r.scene.name;
        luT = t;
        if (luFireOut >= 0 && luFires == 0 && t > luFireOut + 0.5 && t > 3.5) luClientAfter = Math.max(luClientAfter, acup.gunfeel.fire.VoxelFire.lumpsLying());
        if (!"fire-lu-floor".equals(name) && !"fire-lu-wall".equals(name)) return;
        double[] marks = {LU_BREAK - 0.2, LU_BREAK + 0.15, LU_BREAK + 0.6, LU_BREAK + 2};
        if (luLogged < marks.length && t >= marks[luLogged]) {
            luLog(r, marks[luLogged]);
            luLogged++;
        }
        if (!luBroken && t >= LU_BREAK) {
            luBroken = true;
            var server = Minecraft.getInstance().getSingleplayerServer();
            int[][] boxes = luBoxes(name);
            AABB[] over = luAabbs(name);
            server.submit(() -> {
                var air = Blocks.AIR.defaultBlockState();
                ServerLevel level = server.overworld();
                int before = 0, out0 = acup.gunfeel.fire.FireSupport.standOut;
                for (AABB a : over) before += acup.gunfeel.fire.FireSupport.standFires(level, a.inflate(0.1));
                for (int[] b : boxes) for (int x = b[0]; x <= b[3]; x++) for (int y = b[1]; y <= b[4]; y++) for (int z = b[2]; z <= b[5]; z++)
                    level.setBlock(new BlockPos(x, y, z), air, 3);
                int after = 0;
                for (AABB a : over) after += acup.gunfeel.fire.FireSupport.standFires(level, a.inflate(0.1));
                luFiresBefore = before;
                luFiresAfter = after;
                luOut = acup.gunfeel.fire.FireSupport.standOut - out0;
                Vec3 at = acup.gunfeel.fire.FireSupport.standLastOut;
                if (luOut > 0 && at != null) {
                    var husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                    husk.snapTo(at.x, at.y, at.z, 180F, 0F);
                    husk.setNoAi(true);
                    husk.setNoGravity(true);
                    husk.setInvulnerable(true);
                    husk.setSilent(true);
                    husk.setPersistenceRequired();
                    level.addFreshEntity(husk);
                    STAND_MOBS.add(husk);
                    luOutHusk = husk;
                }
            }).join();
        }
    }

    // fire-lu: the fire over the broken blocks now, the client's (cells, cubes, lumps) and the server's lumps
    private static void luLog(Run r, double at) {
        int[] c = {0, 0, 0};
        AABB[] boxes = luAabbs(r.scene.name);
        for (AABB b : boxes) {
            int[] k = acup.gunfeel.fire.VoxelFire.standIn(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
            for (int i = 0; i < 3; i++) c[i] += k[i];
        }
        var server = Minecraft.getInstance().getSingleplayerServer();
        int[] sv = server.submit(() -> {
            int[] n = new int[1];
            for (AABB b : boxes) n[0] += acup.gunfeel.fire.FireLumps.standLying(server.overworld(), b.inflate(0.1, 1.1, 0.1))[0];
            return n;
        }).join();
        int fires = server.submit(() -> {
            int n = 0;
            for (AABB b : boxes) n += acup.gunfeel.fire.FireSupport.standFires(server.overworld(), b.inflate(0.1));
            return n;
        }).join();
        GunFeel.LOGGER.info(String.format(Locale.ROOT,
                "[particlestand] lumpbreak %s %.2f cells %d cubes %d lumps %d server_lumps %d %s ntm_fires %d (at the break %d -> %d, put out %d, client %d) husk raised %d most %d in_fires %d",
                r.label(), at, c[0], c[1], c[2], sv[0], acup.gunfeel.fire.VoxelFire.lumpReport(), fires, luFiresBefore, luFiresAfter, luOut,
                acup.gunfeel.fire.VoxelFire.standOut, luHuskRaised, luHuskMost, luHuskIn));
    }

    // fire-lu: the boxes over the broken blocks, the fire's (the floor's top, the wall's face)
    private static AABB[] luAabbs(String name) {
        int[][] b = luBoxes(name);
        AABB[] a = new AABB[b.length];
        for (int i = 0; i < b.length; i++) a[i] = new AABB(b[i][0], b[i][1], b[i][2], b[i][3] + 1, b[i][4] + 1, b[i][5] + 1);
        return a;
    }

    private static void luEnd(Run r) {
        String name = r.scene.name;
        var server = Minecraft.getInstance().getSingleplayerServer();
        String mob = server.submit(() -> {
            StringBuilder b = new StringBuilder();
            for (LivingEntity h : LU_HUSKS) b.append(' ').append(acup.gunfeel.fire.StickyFuel.count(h));
            LivingEntity lone = luLoneHusk;
            return "on_husks" + b + " lone_husk " + (lone == null ? "none" : "fire " + com.hbm.extprop.HbmLivingProps.getData(lone).fire + " burning " + lone.isOnFire());
        }).join();
        double ms = luTicks == 0 ? 0 : luTickNs / 1e6 / luTicks, lumpMs = luTicks == 0 ? 0 : luLumpNs / 1e6 / luTicks;
        GunFeel.LOGGER.info(String.format(Locale.ROOT,
                "[particlestand] lumps %s ticks %d tick_ms %.3f lumps_ms %.4f shed %d landed %d stuck %d burnt %d fires_out %.2f lumps_out %.2f after_fire %d after_fire_alone %d client_after %d %s",
                r.label(), luTicks, ms, lumpMs, acup.gunfeel.fire.FireLumps.standShed, acup.gunfeel.fire.FireLumps.standLanded, acup.gunfeel.fire.FireLumps.standStuck,
                acup.gunfeel.fire.FireLumps.standBurnt, luFireOut, luLumpOut, luAfterFire, luAfterFireAlone, luClientAfter, mob));
        // napalm's lumps kept (the owner 11-20): stuck on the husks they hit and burning them, a husk on a lump lying alone
        // set on fire, none left once the fires are out
        if (r.look.equals("new") || r.look.equals("warm")) {
            if ("fire-lu-mob".equals(name)) {
                int[] m = server.submit(() -> {
                    int stuck = 0;
                    for (LivingEntity h : LU_HUSKS) if (acup.gunfeel.fire.StickyFuel.count(h) > 0) stuck++;
                    LivingEntity lone = luLoneHusk;
                    return new int[] {stuck, lone == null ? -1 : Math.max(com.hbm.extprop.HbmLivingProps.getData(lone).fire, lone.isOnFire() ? 1 : 0)};
                }).join();
                streamCheck(r, "lumps_stuck_on_husks", m[0], m[0] > 0);
                streamCheck(r, "lump_sets_husk_on_fire", m[1], m[1] > 0);
            }
            if ("fire-lu-end".equals(name))
                // the fires were there and went out, and no lump (nor one lying alone) on the server or the client after
                streamCheck(r, "lumps_out_with_fire", luAfterFire + luAfterFireAlone + luClientAfter,
                        luFireOut >= 0 && luFires == 0 && luLumpOut >= 0 && luAfterFire == 0 && luAfterFireAlone == 0 && luClientAfter == 0);
        }
        luScene = null;
    }
    // fire-lt: frames counted, blocks lit otherwise (sum), frames with any, the most in one, the most lights
    private static long ltSum;
    private static int ltFrames, ltChanged, ltMost, ltLights;
    // fire-lt: still fires' lights put out or lit while their cells stayed, the grid's changes (from 5 s); checked
    private static long ltFlick, ltGrid, ltMoved;
    private static boolean ltChecked;

    private static boolean ltStream(String name) {
        return name.startsWith("fire-lt-") && (name.endsWith("-s") || name.endsWith("-so"));
    }

    // fire-g: the glass wall's far face (0: none), the server's flame bullets seen past it (ticks)
    private static double gPlane;
    private static int gServerPast;

    // fire-g: the glass wall's blocks still there, of 65 (-1: no wall)
    private static int glassLeft() {
        if (gPlane <= 0) return -1;
        var level = Minecraft.getInstance().level;
        int n = 0;
        for (int x = -6; x <= 6; x++) for (int y = Y; y < Y + 5; y++) if (level.getBlockState(new BlockPos(x, y, (int) gPlane - 1)).is(Blocks.GLASS)) n++;
        return n;
    }

    // the server's flame bullets against the stream's arc (FireBulletFlight, what the drops fly): each from where and
    // which way it was made, ticked on (its heading as NTM made it: its spread turns it and changes its length, so each
    // gas bullet flies a few hundredths faster or slower than the stream, its mean); the most off it and the gas's rise off its straight way
    // near 5 and 10 blocks out (ARC: id → {start, heading}; ARC_OFF: {count, most off} at 5, 10; GAS_RISE: {count, sum})
    private static final Map<Integer, Vec3[]> ARC = new HashMap<>();
    private static final double[][] ARC_OFF = new double[2][2];
    private static final double[] GAS_RISE = new double[2];
    private static int ARC_SEEN;

    private static void bulletArcs(ServerLevel level) {
        if (luScene != null || !streamName.startsWith("fire-")) return;
        for (Entity e : level.getEntities(ModEntities.BULLET_MK4.get(), e -> true)) {
            if (!(e instanceof EntityBulletBaseMK4 b) || b.config == null || b.config != streamConfig) continue;
            Vec3[] at = ARC.get(b.getId());
            if (b.tickCount == 0) {
                if (at == null && b.getDeltaMovement().lengthSqr() > 1e-12) {
                    ARC.put(b.getId(), new Vec3[] {b.position(), b.getDeltaMovement()});
                    ARC_SEEN++;
                }
                continue;
            }
            if (at == null) continue;
            var flight = acup.gunfeel.fire.FireBulletFlight.of(b.config);
            double seconds = b.tickCount / 20.0, out = seconds * flight.speed() * at[1].length();
            int bin = Math.abs(out - 5) <= 1.25 ? 0 : Math.abs(out - 10) <= 1.25 ? 1 : -1;
            if (bin < 0) continue;
            Vec3 model = Vecs.mc(flight.at(Vecs.of(at[0]), Vecs.of(at[1].scale(flight.speed())), seconds));
            ARC_OFF[bin][0]++;
            ARC_OFF[bin][1] = Math.max(ARC_OFF[bin][1], model.distanceTo(b.position()));
            if (bin == 1 && flight.risingGas()) {
                GAS_RISE[0]++;
                GAS_RISE[1] += b.position().y - (at[0].y + at[1].y * seconds * flight.speed());
            }
        }
        ARC.keySet().removeIf(id -> !(level.getEntity(id) instanceof EntityBulletBaseMK4 b) || b.isRemoved());
    }

    private static void gasPast(ServerLevel level) {
        if (gPlane <= 0) return;
        for (Entity e : level.getEntities(ModEntities.BULLET_MK4.get(), e -> e.getZ() > gPlane)) gServerPast++;
    }

    // the stream's shape (VoxelFire.shapeSample) each frame while it is fired, its gun still: fire-p-<fuel>-s, fire-s-<fuel>-*
    // (the stand's thrower), fire-g
    private static void shapeFrame(Run r, double t) {
        String n = r.scene.name;
        boolean still = n.startsWith("fire-p-") && (n.endsWith("-s") || n.endsWith("-sn")) || n.startsWith("fire-s-") || n.startsWith("fire-g-");
        if (!still || t < 2 || t >= 10 || THROWERS.isEmpty()) return;
        LivingEntity th = THROWERS.get(0);
        Vec3 eye = th.getEyePosition();
        String fuel = n.startsWith("fire-g-") ? "gas" : n.split("-")[2].replaceAll("n$", "");
        acup.gunfeel.fire.VoxelFire.shapeSample(eye.x, eye.y, eye.z, th.getYRot(), th.getXRot(), acup.gunfeel.fire.VoxelFire.rampOf(fuel), gPlane);
    }

    private static void fireScene(ServerLevel level, Scene s, Run r) {
        acup.gunfeel.fire.VoxelFire.standDepth(!s.name.endsWith("nd"));
        gPlane = 0;
        gServerPast = 0;
        ARC.clear();
        ARC_SEEN = 0;
        for (double[] o : ARC_OFF) java.util.Arrays.fill(o, 0);
        java.util.Arrays.fill(GAS_RISE, 0);
        if (streamNear(s.name)) {
            Vec3 e = eye(s);
            if (s.name.endsWith("-m1")) {
                var husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                // the body's front a block from the muzzle; still, alive the whole run
                husk.snapTo(e.x - 0.28, Y, e.z + 2 + husk.getBbWidth() / 2, 180F, 0F);
                husk.setNoAi(true);
                husk.setNoGravity(true);
                husk.setInvulnerable(true);
                husk.setSilent(true);
                level.addFreshEntity(husk);
                STAND_MOBS.add(husk);
            } else {
                for (int x = -6; x <= 6; x++) for (int y = Y; y < Y + 6; y++)
                    level.setBlock(new BlockPos(x, y, 16), Blocks.STONE.defaultBlockState(), 2);
            }
            return;
        }
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), night(s.name) ? "time set midnight" : "time set noon");
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                s.name.endsWith("-rain") ? "weather rain 300" : "weather clear 300");
        if (onBase(s)) {
            baseScene(level, s);
            return;
        }
        if (demo(s.name)) {
            for (int z = -3; z <= 3; z++) for (int y = Y; y < Y + 4; y++)
                level.setBlock(BlockPos.containing(demoPoint(9, y - Y, z)), Blocks.STONE.defaultBlockState(), 2);
            return;
        }
        if (s.name.endsWith("-fence") && s.name.startsWith("fire-p-")) {
            for (int x = -5; x <= 5; x++) level.setBlock(new BlockPos(x, Y + 1, 16), Blocks.OAK_FENCE.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.FenceBlock.EAST, true).setValue(net.minecraft.world.level.block.FenceBlock.WEST, true), 2);
        }
        if (s.name.endsWith("-bars") && s.name.startsWith("fire-p-")) {
            for (int x = -5; x <= 5; x++) level.setBlock(new BlockPos(x, Y + 1, 16), Blocks.IRON_BARS.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.IronBarsBlock.EAST, true).setValue(net.minecraft.world.level.block.IronBarsBlock.WEST, true), 2);
        }
        if (s.name.endsWith("-water")) {
            for (int x = -5; x <= 5; x++) for (int y = Y; y < Y + 5; y++)
                level.setBlock(new BlockPos(x, y, 16), Blocks.WATER.defaultBlockState(), 2);
        }
        if (s.name.endsWith("-minecart") || s.name.endsWith("-boat")) {
            boolean boat = s.name.endsWith("-boat");
            Entity target = (boat ? EntityTypes.OAK_BOAT : EntityTypes.MINECART).create(level, EntitySpawnReason.COMMAND);
            target.snapTo(-0.78, Y + 1.1, 16.5, 0, 0);
            target.setNoGravity(true); target.setInvulnerable(true);
            level.addFreshEntity(target); STAND_MOBS.add(target);
        }
        // the field's floor where the burning grass goes back as it was (a run before may have left the grass)
        var floor = Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.LIME).defaultBlockState();
        for (int x = -5; x < 5; x++) for (int z = 22; z < 32; z++) level.setBlock(new BlockPos(x, Y - 1, z), floor, 2);
        if (s.name.startsWith("fire-h-")) {
            shape(level, s.name, THROWERS.get(0));
            return;
        }
        if (s.name.startsWith("fire-o-")) {
            over(level, s.name);
            return;
        }
        if (s.name.startsWith("fire-d-")) {
            acup.gunfeel.fire.VoxelFire.standFlare(s.name.endsWith("-f1") ? 1F : 2F);
            dSetUp();
            return;
        }
        if (s.name.startsWith("fire-g-")) {
            // the glass wall across the gas's way, its near face d blocks on from the eye
            int wz = (int) Math.floor(GZ - 12 + Integer.parseInt(s.name.substring(7)));
            var glass = Blocks.GLASS.defaultBlockState();
            for (int x = -6; x <= 6; x++) for (int y = Y; y < Y + 5; y++) level.setBlock(new BlockPos(x, y, wz), glass, 2);
            gPlane = wz + 1;
            return;
        }
        if (s.name.startsWith("fire-lu-")) luSetUp(level, s.name);
        if (s.name.startsWith("fire-s-") || s.name.startsWith("fire-p-") || s.name.startsWith("fire-lu-")) {
            // the stream's wall only
            var stone = Blocks.STONE.defaultBlockState();
            for (int x = -8; x <= 8; x++) for (int y = Y; y < Y + 6; y++) level.setBlock(new BlockPos(x, y, 22), stone, 2);
            return;
        }
        switch (s.name) {
            case "fire-pc", "fire-pn", "fire-pv", "fire-pvn", "fire-pt", "fire-ptn" -> {
                lingering(level, 3.5, 19.5, 6F, 2F, 2);
                lingering(level, -3.0, 18.0, 3F, 1F, 0);
            }
            case "fire-walkn", "fire-runn" -> {
                var husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                husk.snapTo(0.5 + WALK_R, Y, 18.5, 0F, 0F);
                husk.setNoAi(true);
                husk.setInvulnerable(true);
                husk.setSilent(true);
                level.addFreshEntity(husk);
                STAND_MOBS.add(husk);
                com.hbm.extprop.HbmLivingProps.getData(husk).fire = 600;
                walker = husk;
                walked = 0;
                walkTicks = "fire-runn".equals(s.name) ? RUN_TICKS : WALK_TICKS;
            }
            case "fire-glassn" -> {
                // on the left a fire behind a pane (2.5 blocks before it), on the right one before a pane (2.5 behind it)
                var glass = Blocks.STAINED_GLASS.pick(net.minecraft.world.item.DyeColor.LIGHT_BLUE).defaultBlockState();
                for (int y = Y; y < Y + 4; y++) {
                    for (int x = -7; x <= 0; x++) level.setBlock(new BlockPos(x, y, 16), glass, 2);
                    for (int x = 1; x <= 8; x++) level.setBlock(new BlockPos(x, y, 21), glass, 2);
                }
                lingering(level, -3.0, 18.5, 3F, 1F, 0);
                lingering(level, 4.5, 18.5, 3F, 1F, 0);
            }
            case "fire-turn180-many", "fire-dc-many", "fire-dc-manynd" -> {
                for (int i = 0; i < 8; i++) for (int j = 0; j < 5; j++) lingering(level, -10.0 + 3 * i, 16.5 + 3 * j, 2.5F, 1F, (i + j) % 2);
            }
            case "fire-turn90", "fire-turn180" -> {
                lingering(level, 0.5, 18.5, 3F, 1F, 0);
                lingering(level, 4.0, 19.5, 2F, 1F, 1);
                var husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                husk.snapTo(-2.5, Y, 17.5, 180F, 0F);
                husk.setNoAi(true);
                husk.setInvulnerable(true);
                husk.setSilent(true);
                husk.setPersistenceRequired();
                level.addFreshEntity(husk);
                STAND_MOBS.add(husk);
                com.hbm.extprop.HbmLivingProps.getData(husk).fire = 600;
            }
            case "fire-boom", "fire-boomn", "fire-boomh", "fire-boomhn" -> {
                lingering(level, 0.5, 18.5, 3F, 1F, 0);
                booms = 0;
                booming = true;
                boomNtm = s.name.startsWith("fire-boomh");
            }
            case "fire-sl-bn", "fire-sl-bf", "fire-sl-fn", "fire-sl-bnd", "fire-sl-fnd", "fire-ff-n", "fire-ff-d", "fire-c-n", "fire-c-d" -> {
                lingering(level, 0.5, 18.5, 3F, 1F, 0);
                slimed = false;
            }
            case "fire-lt-30", "fire-lt-60", "fire-lt-100", "fire-lt-30-s", "fire-lt-30-so", "fire-dc-lt", "fire-dc-ltnd" -> {
                int n = s.name.startsWith("fire-dc-") ? 100 : Integer.parseInt(s.name.substring(8).split("-")[0]), cols = n == 30 ? 6 : 10;
                for (int k = 0; k < n; k++) lingering(level, -13.5 + 3 * (k % cols), 14.5 + 3 * (k / cols), 1.5F, 1F, 0);
                ltSum = 0;
                ltFrames = 0;
                ltChanged = 0;
                ltMost = 0;
                ltLights = 0;
                ltFlick = 0;
                ltGrid = 0;
                ltMoved = 0;
                ltChecked = false;
                acup.gunfeel.fire.VoxelFire.standOldStreamLight(s.name.equals("fire-lt-30-so"));
            }
            case "fire-load-0", "fire-load-0n", "fire-load-15", "fire-load-30", "fire-load-60", "fire-load-100", "fire-loadbig-8", "fire-loadbig-16", "fire-loadbig-32" -> {
                boolean big = s.name.startsWith("fire-loadbig-");
                int n = s.name.equals("fire-load-0n") ? 0 : Integer.parseInt(s.name.substring(big ? 13 : 10)), cols = big ? 8 : 10;
                for (int k = 0; k < n; k++)
                    if (big) lingering(level, -24.5 + 7 * (k % cols), 14.5 + 7 * (k / cols), 6F, 1F, 0);
                    else lingering(level, -13.5 + 3 * (k % cols), 14.5 + 3 * (k / cols), 1.5F, 1F, 0);
                String[] t51 = {"hbm:t51_helmet", "hbm:t51_plate", "hbm:t51_legs", "hbm:t51_boots"};
                net.minecraft.world.entity.EquipmentSlot[] slots = {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                        net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET};
                for (int k = 0; k < 18; k++) {
                    var mob = (k < 12 ? EntityTypes.HUSK : EntityTypes.ZOMBIE).create(level, EntitySpawnReason.COMMAND);
                    mob.snapTo(-12.0 + 3 * (k % 9) + 1.5, Y, 16.0 + 6 * (k / 9) + 1.5, 180F + 20 * k, 0F);
                    mob.setNoAi(true);
                    mob.setInvulnerable(true);
                    mob.setSilent(true);
                    mob.setPersistenceRequired();
                    if (k < 12) for (int e = 0; e < 4; e++) {
                        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.parse(t51[e]));
                        mob.setItemSlot(slots[e], new net.minecraft.world.item.ItemStack(item));
                    }
                    level.addFreshEntity(mob);
                    STAND_MOBS.add(mob);
                    if (k < 12 && k % 2 == 0) com.hbm.extprop.HbmLivingProps.getData(mob).fire = 100000;
                }
                acup.gunfeel.smoke.SmokeClouds.spawn(level, new Vec3(-6.5, Y + 0.5, 20.0), new Vec3(0, 0.2, -1).normalize(), acup.gunfeel.smoke.SmokeKind.SMOKE, 1F);
                acup.gunfeel.smoke.SmokeClouds.spawn(level, new Vec3(7.5, Y + 0.5, 26.0), new Vec3(0, 0.2, 1).normalize(), acup.gunfeel.smoke.SmokeKind.SMOKE, 1F);
            }
            case "fire-smoken" -> {
                // a smoke cloud between the eye and the fire
                lingering(level, 0.5, 18.5, 3F, 1F, 0);
                acup.gunfeel.smoke.SmokeClouds.spawn(level, new Vec3(0.5, Y + 0.5, 16.0), new Vec3(0, 0.2, -1).normalize(), acup.gunfeel.smoke.SmokeKind.SMOKE, 1F);
            }
            case "fire-smokebn" -> {
                // a smoke cloud behind the fire, going away from the eye
                lingering(level, 0.5, 18.5, 3F, 1F, 0);
                acup.gunfeel.smoke.SmokeClouds.spawn(level, new Vec3(0.5, Y + 0.5, 23.0), new Vec3(0, 0.2, 1).normalize(), acup.gunfeel.smoke.SmokeKind.SMOKE, 1F);
            }
            case "fire-walln" -> {
                // a fire 2.5 blocks behind a stone wall 13 wide and 5 high, the eye 4.5 blocks before it
                var stone = Blocks.STONE.defaultBlockState();
                for (int x = -6; x <= 6; x++) for (int y = Y; y < Y + 5; y++) level.setBlock(new BlockPos(x, y, 16), stone, 2);
                lingering(level, 0.5, 18.5, 3F, 1F, 0);
            }
            case "fire-itemn" -> {
                // the fire 7 blocks before the eye; by it an iron block and a gold ingot lying, 2 blocks off; behind it a
                // stone wall with a diamond sword in an item frame; a zombie on its right
                lingering(level, 0.5, 18.5, 1.5F, 1F, 0);
                var stone = Blocks.STONE.defaultBlockState();
                for (int x = -3; x <= -1; x++) for (int y = Y; y < Y + 3; y++) level.setBlock(new BlockPos(x, y, 21), stone, 2);
                for (Object[] it : new Object[][] {{net.minecraft.world.item.Items.IRON_BLOCK, -1.0}, {net.minecraft.world.item.Items.GOLD_INGOT, 2.0}}) {
                    var item = new net.minecraft.world.entity.item.ItemEntity(level, (Double) it[1], Y, 17.0, new net.minecraft.world.item.ItemStack((net.minecraft.world.item.Item) it[0]), 0, 0, 0);
                    item.setPickUpDelay(32767);
                    item.setUnlimitedLifetime();
                    level.addFreshEntity(item);
                    STAND_MOBS.add(item);
                }
                var frame = new net.minecraft.world.entity.decoration.ItemFrame(level, new BlockPos(-2, Y + 1, 20), Direction.NORTH);
                frame.setItem(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD), false);
                level.addFreshEntity(frame);
                STAND_MOBS.add(frame);
                var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
                zombie.setPos(2.5, Y, 19.0);
                zombie.setYRot(180F);
                zombie.setYHeadRot(180F);
                zombie.setYBodyRot(180F);
                zombie.setNoAi(true);
                zombie.setSilent(true);
                zombie.setInvulnerable(true);
                level.addFreshEntity(zombie);
                STAND_MOBS.add(zombie);
            }
            case "fire-k-napalm", "fire-k-napalmn", "fire-k-diesel", "fire-k-dieseln", "fire-k-day", "fire-k-dayn" -> {
                // as fire-stick's, but it dies
                var husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                husk.snapTo(GX - 1, Y, GZ - 7, 180F, 0F);
                husk.setYBodyRot(180F);
                husk.setYHeadRot(180F);
                husk.setNoAi(true);
                husk.setSilent(true);
                level.addFreshEntity(husk);
                STAND_MOBS.add(husk);
            }
            case "fire-stick", "fire-stickn" -> {
                // in the stream's way five blocks on, facing the thrower
                var husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                husk.snapTo(GX - 1, Y, GZ - 7, 180F, 0F);
                husk.setYBodyRot(180F);
                husk.setYHeadRot(180F);
                husk.setNoAi(true);
                husk.setInvulnerable(true);
                husk.setSilent(true);
                level.addFreshEntity(husk);
                STAND_MOBS.add(husk);
            }
            case "fire-mob", "fire-mobn", "fire-van", "fire-vann" -> {
                boolean vanilla = s.name.startsWith("fire-van");
                for (int i = 0; i < 6; i++) {
                    var husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                    husk.snapTo(-5 + 2 * i + 0.5, Y, 18.5, 180F, 0F);
                    husk.setNoAi(true);
                    husk.setInvulnerable(true);
                    husk.setSilent(true);
                    level.addFreshEntity(husk);
                    STAND_MOBS.add(husk);
                    // vanilla's fire for the whole run (the husk does not burn in the sun, nor take its damage)
                    if (vanilla) {
                        husk.setRemainingFireTicks(20 * 600);
                        continue;
                    }
                    var props = com.hbm.extprop.HbmLivingProps.getData(husk);
                    switch (i) {
                        case 0, 1 -> props.fire = 600;
                        case 2, 3 -> props.phosphorus = 600;
                        case 4 -> props.balefire = 600;
                        default -> props.blackFire = 600;
                    }
                }
            }
            case "fire-nm" -> {
                List<net.minecraft.world.entity.EntityType<?>> kinds = List.of(EntityTypes.HUSK, EntityTypes.SPIDER, ModEntities.GLYPHID.get(), ModEntities.GLYPHID_BRAWLER.get(),
                        ModEntities.GLYPHID_BEHEMOTH.get(), ModEntities.CREEPER_NUCLEAR.get(), ModEntities.CYBER_CRAB.get(), ModEntities.UNDEAD_SOLDIER.get(),
                        ModEntities.MASK_MAN.get());
                double width = 0;
                for (var k : kinds) width += k.getWidth() + 1.2;
                double x = 0.5 - width / 2;
                for (var k : kinds) {
                    if (!(k.create(level, EntitySpawnReason.COMMAND) instanceof net.minecraft.world.entity.Mob m)) continue;
                    m.snapTo(x + k.getWidth() / 2 + 0.6, Y, 18.5, 180F, 0F);
                    m.setYBodyRot(180F);
                    m.setYHeadRot(180F);
                    m.setNoAi(true);
                    m.setInvulnerable(true);
                    m.setSilent(true);
                    m.setPersistenceRequired();
                    level.addFreshEntity(m);
                    STAND_MOBS.add(m);
                    com.hbm.extprop.HbmLivingProps.getData(m).fire = 600;
                    x += k.getWidth() + 1.2;
                }
            }
            case "fire-bp", "fire-bpn" -> {
                java.util.Random rnd = new java.util.Random(40);
                for (int i = 0; i < 40; i++)
                    lingering(level, -12 + rnd.nextDouble() * 24, 16 + rnd.nextDouble() * 24, rnd.nextBoolean() ? 2F : 3F, 1F, 0);
            }
            case "fire-bb", "fire-bbn" -> {
                if (!r.refused()) {
                    var grass = com.hbm.blocks.ModBlocks.BURNING_EARTH.get().defaultBlockState();
                    for (int x = -5; x < 5; x++) for (int z = 22; z < 32; z++) level.setBlock(new BlockPos(x, Y - 1, z), grass, 2);
                }
            }
            default -> {
                var stone = Blocks.STONE.defaultBlockState();
                for (int x = -8; x <= 8; x++) for (int y = Y; y < Y + 6; y++) level.setBlock(new BlockPos(x, y, 22), stone, 2);
                if (!r.refused()) {
                    var rack = Blocks.NETHERRACK.defaultBlockState();
                    for (int x = -9; x <= 0; x++) {
                        level.setBlock(new BlockPos(x, Y - 1, 19), rack, 2);
                        level.setBlock(new BlockPos(x, Y, 19), Blocks.FIRE.defaultBlockState(), 2);
                    }
                }
                lingering(level, 5.5, 17.5, 6F, 2F, 2);
            }
        }
    }

    // a burst through NTM's code: the grenade's explode (shell, filling, extras), C4's blast as its primed charge has it,
    // the shell type's onImpact on the ground, the Fat Mine's explodeVariant
    private static void burst(Scene s) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            double gap = s.what == What.WP ? 8 : 4;
            for (int i = 0; i < s.count; i++) {
                double x = GX + (s.count == 1 ? 0 : -gap * (s.count - 1) / 2 + gap * i), z = GZ;
                BlockHitResult ground = new BlockHitResult(new Vec3(x, Y, z), Direction.UP, BlockPos.containing(x, Y - 1, z), false);
                try {
                    switch (s.what) {
                        case HE, WP -> {
                            EntityGrenadeUniversal g = new EntityGrenadeUniversal(level, ItemGrenadeUniversal.make(EnumGrenadeShell.FRAG,
                                    s.what == What.HE ? EnumGrenadeFilling.HE : EnumGrenadeFilling.WP, EnumGrenadeFuze.S3));
                            g.setPos(x, Y + 0.1, z);
                            g.setDeltaMovement(Vec3.ZERO);
                            g.explode();
                        }
                        // NTM's block of C4 (block_c4, as block_semtex: ExplosionVNT 20, makeStandard) set off as its primed charge
                        case C4_BLOCK -> {
                            EntityTntNtm tnt = new EntityTntNtm(ModEntities.TNT_NTM.get(), level, x, Y, z, null, ModBlocks.BLOCK_C4.get().defaultBlockState());
                            tnt.explode();
                            tnt.discard();
                        }
                        // NTM's C4 charge (charge_c4) as its detonator sets it off
                        case C4_CHARGE -> ModBlocks.CHARGE_C4.get().explode(level, BlockPos.containing(x, Y, z), null);
                        case ARTY -> {
                            EntityArtilleryShell shell = new EntityArtilleryShell(ModEntities.ARTILLERY_SHELL.get(), level);
                            shell.setPos(x, Y + 0.5, z);
                            shell.setDeltaMovement(new Vec3(0, -2, 0));
                            ItemAmmoArty.ArtilleryShellType.EXPLOSIVE.onImpact(shell, ground);
                            shell.discard();
                        }
                        case NUKE -> {
                            Method m = BlockLandmineFat.class.getDeclaredMethod("explodeVariant", net.minecraft.world.level.Level.class, BlockPos.class);
                            m.setAccessible(true);
                            m.invoke(ModBlocks.MINE_FAT.get(), level, BlockPos.containing(x, Y, z));
                        }
                        default -> {
                        }
                    }
                } catch (Exception e) {
                    ClientSmoke.check(false, "частицы: " + s.name + ": " + e);
                }
            }
        }).join();
    }

    private static void tearDown() {
        var mc = Minecraft.getInstance();
        acup.gunfeel.fire.VoxelFire.standOldStreamLight(false);
        acup.gunfeel.fire.VoxelFire.standStream(false, null, null);
        if (demoFov != null) { mc.options.fov().set(demoFov); demoFov = null; }
        if (demoFovEffect != null) { mc.options.fovEffectScale().set(demoFovEffect); demoFovEffect = null; }
        burstShot = -1;
        Minecraft.getInstance().options.framerateLimit().set(260);
        streamLeft = 0;
        streaming = null;
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            THROWERS.forEach(t -> {
                if (!(t instanceof net.minecraft.world.entity.player.Player)) t.discard();
            });
            THROWERS.clear();
            STAND_MOBS.forEach(Entity::discard);
            STAND_MOBS.clear();
            walker = null;
            booming = false;
            acup.gunfeel.fire.FireLumps.clear();
            acup.gunfeel.fire.FireLumps.standOff = false;
            acup.gunfeel.fire.VoxelFire.standDepth(true);
            acup.gunfeel.fire.VoxelFire.standFlare(2F);
            luScene = null;
            for (var type : List.of(ModEntities.FIRE_LINGERING.get(), ModEntities.CHEMICAL.get(), ModEntities.BULLET_MK4.get(), ModEntities.NUKE_TOREX.get(),
                    ModEntities.MIST.get())) for (Entity e : level.getEntities(type, e -> true)) e.discard();
            for (Entity e : level.getEntities(EntityTypes.ITEM, e -> true)) e.discard();
            // fire-sl's slime (summoned)
            for (Entity e : level.getEntities(EntityTypes.SLIME, e -> true)) e.discard();
            SmokeClouds all = SmokeClouds.get(level);
            if (all != null) for (var c : all.clouds()) {
                all.remove(c.id);
                SmokeNet.ended(level, c);
            }
        }).join();
        purge();
        acup.gunfeel.fire.VoxelFire.clear();
    }

    // every particle gone, its Flywheel visual too (a particle cleared without being removed keeps its visual drawn)
    private static void purge() {
        var engine = Minecraft.getInstance().particleEngine;
        for (ParticleGroup<?> g : groups()) for (Particle p : queue(g)) {
            p.remove();
            if (p instanceof VisualParticle v) v.removeVisual();
        }
        engine.clearParticles();
    }

    private static Field groupsField, queueField;

    @SuppressWarnings("unchecked")
    private static Collection<ParticleGroup<?>> groups() {
        try {
            if (groupsField == null) {
                groupsField = net.minecraft.client.particle.ParticleEngine.class.getDeclaredField("particles");
                groupsField.setAccessible(true);
            }
            return new ArrayList<>(((Map<?, ParticleGroup<?>>) groupsField.get(Minecraft.getInstance().particleEngine)).values());
        } catch (Exception e) {
            ClientSmoke.check(false, "частицы: группы " + e);
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    private static Collection<Particle> queue(ParticleGroup<?> g) {
        try {
            if (queueField == null) {
                queueField = ParticleGroup.class.getDeclaredField("particles");
                queueField.setAccessible(true);
            }
            return new ArrayList<>((Collection<Particle>) queueField.get(g));
        } catch (Exception e) {
            ClientSmoke.check(false, "частицы: очередь " + e);
            return List.of();
        }
    }

    // a stream behind its thrower (fp: at its eye, an armour stand's 1.7775); the rifles from behind them (their casings in sight)
    // the stand's -Dntmgunfeel.standEyeBack=<blocks>: the scene's eye that much further back along its look (12-04: the
    // fire's LOD seen near, at 16 to 32 blocks and far)
    private static final double EYE_BACK = Double.parseDouble(System.getProperty("ntmgunfeel.standEyeBack", "0"));
    // the run's own (its tune's eye=<blocks>, 12-04: X2249 against X2250 at three distances in one stand)
    private static double eyeBack = EYE_BACK;

    private static double tuned(String tune, String key, double or) {
        if (tune != null) for (String one : tune.split(":")) if (one.startsWith(key + "=")) return Double.parseDouble(one.substring(key.length() + 1));
        return or;
    }

    private static Vec3 eye(Scene s) {
        Vec3 e = sceneEye(s);
        if (eyeBack == 0) return e;
        float yaw = yaw(s) * ((float) Math.PI / 180F), pitch = pitch(s) * ((float) Math.PI / 180F);
        Vec3 look = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        return e.subtract(look.scale(eyeBack));
    }

    private static Vec3 sceneEye(Scene s) {
        if (onBase(s)) return new Vec3(BASE[0], BASE[1] + 1.62 + (course(s.name) && !courseFar(s.name) ? 10 : 0), BASE[2]);
        if (s.name.equals("fire-p-gas-two")) return new Vec3(GX + 7, Y + 2.2, GZ - 7);
        if (demo(s.name)) return demoPoint(1.5, 3.2, 10.5);
        if (streamNear(s.name)) return new Vec3(GX - 1, Y + 1.7775, 16 - streamDistance(s.name) - 1);
        // fire-h-fb: from the side as fire-h, level with the hanging block, its floor in sight
        if (s.name.startsWith("fire-h-fb")) return new Vec3(GX + 5, Y + 3.4, GZ - 6.5);
        // fire-h-m: as fire-stick's
        if (s.name.startsWith("fire-h-m")) return new Vec3(GX + 5, Y + 1.6, GZ - 6);
        // the stream from its side, seven blocks off, level with its middle
        if (s.name.startsWith("fire-s-") && !s.fp || s.name.startsWith("fire-lu-")) return new Vec3(GX + 7, Y + 2.2, GZ - 7);
        // fire-o: from high on the near side, the row of fires and the hit in sight
        if (s.name.startsWith("fire-o-")) return new Vec3(0.5, Y + 12, 4.5);
        if (s.what == What.FIRE && !s.fp) return switch (s.name) {
            // seven blocks short of the fires, a man's eye
            case "fire-pc", "fire-pn" -> new Vec3(0.5, Y + 1.62, 11.5);
            case "fire-pv", "fire-pvn" -> new Vec3(11.5, Y + 4.5, 21.5);
            // high over the two fires, looking down at them from their near side
            case "fire-pt", "fire-ptn" -> new Vec3(0.5, Y + 11, 11.5);
            case "fire-mob", "fire-mobn", "fire-van", "fire-vann", "fire-walkn", "fire-runn" -> new Vec3(0.5, Y + 1.8, 12.5);
            case "fire-load-0n" -> new Vec3(0, Y + 1.8, 13);
            // fire-nm's row from before it, a little high
            case "fire-nm" -> new Vec3(0.5, Y + 4.5, 5.5);
            case "fire-lt-30", "fire-lt-60", "fire-lt-100", "fire-lt-30-s", "fire-lt-30-so", "fire-dc-lt", "fire-dc-ltnd" -> new Vec3(0.5, Y + 12, 6.5);
            case "fire-walln", "fire-itemn", "fire-glassn", "fire-smoken", "fire-smokebn", "fire-boom", "fire-boomn", "fire-boomh", "fire-boomhn", "fire-turn90", "fire-turn180", "fire-turn180-many", "fire-dc-many", "fire-dc-manynd",
                    "fire-sl-bn", "fire-sl-bf", "fire-sl-fn", "fire-sl-bnd", "fire-sl-fnd", "fire-ff-n", "fire-ff-d", "fire-c-n", "fire-c-d" -> new Vec3(0.5, Y + 1.62, 11.5);
            // from the side, six blocks off the husk
            case "fire-stick", "fire-stickn", "fire-k-napalm", "fire-k-napalmn", "fire-k-diesel", "fire-k-dieseln", "fire-k-day", "fire-k-dayn" -> new Vec3(GX + 5, Y + 1.6, GZ - 6);
            // fire-h: as fire-k, a little higher (the slab's and the step's tops in sight)
            case "fire-h-slab", "fire-h-stair", "fire-h-fence", "fire-h-pane", "fire-h-barrel", "fire-h-chem", "fire-h-turbine", "fire-h-diesel" -> new Vec3(GX + 5, Y + 2.4, GZ - 6);
            // over the field
            case "fire-bp", "fire-bpn", "fire-bb", "fire-bbn" -> new Vec3(0.5, Y + 7, 8.5);
            // over the thrower's right shoulder, 13 blocks from the scene's middle (0, Y + 1, 18)
            default -> new Vec3(9, Y + 4.5, 9);
        };
        if (s.fp) return new Vec3(GX - 1, Y + 1.7775, GZ - 12);
        if (s.what == What.GUNFIRE) return new Vec3(GX + 1, Y + 2.2, GZ - 17);
        return s.stream() ? new Vec3(GX, Y + 1.62, GZ - 14.5) : new Vec3(GX, Y + s.up, GZ - s.dist);
    }

    private static float yaw(Scene s) {
        if (onBase(s)) return (float) BASE[3];
        if (demo(s.name)) {
            Vec3 toward = demoPoint(3.5, 0.6, 0).subtract(sceneEye(s));
            return (float) Math.toDegrees(Math.atan2(-toward.x, toward.z));
        }
        if (s.name.equals("fire-pv") || s.name.equals("fire-pvn")) return 110F;
        // at the husk (x -0.5, z 17.5, facing the thrower) from its right side, a block further from the thrower
        if (s.name.startsWith("fire-stick") || s.name.startsWith("fire-k-") || s.name.startsWith("fire-h-")) return 99.5F;
        if (s.name.startsWith("fire-s-") && !s.fp || s.name.startsWith("fire-lu-")) return 90F;
        return s.what == What.FIRE && (s.name.equals("fire-ov") || s.name.equals("fire-on")) ? 45F : 0F;
    }

    private static float pitch(Scene s) {
        if (onBase(s)) return courseFar(s.name) ? -6F : course(s.name) ? 25F : (float) BASE[4];
        if (demo(s.name)) {
            Vec3 toward = demoPoint(3.5, 0.6, 0).subtract(sceneEye(s));
            return (float) -Math.toDegrees(Math.atan2(toward.y, toward.horizontalDistance()));
        }
        if (streamNear(s.name)) return 0F;
        if (s.name.startsWith("fire-h-fb")) return 14F;
        if (s.name.startsWith("fire-h-m")) return 6F;
        if (s.name.startsWith("fire-s-") && !s.fp || s.name.startsWith("fire-lu-")) return 8F;
        if (s.name.startsWith("fire-o-")) return 42F;
        if (s.what == What.FIRE && !s.fp) return switch (s.name) {
            case "fire-pc", "fire-pn" -> 14F;
            case "fire-pv", "fire-pvn" -> 28F;
            case "fire-pt", "fire-ptn" -> 52F;
            case "fire-mob", "fire-mobn", "fire-van", "fire-vann", "fire-walkn", "fire-runn" -> 6F;
            case "fire-load-0n" -> 8F;
            case "fire-nm" -> 13F;
            case "fire-lt-30", "fire-lt-60", "fire-lt-100", "fire-lt-30-s", "fire-lt-30-so", "fire-dc-lt", "fire-dc-ltnd" -> 38F;
            case "fire-stick", "fire-stickn", "fire-k-napalm", "fire-k-napalmn", "fire-k-diesel", "fire-k-dieseln", "fire-k-day", "fire-k-dayn" -> 6F;
            case "fire-h-slab", "fire-h-stair", "fire-h-fence", "fire-h-pane", "fire-h-barrel", "fire-h-chem", "fire-h-turbine", "fire-h-diesel" -> 18F;
            // the wall's top out of the frame
            case "fire-walln" -> 8F;
            case "fire-itemn", "fire-glassn", "fire-smoken", "fire-smokebn", "fire-boom", "fire-boomn", "fire-boomh", "fire-boomhn", "fire-turn90", "fire-turn180", "fire-turn180-many", "fire-dc-many", "fire-dc-manynd",
                    "fire-sl-bn", "fire-sl-bf", "fire-sl-fn", "fire-sl-bnd", "fire-sl-fnd", "fire-ff-n", "fire-ff-d", "fire-c-n", "fire-c-d" -> 10F;
            case "fire-bp", "fire-bpn", "fire-bb", "fire-bbn" -> 24F;
            default -> 15.4F;
        };
        if (s.fp) return s.what == What.FIRE ? 4F : 0F;
        if (s.what == What.GUNFIRE) return 12F;
        return s.stream() ? 6F : (float) Math.toDegrees(Math.atan2(s.up - 1, s.dist));
    }

    // fire-turn: the eye's turn away now (degrees)
    private static float turned;
    private static Integer demoFov;
    private static Double demoFovEffect;
    private static boolean demo(String name) { return name.startsWith("fire-p-") && name.endsWith("-demo"); }
    // Align the scene's x origin to a block face, so its wall really starts at local x = 9.
    private static Vec3 demoPoint(double x, double y, double z) { return new Vec3(Math.floor(GX) + x, Y + y, GZ + z); }

    private static void place(Scene s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 e = eye(s);
        float pitch = pitch(s);
        // (his own clouds on his base)
        if (s.what == What.FIRE && !onBase(s)) mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        mc.player.setPos(e.x, e.y - mc.player.getEyeHeight(), e.z);
        mc.player.setYRot(yaw(s) + turned);
        mc.player.setXRot(pitch + tilt);
        mc.player.yRotO = yaw(s) + turned;
        mc.player.xRotO = pitch + tilt;
        mc.player.setDeltaMovement(Vec3.ZERO);
        if (demo(s.name)) {
            if (demoFov == null) demoFov = mc.options.fov().get();
            if (demoFovEffect == null) demoFovEffect = mc.options.fovEffectScale().get();
            // Minecraft's FOV option is vertical, as the demo's PerspectiveCamera(60).
            mc.options.fov().set(60);
            mc.options.fovEffectScale().set(0.0);
            // The stand's spectator player flies at the camera, while a world entity fires.
            mc.player.getAbilities().flying = true;
            mc.player.setYHeadRot(yaw(s));
            mc.player.yHeadRotO = yaw(s);
            mc.setCameraEntity(mc.player);
        } else if (demoFov != null) {
            mc.options.fov().set(demoFov); demoFov = null;
            mc.options.fovEffectScale().set(demoFovEffect); demoFovEffect = null;
        }
    }

    /** RenderFrameEvent.Post: the frame's GPU timestamp pair closed. */
    static void frameEnd() {
        gpuEnd(GPU_FRAME);
    }

    // -PparticleHitch: the long frames' stacks (HitchSampler), hitch.tsv
    private static final boolean HITCH = Boolean.getBoolean("ntmgunfeel.particleHitch");

    static void frame() {
        long now = System.nanoTime();
        if (HITCH) HitchSampler.frame(DIR, now, run < RUNS.size() ? RUNS.get(run).label() + "-p" + phase : "end", (now - startedAt) / 1e9 - PRE);
        long dt = now - last;
        last = now;
        long cpuNow = MX.getCurrentThreadCpuTime();
        long dcpu = cpuNow - lastCpu;
        lastCpu = cpuNow;
        if (cur != null) {
            (wasHidden ? cur.hidden : cur.drawn).add(dt);
            (wasHidden ? cur.hiddenCpu : cur.drawnCpu).add(dcpu);
        }
        gpuFrame(cur, wasHidden);
        gpuBegin(GPU_FRAME);
        if (run >= RUNS.size()) return;
        Run r = RUNS.get(run);
        eyeBack = tuned(r.tune, "eye", EYE_BACK);
        double t = (now - startedAt) / 1e9 - PRE;
        // fire-turn: the eye turned away from 6 s to 9 s
        turned = phase == 2 && r.scene.name.startsWith("fire-turn") && t >= 6 && t < 9 ? Float.parseFloat(r.scene.name.substring("fire-turn".length()).split("-")[0]) : 0F;
        // fire-p-*-w: the gun swung 30 degrees each side once a second
        if (r.scene.name.startsWith("fire-p-") && (r.scene.name.endsWith("-w") || r.scene.name.endsWith("-wn"))) turned = (float) (30 * Math.sin(2 * Math.PI * Math.max(0, t)));
        // fire-lt-30-s, -so: the stream swung 25 degrees each side over the fires every 2 s
        if (ltStream(r.scene.name)) turned = (float) (25 * Math.sin(Math.PI * Math.max(0, t)));
        if (course(r.scene.name)) turned = courseFar(r.scene.name) ? (float) (20 * Math.sin(2 * Math.PI * t / 8)) : (float) (360 * t / 8);
        if (courseF9(r.scene.name) && phase == 2) {
            int due = t < 10 ? 0 : Math.min(5, (int) (t / 10));
            while (f9Pressed < due) {
                acup.gunfeel.fire.VoxelFire.toggleLook();
                f9Pressed++;
            }
        } else f9Pressed = 0;
        // fire-d: the stream swung over the ground, then the Daybreaker's aim held on the spot
        tilt = 0F;
        if (r.scene.name.startsWith("fire-p-") && r.scene.name.endsWith("-lob")) tilt = -40F - pitch(r.scene);
        if (r.scene.name.startsWith("fire-d-")) {
            boolean spraying = t < D_STREAM / 20.0 + 0.3;
            double u = Math.max(0, t);
            turned = spraying ? (float) (20 * Math.sin(2 * Math.PI * 0.4 * u)) : 0F;
            tilt = (spraying ? dStreamPitch + (float) (4 * Math.sin(2 * Math.PI * 1.1 * u)) : dShellPitch) - pitch(r.scene);
        }
        place(r.scene);
        acup.gunfeel.fire.VoxelFire.standStream(phase == 2 && streamLeft > 0 && (r.scene.name.startsWith("fire-p-") || r.scene.name.startsWith("fire-g-")
                || r.scene.name.startsWith("fire-d-") || ltStream(r.scene.name) || course(r.scene.name) && courseWait <= 0) && !r.scene.name.endsWith("-two") && !demo(r.scene.name), streamConfig, null);
        acup.gunfeel.fire.VoxelFire.standBulletsAtMuzzle(demo(r.scene.name));
        // its bullets made at the offsets of the throwers' shots (FLAMER, FIRE)
        acup.gunfeel.fire.VoxelFire.standBulletOffset(FP ? new Vec3(-0.25, -0.0625, 0.75) : new Vec3(0, -0.25, 0.5));
        switch (phase) {
            case 0 -> {
                var server = Minecraft.getInstance().getSingleplayerServer();
                Vec3 e = eye(r.scene);
                float pitch = pitch(r.scene);
                server.submit(() -> {
                    var sp = server.getPlayerList().getPlayers().getFirst();
                    sp.teleportTo(server.overworld(), e.x, e.y - sp.getEyeHeight(), e.z, Set.of(), yaw(r.scene), pitch, false);
                }).join();
                // the last run's clouds gone from the client before the next begins
                SmokeClouds known = SmokeClient.current();
                if (known != null && !known.clouds().isEmpty() || now < warmUntil) return;
                // the warm-up draws the new look, unmeasured
                acup.gunfeel.fire.VoxelFire.look = "warm".equals(r.look) ? "new" : r.look;
                acup.gunfeel.fire.VoxelFire.light = r.light;
                acup.gunfeel.fire.FireTuneCheck.standTune(r.tune);
                acup.gunfeel.fire.VoxelFire.clear();
                setUp(r);
                purge();
                CENSUS.clear();
                adds = 0;
                refuse = r.refused();
                trial = r.trial();
                BASE_SIZE.clear();
                shot = 0;
                shotLeft = 0;
                holeStep = 0;
                probeStep = 0;
                frameNo = 0;
                streamFrame = 0;
                streamWritten = false;
                window = 0;
                sampled = 0;
                dripReset();
                startedAt = now;
                phase = 1;
            }
            case 1 -> {
                if (window == 0 && t >= -1.2) open("before", -1.2, 0);
                if (t < 0) break;
                close(r);
                if (r.scene.stream()) {
                    FP = r.scene.fp;
                    streamLeft = r.scene.name.startsWith("fire-stick") || r.scene.name.startsWith("fire-k-") || r.scene.name.startsWith("fire-h-") ? STICK_TICKS
                            : r.scene.name.startsWith("fire-d-") ? (r.scene.name.equals("fire-d-day") ? 0 : D_STREAM)
                            : LU_SHORT.contains(r.scene.name) ? 60 : courseLong(r.scene.name) ? 1200 : STREAM_TICKS;
                    streaming = r.scene.what;
                    streamConfig = streamConfig(r.scene.name);
                    streamName = r.scene.name;
                    courseWait = course(r.scene.name) ? COURSE_WAIT : 0;
                } else burst(r.scene);
                phase = 2;
            }
            case 2 -> {
                if (r.scene.what == What.FIRE) dripFrame();
                // fire-d: the fourth and fifth shells' flare a window of its own (the frame's cost at its peak)
                boolean dPeak = r.scene.name.startsWith("fire-d-"), crs = course(r.scene.name);
                double[][] w = dPeak ? new double[][] {{2, D_AT + 3}, {D_AT + 3, D_AT + 5.5}, {D_AT + 5.5, 15}}
                        : crs && courseF9(r.scene.name) ? new double[][] {{0, 4}, {5, 10}, {11, 20}, {21, 30}, {31, 40}, {41, 50}, {51, 64}, {64, 74}, {74, 84}}
                        : crs && courseLong(r.scene.name) ? new double[][] {{0, 4}, {5, 20}, {20, 35}, {35, 50}, {50, 64}, {64, 74}, {74, 84}}
                        : crs ? new double[][] {{0, 4}, {5, 14}, {14, 19}}
                        : r.scene.stream() ? new double[][] {{2, 10}, {10, 15}} : new double[][] {{0, 3}, {3, 12}};
                String[] names = dPeak ? new String[] {"stream", "peak", "after"} : crs && courseF9(r.scene.name) ? new String[] {"fly", "s1-new", "s2-ntm", "s3-new", "s4-ntm", "s5-new", "s6-ntm", "after", "after2"}
                        : crs && courseLong(r.scene.name) ? new String[] {"fly", "stream", "stream2", "stream3", "stream4", "after", "after2"}
                        : crs ? new String[] {"fly", "stream", "after"} : r.scene.stream() ? new String[] {"stream", "after"} : new String[] {"0-3s", "3-12s"};
                if (cur != null && t >= cur.to) close(r);
                if (cur == null && window - 1 < w.length && t >= w[window - 1][0]) open(names[window - 1], w[window - 1][0], w[window - 1][1]);
                if (r.scene.what == What.FIRE) {
                    streamMeasure(r, t);
                    fireFrame(r, t);
                    shapeFrame(r, t);
                }
                if (r.scene.name.startsWith("fire-o-")) {
                    if (!r.scene.name.endsWith("s") && !overShot && t >= OVER_AT) {
                        overShot = true;
                        overShoot(r.scene.name);
                    }
                    overMarks(r, t);
                }
                if (r.scene.name.startsWith("fire-d-")) {
                    dShoot(r, t);
                    dMarks(r, t);
                }
                if (r.scene.name.startsWith("fire-lt-") && t >= 4.5 && t < 12) {
                    long[] fl = acup.gunfeel.fire.VoxelFire.standLightFlicker();
                    if (t >= 5) {
                        ltFlick += fl[0];
                        ltGrid += fl[1];
                        ltMoved += fl[2];
                    }
                    int c = acup.gunfeel.fire.VoxelFire.lightFieldChanges(-20, 8, 20, 48, Y);
                    if (t >= 5 && c >= 0) {
                        ltFrames++;
                        ltSum += c;
                        if (c > 0) ltChanged++;
                        ltMost = Math.max(ltMost, c);
                        ltLights = Math.max(ltLights, acup.gunfeel.fire.VoxelFire.lightsLast);
                    }
                }
                // the still fires' lights do not flicker (from 5 s to 12 s: none put out or lit while its fire stays)
                if (r.scene.name.startsWith("fire-lt-") && t >= 12 && !ltChecked && (r.look.equals("new") || r.look.equals("warm"))) {
                    ltChecked = true;
                    streamCheck(r, "light_still_flicker", ltFlick, ltFlick == 0);
                    streamCheck(r, "light_grid_changes", ltGrid, ltGrid == 0);
                    streamCheck(r, "light_still_moved", ltMoved, ltMoved == 0);
                }
                if (r.scene.name.startsWith("fire-lu-")) luFrame(r, t);
                if (r.scene.name.startsWith("fire-ff-") && !slimed && t >= 4) {
                    slimed = true;
                    var server = Minecraft.getInstance().getSingleplayerServer();
                    server.submit(() -> lingering(server.overworld(), 0.5, 25.5, 3F, 1F, 0));
                }
                if (r.scene.name.startsWith("fire-sl-") && !slimed && t >= 4) {
                    slimed = true;
                    String n = r.scene.name;
                    double z = n.startsWith("fire-sl-bf") ? 27.0 : n.startsWith("fire-sl-b") ? 21.0 : 15.5;
                    var server = Minecraft.getInstance().getSingleplayerServer();
                    server.submit(() -> server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                            String.format(Locale.ROOT, "summon minecraft:slime 0.5 %d %.1f {Size:3,NoAI:1b,Invulnerable:1b,Silent:1b,Rotation:[180f,0f]}", Y, z)));
                }
                double[] at = r.scene.stream() ? new double[] {6} : new double[] {1, 5};
                if (!r.refused() && sampled < at.length && t >= at[sampled]) live(r, at[sampled++]);
                double[] shots = shots(r);
                // the fire scenes' X shot too: the frame with no fire, what the others are measured against (vox_shots.py)
                if (r.round == 0 && (!r.refused() || r.scene.what == What.FIRE) && shotLeft == 0 && shot < shots.length && t >= shots[shot]) shotLeft = 3;
                if (r.scene.what == What.GUNFIRE && r.mode == Mode.N) hole(r, t);
                if (r.scene.what == What.WP && r.mode == Mode.N) probe(r, t);
                if (t >= r.scene.end() && !((r.scene.name.startsWith("fire-p-") || r.scene.name.startsWith("fire-s-")) && streamFrame < STREAM_FRAMES)) {
                    if (cur != null) close(r);
                    if (r.scene.name.startsWith("fire-lu-")) luEnd(r);
                    if (r.scene.what == What.FIRE) dripEnd(r);
                    censusRows(r);
                    write();
                    tearDown();
                    refuse = false;
                    trial = "";
                    hide = false;
                    run++;
                    phase = 0;
                    if (run >= RUNS.size()) done();
                }
            }
            default -> {
            }
        }
        // a shot: the drawing on for 3 frames, the second of them shot (the frame before this one, drawn)
        if (shotLeft > 0 && --shotLeft == 1) {
            double[] shots = shots(r);
            shoot(r, shots[shot++]);
        }
        // the gas's burst: 60 frames on end, each drawn (at 60 a second, as a player's game), from BURST_AT
        if (phase == 2 && r.round == 0 && r.scene.name.startsWith("fire-p-gas-") && burstShot < 0 && t >= BURST_AT && t < BURST_AT + 0.5) {
            burstShot = 0;
            Minecraft.getInstance().options.framerateLimit().set(60);
        } else if (burstShot >= 0 && burstShot < BURST) {
            if (!wasHidden) burst(r, burstShot++, t, dt);
            if (burstShot == BURST) Minecraft.getInstance().options.framerateLimit().set(260);
        }
        boolean consecutive = phase == 2 && (r.scene.name.startsWith("fire-p-") || r.scene.name.startsWith("fire-s-")) && STREAM_FRAMES > 0 && t >= STREAM_FRAMES_AT && streamFrame < STREAM_FRAMES;
        if (consecutive && !wasHidden) streamScreenshot(r, streamFrame++);
        // N and T: the drawing off every other 32 frames
        wasHidden = hide;
        hide = !NO_HIDE && phase != 0 && !r.refused() && shotLeft == 0 && !r.scene.name.startsWith("fire-p-") && !consecutive && !(burstShot >= 0 && burstShot < BURST) && (frameNo++ / 32) % 2 == 1;
        acup.gunfeel.fire.VoxelFire.skip = hide;
    }

    // the fire scene's frame: VoxelFire's own numbers into the window
    private static void fireFrame(Run r, double t) {
        Acc a = cur;
        if (a == null || wasHidden) return;
        a.fireBuildNs += acup.gunfeel.fire.VoxelFire.buildNs;
        a.fireInst += acup.gunfeel.fire.VoxelFire.cubesLast;
        a.fireCells += acup.gunfeel.fire.VoxelFire.cellsLast;
        a.ldlLive += acup.gunfeel.fire.VoxelFire.ldlLive();
        a.fireLights += acup.gunfeel.fire.VoxelFire.lightsLast;
        a.fireMobs += acup.gunfeel.fire.VoxelFire.mobsLast;
        a.fireModel += acup.gunfeel.fire.VoxelFire.modelLast;
        a.fireFrames++;
        int ch = acup.gunfeel.fire.VoxelFire.ldlChanges();
        if (a.ldlChanges0 < 0) a.ldlChanges0 = ch;
        a.ldlChanges1 = ch;
        long mk = acup.gunfeel.fire.VoxelFire.lightMarks(), rb = acup.gunfeel.fire.VoxelFire.rebuilds();
        if (a.marks0 < 0) a.marks0 = mk;
        a.marks1 = mk;
        if (a.rebuilds0 < 0) a.rebuilds0 = rb;
        a.rebuilds1 = rb;
    }

    // when a run is shot in its first round: the fire scenes the stream at 6 s and the fire left after it at 12.5 s
    private static double[] shots(Run r) {
        // fire-stick: while the napalm is sprayed and five seconds after (the lumps burning on, NTM's own fire 5 s)
        if (r.scene.name.startsWith("fire-stick")) return new double[] {1.5, 7};
        // fire-k: the body's fire a second after it died, and what is left
        if (r.scene.name.startsWith("fire-k-")) return new double[] {2.5, 8};
        // fire-h: the stream on the shape, its fire burnt up after it
        if (r.scene.name.startsWith("fire-h-")) return new double[] {1.5, 3.5};
        // fire-turn: settled before the eye turns away (at 6 s), turned away (8.5 s: nothing made behind it), on its
        // return (it turns back at the 9 s tick: 9.06 s is a frame or two after), a quarter of a second and a second after
        if (r.scene.name.startsWith("fire-turn")) return new double[] {5.9, 8.5, 9.06, 9.25, 10.0};
        // fire-o: the shell's fireball, its fire burning a while after
        if (r.scene.name.startsWith("fire-o-")) return new double[] {OVER_AT + 0.3, OVER_AT + 3};
        // fire-lu: before the break and after it (a frame or two, half a second, two seconds); fire-lu-end: burning, going
        // out, out
        if ("fire-lu-floor".equals(r.scene.name) || "fire-lu-wall".equals(r.scene.name)) return new double[] {LU_BREAK - 0.2, LU_BREAK + 0.15, LU_BREAK + 0.6, LU_BREAK + 2};
        if ("fire-lu-end".equals(r.scene.name)) return new double[] {2.5, 9, 14, 17};
        if ("fire-lu-mob".equals(r.scene.name)) return new double[] {3, 6};
        if (r.scene.name.startsWith("fire-lu-")) return new double[] {6};
        // fire-sl: the fire alone, then the slime with it
        if (r.scene.name.startsWith("fire-sl-") || r.scene.name.startsWith("fire-ff-") || r.scene.name.startsWith("fire-c-")) return new double[] {3, 5, 6};
        // fire-d: before and after the first shell, the fourth and the fifth (the spot's fires at their most)
        if (r.scene.name.startsWith("fire-d-")) return new double[] {D_AT - 0.1, D_AT + 0.6, D_AT + 2.9, D_AT + 3.6, D_AT + 3.9, D_AT + 4.6};
        if (r.scene.what == What.FIRE) return "warm".equals(r.look) ? new double[0] : new double[] {6, 12.5};
        return r.scene.stream() ? new double[] {6} : new double[] {0.5, 2};
    }

    private static int shot, shotLeft;

    // the rifles' casings lying 1.5 s after the last round (asleep, with MixinCasingSleep): the floor's top under them
    // taken away, 1.5 s on every one of them a block lower
    private static final Map<Particle, Double> LYING = new IdentityHashMap<>();
    private static int holeStep;

    private static void hole(Run r, double t) {
        if (holeStep == 0 && t >= 11.5) {
            holeStep = 1;
            LYING.clear();
            int asleep = 0;
            for (ParticleGroup<?> g : groups()) for (Particle p : queue(g)) {
                if (!(p instanceof com.hbm.particle.ParticleSpentCasing) || !p.isAlive()) continue;
                Vec3 c = p.getBoundingBox().getCenter();
                if (Math.abs(c.x - GX) > 6 || c.z < GZ - 13 || c.z > GZ - 6 || c.y > Y + 0.2) continue;
                LYING.put(p, p.getBoundingBox().minY);
                if (p instanceof SleepingCasing sc && sc.gunfeel$asleep()) asleep++;
            }
            GunFeel.LOGGER.info("[particlestand] {} гильз на полу у стрелков, спят {}", LYING.size(), asleep);
            var server = Minecraft.getInstance().getSingleplayerServer();
            server.submit(() -> {
                var air = Blocks.AIR.defaultBlockState();
                for (int x = (int) GX - 7; x <= (int) GX + 7; x++) for (int z = (int) GZ - 14; z <= (int) GZ - 5; z++)
                    server.overworld().setBlock(new BlockPos(x, Y - 1, z), air, 2);
            }).join();
        }
        if (holeStep == 1 && t >= 13) {
            holeStep = 2;
            int fell = 0, gone = 0;
            for (var e : LYING.entrySet()) {
                if (!e.getKey().isAlive()) gone++;
                else if (e.getKey().getBoundingBox().minY < e.getValue() - 0.9) fell++;
            }
            ClientSmoke.check(LYING.size() - gone > 0 && fell == LYING.size() - gone,
                    "частицы: " + r.label() + " гильз на полу " + LYING.size() + ", упали в яму " + fell + ", исчезли " + gone);
            LYING.clear();
        }
    }

    // the phosphorus' sparks smoke none (MixinLavaTrail): by 12 s sparks and no smoke; then PROBE lava sparks not the
    // phosphorus' at the burst, and by 14 s smoke of theirs
    private static final int PROBE = 20;
    private static int probeStep;
    private static long smokeAt;

    private static void probe(Run r, double t) {
        if (probeStep == 0 && t >= 12) {
            probeStep = 1;
            long sparks = made("net.minecraft.client.particle.LavaParticle");
            smokeAt = made("net.minecraft.client.particle.SmokeParticle");
            ClientSmoke.check(sparks > 0 && smokeAt == 0, "частицы: " + r.label() + " искр фосфора " + sparks + ", дыма " + smokeAt + " (ни одного)");
            var level = Minecraft.getInstance().level;
            for (int i = 0; i < PROBE; i++)
                level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA, GX - 1 + i * 0.1, Y + 0.1, GZ, 0, 0, 0);
        }
        if (probeStep == 1 && t >= 14) {
            probeStep = 2;
            long smoke = made("net.minecraft.client.particle.SmokeParticle") - smokeAt;
            ClientSmoke.check(smoke > 0, "частицы: " + r.label() + " " + PROBE + " искр лавы не фосфора, их дыма " + smoke + " (есть)");
        }
    }

    // particles of a class added this run
    private static long made(String cls) {
        long[] c = CENSUS.get(cls);
        return c == null ? 0 : c[0];
    }

    /** The gas's burst (fire-p-gas-*): from BURST_AT, BURST frames on end; the next of them to shoot (-1: none yet). */
    private static final double BURST_AT = 4.0;
    private static final int BURST = 60;
    private static final int STREAM_FRAMES = Math.max(0, Integer.getInteger("ntmgunfeel.streamFrames", 0));
    private static final double STREAM_FRAMES_AT = Math.max(0, Double.parseDouble(System.getProperty("ntmgunfeel.streamFramesAt", "2")));
    private static int streamFrame;
    private static boolean streamWritten;
    private static final List<String> STREAM_ROWS = new ArrayList<>(List.of(acup.gunfeel.fire.FireStreamProbe.HEADER));

    private static boolean streamNear(String n) {
        return n.startsWith("fire-p-") && n.matches(".*-(w(05|[1-5])|m1)$");
    }
    private static double streamDistance(String n) {
        String v = n.substring(n.lastIndexOf('-') + 2);
        return v.equals("05") ? 0.5 : Double.parseDouble(v);
    }
    private static void streamMeasure(Run r, double t) {
        if ((!r.scene.name.startsWith("fire-p-") && !r.scene.name.startsWith("fire-g-")) || streamWritten) return;
        var c = acup.gunfeel.fire.FireStreamProbe.capture;
        if (c == null) {
            if (t < 2 || t >= 10) return;
            c = new acup.gunfeel.fire.FireStreamProbe.Capture();
            acup.gunfeel.fire.FireStreamProbe.capture = c;
        }
        var mc = Minecraft.getInstance();
        Vec3 dir = mc.player.getViewVector(1F), right = new Vec3(-dir.z, 0, dir.x).normalize();
        Vec3 muzzle = GunAtWall.drawnMuzzleWorld();
        if (muzzle == null) muzzle = mc.player.getEyePosition().add(dir).add(right.scale(0.28)).add(0, -0.32, 0);
        if (demo(r.scene.name)) {
            muzzle = demoPoint(-2.15, 1.2, 0);
            dir = new Vec3(Math.cos(Math.toRadians(5)), Math.sin(Math.toRadians(5)), 0);
        }
        c.geometry(muzzle.x, muzzle.y, muzzle.z, dir.x, dir.y, dir.z, streamNear(r.scene.name) ? streamDistance(r.scene.name) : demo(r.scene.name) ? 11.15 : 8);
        if (t < 10) return;
        STREAM_ROWS.add(r.scene.name + "\t" + r.variant() + "-r" + r.round + "\t" + c.summary().tsv() + "\t-\tNaN\t-");
        streamChecks(r, c);
        // the server's bullets fly the stream's arc (to the hundredth of a block), the gas's rising as the demo's (4.5 (t −
        // 0.12)² at 20 b/s: 0.65 block 10 blocks out)
        if (r.look.equals("new") || r.look.equals("warm")) {
            // the server's bullets seen as they were made (none: the check above would say nothing)
            if (streamName.startsWith("fire-p-") && luScene == null) streamCheck(r, "bullets_on_arc_seen", ARC_SEEN, ARC_SEEN > 0);
            for (int i = 0; i < 2; i++) if (ARC_OFF[i][0] >= 5) streamCheck(r, "bullets_on_arc_" + (i == 0 ? 5 : 10), ARC_OFF[i][1], ARC_OFF[i][1] <= 0.01);
            // lobbed: the lumps falling off it lie on blocks, none in the air
            if (streamName.endsWith("-lob")) {
                long[] fell = acup.gunfeel.fire.VoxelFire.standFallLanded();
                streamCheck(r, "lobbed_lumps_in_air", fell[1], fell[0] > 0 && fell[1] == 0);
            }
            if (GAS_RISE[0] >= 5) {
                double rise = GAS_RISE[1] / GAS_RISE[0];
                streamCheck(r, "gas_rises_10", rise, Math.abs(rise - 4.5 * 0.38 * 0.38) <= 0.1);
            }
        }
        // the stream goes where the bullets fly: they lie about its line (their spread both ways) near 5, 10, 20 blocks
        if (r.look.equals("new") || r.look.equals("warm")) for (int i = 0; i < acup.gunfeel.fire.FireStreamProbe.FOLLOW_AT.length; i++) {
            double[] f = c.follow(i);
            if (f[0] < 20) continue;
            double off = Math.sqrt(f[1] * f[1] + f[2] * f[2]);
            GunFeel.LOGGER.info(String.format(Locale.ROOT, "[particlestand] follow %s at %d: bullets %.0f, off the stream aside %.3f up %.3f, |off| %.3f",
                    r.label(), acup.gunfeel.fire.FireStreamProbe.FOLLOW_AT[i], f[0], f[1], f[2], f[3]));
            streamCheck(r, "drops_follow_bullet_" + acup.gunfeel.fire.FireStreamProbe.FOLLOW_AT[i], off, off <= 0.15);
        }
        try { Files.write(Path.of(DIR, "stream.tsv"), STREAM_ROWS); }
        catch (Exception e) { GunFeel.LOGGER.error("[particlestand] stream.tsv", e); }
        acup.gunfeel.fire.FireStreamProbe.capture = null;
        streamWritten = true;
    }

    private static void streamCheck(Run r, String name, double value, boolean ok) {
        STREAM_ROWS.add(r.scene.name + "\t" + r.variant() + "-r" + r.round + "\t"
                + String.join("\t", java.util.Collections.nCopies(16, "NaN")) + "\t" + name + "\t" + value + "\t" + (ok ? "OK" : "FAIL"));
        ClientSmoke.check(ok, r.label() + " " + name + " " + value);
        try { Files.write(Path.of(DIR, "stream.tsv"), STREAM_ROWS); }
        catch (Exception e) { GunFeel.LOGGER.error("[particlestand] stream.tsv", e); }
    }

    private static void streamChecks(Run r, acup.gunfeel.fire.FireStreamProbe.Capture c) {
        if (!r.look.equals("new") && !r.look.equals("warm")) return;
        String name = r.scene.name;
        long past = c.frames.stream().flatMap(f -> f.cubes().stream()).filter(d -> d.position().z() > 17.6).count();
        if (name.startsWith("fire-g-")) {
            long crossed = c.frames.stream().mapToLong(f -> f.cubes().stream().filter(d -> d.position().z() > gPlane + 0.05).count()
                    + f.tongues().stream().filter(p -> p.z() > gPlane + 0.05).count()).sum();
            boolean emitted = c.summary().dropsPerSecond() > 0 && c.frames.stream().anyMatch(f -> !f.cubes().isEmpty());
            streamCheck(r, "gas_glass_no_crossing", crossed, crossed == 0 && emitted && glassLeft() > 0);
        }
        for (String target : new String[] {"fence", "bars", "minecart", "boat"}) if (name.endsWith("-" + target))
            streamCheck(r, "passes_" + target, past, past > 0);
        if (name.endsWith("-water")) {
            long crossed = c.frames.stream().flatMap(f -> f.cubes().stream()).filter(d -> d.position().z() > 17.05).count();
            streamCheck(r, "napalm_water_out", crossed, crossed == 0 && c.summary().dropsPerSecond() > 0);
        }
        if (name.endsWith("-rain")) {
            long alive = c.frames.stream().mapToLong(f -> f.cubes().size()).sum();
            boolean raining = Minecraft.getInstance().level.isRainingAt(BlockPos.containing(Minecraft.getInstance().player.getEyePosition()));
            streamCheck(r, "napalm_rain_flies", alive, alive > 0 && raining);
            // lying napalm goes out in the rain: none left lying at the scene's end (the server's lumps)
            var server = Minecraft.getInstance().getSingleplayerServer();
            int lying = server == null ? -1 : acup.gunfeel.fire.FireLumps.standLying(server.overworld(), null)[0];
            streamCheck(r, "napalm_rain_lying_out", lying, lying == 0 && raining);
        }
        if (name.endsWith("-two")) {
            Map<Integer, Long> owners = new java.util.HashMap<>();
            Map<Integer, acup.gunfeel.fire.FireStreamProbe.Position> muzzles = new java.util.HashMap<>();
            for (var f : c.frames) for (var d : f.cubes()) {
                owners.merge(d.owner(), 1L, Long::sum);
                if (d.age() <= f.dt()) muzzles.put(d.owner(), d.position());
            }
            long minimum = owners.values().stream().mapToLong(Long::longValue).min().orElse(0);
            double separation = 0;
            if (muzzles.size() >= 2) {
                var a = muzzles.values().iterator(); var p = a.next(); var q = a.next();
                separation = Math.sqrt(Math.pow(p.x() - q.x(), 2) + Math.pow(p.y() - q.y(), 2) + Math.pow(p.z() - q.z(), 2));
            }
            streamCheck(r, "two_shooters_drops_each", minimum, owners.size() == 2 && minimum > 0);
            streamCheck(r, "two_muzzles_distance", separation, separation > 1);
        }
    }

    private static void streamScreenshot(Run r, int i) {
        Path file = Path.of(DIR, "frames", r.scene.name, String.format(Locale.ROOT, "%s-r%d-%05d.png", r.variant(), r.round, i));
        net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            var copy = new com.mojang.blaze3d.platform.NativeImage(image.getWidth(), image.getHeight(), false);
            try (image) { copy.copyFrom(image); }
            BURST_IO.execute(() -> {
                try (copy) { Files.createDirectories(file.getParent()); copy.writeToFile(file); }
                catch (Exception e) { GunFeel.LOGGER.error("[particlestand] {}", file, e); }
            });
        });
    }
    private static int burstShot = -1;
    private static final java.util.concurrent.ExecutorService BURST_IO = java.util.concurrent.Executors.newSingleThreadExecutor(k -> {
        Thread th = new Thread(k, "particlestand-burst");
        th.setDaemon(true);
        return th;
    });

    // a frame of the burst (the one drawn before this one): <dir>/shots/<scene>-<variant>-burst-NN.png, written off the
    // render thread (a PNG's writing takes longer than a frame); the frame's time, the stream's cubes across it
    private static void burst(Run r, int i, double t, long dt) {
        Path file = Path.of(DIR, "shots", String.format(Locale.ROOT, "%s-%s-burst-%02d.png", r.scene.name, r.variant(), i));
        String slices = "";
        if (!THROWERS.isEmpty()) {
            LivingEntity th = THROWERS.get(0);
            Vec3 eye = th.getEyePosition();
            slices = acup.gunfeel.fire.VoxelFire.sliceSample(eye.x, eye.y, eye.z, th.getYRot(), th.getXRot(), acup.gunfeel.fire.VoxelFire.rampOf("gas"));
            // the gas's side view every half block (the owner 11-23: «первые пару метров с подъёмом, потом вниз, потом вверх»)
            GunFeel.LOGGER.info("[particlestand] profile {} {} {}", r.scene.name, r.variant(),
                    acup.gunfeel.fire.VoxelFire.profileSample(eye.x, eye.y, eye.z, th.getYRot(), th.getXRot(), acup.gunfeel.fire.VoxelFire.rampOf("gas")));
        }
        GunFeel.LOGGER.info(String.format(Locale.ROOT, "[particlestand] burst %s %02d t %.4f dt_ms %.2f cubes %d slices %s", file.getFileName(), i, t, dt / 1e6,
                acup.gunfeel.fire.VoxelFire.cubesLast, slices));
        net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            com.mojang.blaze3d.platform.NativeImage copy = new com.mojang.blaze3d.platform.NativeImage(image.getWidth(), image.getHeight(), false);
            try (image) {
                copy.copyFrom(image);
            }
            BURST_IO.execute(() -> {
                try (copy) {
                    Files.createDirectories(file.getParent());
                    copy.writeToFile(file);
                } catch (Exception e) {
                    GunFeel.LOGGER.error("[particlestand] {}", file, e);
                }
            });
        });
    }

    private static void shoot(Run r, double at) {
        // the fire scenes': <dir>/shots/<scene>-<variant>-<stream|after>.png
        // (more than two: each by its time)
        Path file = r.scene.what == What.FIRE ? Path.of(DIR, "shots", r.scene.name + "-" + r.variant() + "-"
                + (shots(r).length > 2 ? String.format(Locale.ROOT, "%.1fs", at) : at == shots(r)[0] ? "stream" : "after") + ".png")
                : Path.of(DIR, String.format(Locale.ROOT, "%s-%s-%.1fs.png", r.scene.name, r.mode, at));
        try {
            Files.createDirectories(file.getParent());
        } catch (Exception ignored) {
        }
        // NTM's flame particles drawn in the new look since the last shot (none are to be: the fire is cubes)
        if (r.scene.what == What.FIRE) GunFeel.LOGGER.info("[particlestand] ntmflames {} {} {}", file.getFileName(), at, acup.gunfeel.fire.VoxelFire.ntmFlamesShown());
        // fire-stick: the lumps stuck on the husk (the server's; the client's, of them on its model's parts)
        if (r.scene.name.startsWith("fire-lt-")) GunFeel.LOGGER.info(String.format(Locale.ROOT,
                "[particlestand] light %s %.1f frames %d changed_frames %d blocks_changed %d most %d lights %d grid %d ldl_changes %d", file.getFileName(), at,
                ltFrames, ltChanged, ltSum, ltMost, ltLights, acup.gunfeel.fire.VoxelFire.lightGrid(), acup.gunfeel.fire.VoxelFire.ldlChanges()));
        if (r.scene.name.startsWith("fire-s-") || r.scene.name.startsWith("fire-p-") || r.scene.name.startsWith("fire-g-"))
            GunFeel.LOGGER.info("[particlestand] shape {} {} {} server_past {} glass {}", file.getFileName(), at, acup.gunfeel.fire.VoxelFire.shapeReport(), gServerPast,
                    glassLeft());
        if (r.scene.name.startsWith("fire-s-") || r.scene.name.startsWith("fire-p-")) GunFeel.LOGGER.info("[particlestand] stream {} {} bullets {} spots {} cubes {} {}", file.getFileName(), at,
                acup.gunfeel.fire.VoxelFire.streamShots(), acup.gunfeel.fire.VoxelFire.streamSpots(), acup.gunfeel.fire.VoxelFire.cubesLast,
                acup.gunfeel.fire.VoxelFire.streamWobble());
        // fire-s, fire-k: the server's lingering fires (NTM's from the bullets' hits, the lumps', the Daybreaker's) and
        // where, its bullets (how many, the nearest and farthest z, the lowest y), the husk dead or not
        if (r.scene.name.startsWith("fire-k-") || r.scene.name.startsWith("fire-s-") || r.scene.name.startsWith("fire-h-") || r.scene.name.startsWith("fire-p-")) {
            // where the client's stream ended and the lingering fires drawn (on what, how high)
            GunFeel.LOGGER.info("[particlestand] client {} {} ends {} puddles{}", file.getFileName(), at, acup.gunfeel.fire.VoxelFire.streamEnds(),
                    acup.gunfeel.fire.VoxelFire.puddleReport(Y));
            // where each bullet's stream ended here against where the server's bullet hit (on a block, on a mob)
            GunFeel.LOGGER.info("[particlestand] hits {} {} {}", file.getFileName(), at, acup.gunfeel.fire.VoxelFire.streamHits(Minecraft.getInstance().level.getGameTime()));
            // the cubes born on a surface with nothing under or behind them, and the burning fuel's own cubes now
            GunFeel.LOGGER.info("[particlestand] support {} {} {} fuel {} {}", file.getFileName(), at, acup.gunfeel.fire.VoxelFire.supportReport(),
                    acup.gunfeel.fire.VoxelFire.fuelCubes(), acup.gunfeel.fire.VoxelFire.lumpReport());
            var server = Minecraft.getInstance().getSingleplayerServer();
            String fires = server.submit(() -> {
                StringBuilder b = new StringBuilder();
                ServerLevel level = server.overworld();
                int n = 0;
                double z0 = 1e9, z1 = -1e9, y0 = 1e9;
                for (Entity e : level.getEntities(ModEntities.BULLET_MK4.get(), e -> true)) {
                    n++;
                    z0 = Math.min(z0, e.getZ());
                    z1 = Math.max(z1, e.getZ());
                    y0 = Math.min(y0, e.getY() - Y);
                }
                b.append(String.format(Locale.ROOT, " bullets %d z %.1f..%.1f ymin %.2f lingering", n, z0, z1, y0));
                for (Entity e : level.getEntities(ModEntities.FIRE_LINGERING.get(), e -> true))
                    b.append(String.format(Locale.ROOT, " (%.1f %.2f %.1f)", e.getX(), e.getY() - Y, e.getZ()));
                return b.toString();
            }).join();
            GunFeel.LOGGER.info("[particlestand] server {} {} husk_alive {}{}", file.getFileName(), at,
                    STAND_MOBS.stream().anyMatch(Entity::isAlive), fires);
        }
        // fire-turn: the cubes drawn (before the eye) and alive
        if (r.scene.name.startsWith("fire-turn")) GunFeel.LOGGER.info(String.format(Locale.ROOT, "[particlestand] turn %s %s drawn %d alive %d build_ms %.3f avg %.3f",
                file.getFileName(), at, acup.gunfeel.fire.VoxelFire.cubesLast, acup.gunfeel.fire.VoxelFire.cubesAlive(), acup.gunfeel.fire.VoxelFire.buildNs / 1e6,
                acup.gunfeel.fire.VoxelFire.buildMsAvg));
        // the burning bodies: how evenly their fire is born on them (VoxelFire.bodyReport)
        if (r.scene.name.startsWith("fire-mob") || r.scene.name.equals("fire-nm"))
            GunFeel.LOGGER.info("[particlestand] bodies {} {}{}", file.getFileName(), at, acup.gunfeel.fire.VoxelFire.bodyReport());
        if (r.scene.name.startsWith("fire-stick")) for (Entity e : STAND_MOBS)
            if (e instanceof net.minecraft.world.entity.LivingEntity l) GunFeel.LOGGER.info("[particlestand] lumps {} {} server {} client {} on_parts {} model {}",
                    file.getFileName(), at, acup.gunfeel.fire.StickyFuel.count(l), acup.gunfeel.fire.VoxelFire.lumps(l.getId(), false),
                    acup.gunfeel.fire.VoxelFire.lumps(l.getId(), true), acup.gunfeel.fire.VoxelFire.modelLast);
        net.minecraft.client.Screenshot.takeScreenshot(Minecraft.getInstance().gameRenderer.mainRenderTarget(), image -> {
            try (image) {
                image.writeToFile(file);
            } catch (Exception e) {
                GunFeel.LOGGER.error("[particlestand] {}", file, e);
            }
        });
    }

    private static void open(String name, double from, double to) {
        cur = new Acc(name, from, to);
        window++;
    }

    private static void close(Run r) {
        Acc a = cur;
        cur = null;
        if (a == null) return;
        List<Long> all = new ArrayList<>(a.drawn);
        all.addAll(a.hidden);
        double secs = a.to - a.from;
        int nd = Math.max(1, a.drawn.size());
        double load = 0;
        try {
            load = Double.parseDouble(Files.readString(Path.of("/proc/loadavg")).split(" ")[0]);
        } catch (Exception ignored) {
        }
        String row = String.format(Locale.ROOT, "%s\t%s\t%.0f\t%.3f\t%.3f\t%.3f\t%.3f\t%d\t%.3f\t%.3f\t%d\t%.0f\t%d\t%.0f\t%.0f\t%.4f\t%.3f\t%.4f\t%.4f\t%.4f\t%.4f\t%.4f\t%.4f\t%.2f\t%.3f\t%.3f\t%.3f\t%.4f\t%.4f\t%.4f\t%d",
                r.label(), a.name, 1000 / Math.max(1e-9, mean(all)), mean(all), mean(a.drawn), pct(a.drawn, 0.95), pct(a.drawn, 0.99), a.drawn.size(),
                mean(a.hidden), pct(a.hidden, 0.95), a.hidden.size(), a.aliveSamples == 0 ? 0 : a.aliveSum / (double) a.aliveSamples, a.aliveMax,
                a.spawned / secs, a.refused / secs, a.ticks == 0 ? 0 : a.tickNs / 1e6 / a.ticks, a.tickNs / 1e6 / secs, a.extractNs / 1e6 / nd,
                a.submitNs / 1e6 / nd, a.prepareNs / 1e6 / nd, a.executeNs / 1e6 / nd, a.fwFrameNs / 1e6 / Math.max(1, all.size()),
                a.fwRenderNs / 1e6 / Math.max(1, all.size()), load, (sum(a.drawnCpu) + sum(a.hiddenCpu)) / 1e6 / Math.max(1, all.size()),
                mean(a.drawnCpu), mean(a.hiddenCpu), a.gpuQuadsDrawn / 1e6 / Math.max(1, a.gpuDrawn), a.gpuFwDrawn / 1e6 / Math.max(1, a.gpuDrawn),
                a.gpuFwHidden / 1e6 / Math.max(1, a.gpuHidden), a.gpuDrawn + a.gpuHidden)
                + String.format(Locale.ROOT, "\t%.4f\t%.4f\t%.4f\t%.1f\t%.2f\t%.0f\t%.1f", a.gpuFireDrawn / 1e6 / Math.max(1, a.gpuDrawn),
                a.gpuLightDrawn / 1e6 / Math.max(1, a.gpuDrawn), a.fireBuildNs / 1e6 / Math.max(1, a.fireFrames), a.fireInst / (double) Math.max(1, a.fireFrames),
                a.fireLights / (double) Math.max(1, a.fireFrames), a.fireMobs / (double) Math.max(1, a.fireFrames),
                a.ldlChanges0 < 0 ? 0 : (a.ldlChanges1 - a.ldlChanges0) / secs)
                + String.format(Locale.ROOT, "\t%.2f\t%.1f\t%.1f\t%.0f\t%.2f", a.fireModel / (double) Math.max(1, a.fireFrames),
                        a.marks0 < 0 ? 0 : (a.marks1 - a.marks0) / secs, a.rebuilds0 < 0 ? 0 : (a.rebuilds1 - a.rebuilds0) / secs,
                        a.fireCells / (double) Math.max(1, a.fireFrames), a.ldlLive / (double) Math.max(1, a.fireFrames))
                + String.format(Locale.ROOT, "\t%.3f\t%.4f\t%.3f", low1(all), a.gpuFrameNs / 1e6 / Math.max(1, a.gpuFrames), pct(all(a.drawnCpu, a.hiddenCpu), 0.99));
        ROWS.add(row);
        GunFeel.LOGGER.info("[particlestand] {}", row);
        for (var e : a.groups.entrySet()) {
            long[] s = e.getValue();
            GROUPS.add(String.format(Locale.ROOT, "%s\t%s\t%s\t%.0f\t%.2f\t%.2f\t%.2f", r.label(), a.name, e.getKey(), s[7] == 0 ? 0 : s[6] / (double) s[7],
                    s[1] == 0 ? 0 : s[0] / 1e3 / s[1], s[2] / 1e3 / nd, s[4] / 1e3 / nd));
        }
        STATES.clear();
    }

    private static long sum(List<Long> t) {
        long n = 0;
        for (long v : t) n += v;
        return n;
    }

    private static double mean(List<Long> t) {
        return t.isEmpty() ? 0 : t.stream().mapToLong(Long::longValue).average().orElse(0) / 1e6;
    }

    // the worst 1% of the frames' mean (1000 / it: the 1% low FPS)
    private static double low1(List<Long> t) {
        if (t.isEmpty()) return 0;
        List<Long> s = new ArrayList<>(t);
        s.sort(java.util.Comparator.reverseOrder());
        int n = Math.max(1, s.size() / 100);
        long sum = 0;
        for (int i = 0; i < n; i++) sum += s.get(i);
        return sum / 1e6 / n;
    }

    private static List<Long> all(List<Long> a, List<Long> b) {
        List<Long> l = new ArrayList<>(a);
        l.addAll(b);
        return l;
    }

    private static double pct(List<Long> t, double q) {
        if (t.isEmpty()) return 0;
        List<Long> s = new ArrayList<>(t);
        s.sort(Long::compare);
        return s.get(Math.min(s.size() - 1, (int) (s.size() * q))) / 1e6;
    }

    // alive by class at a moment (and how many of them NTM's Flywheel draws), NTM's mushroom puffs too
    private static void live(Run r, double at) {
        Map<String, int[]> by = new TreeMap<>();
        for (ParticleGroup<?> g : groups()) for (Particle p : queue(g)) {
            int[] c = by.computeIfAbsent(p.getClass().getName(), k -> new int[3]);
            c[0]++;
            if (p instanceof VisualParticle v && v.ownsVisual()) c[1]++;
            if (p instanceof SleepingCasing sc && sc.gunfeel$asleep()) c[2]++;
        }
        var level = Minecraft.getInstance().level;
        int puffs = 0;
        if (level != null) for (Entity e : level.entitiesForRendering()) if (e instanceof EntityNukeTorex tx) puffs += tx.cloudlets.size();
        if (puffs > 0) by.put("(entity) com.hbm.entity.effect.EntityNukeTorex cloudlets", new int[] {puffs, 0, 0});
        for (var e : by.entrySet())
            LIVE.add(String.format(Locale.ROOT, "%s\t%.0f\t%s\t%d\t%d\t%d", r.label(), at, e.getKey(), e.getValue()[0], e.getValue()[1], e.getValue()[2]));
    }

    private static void censusRows(Run r) {
        // NTM's standard blast puffs at BlastParticles.MAX of its blocks at most
        if (r.scene.what == What.C4_BLOCK && !r.refused()) {
            long[] puffs = CENSUS.get("net.minecraft.client.particle.ExplodeParticle");
            long n = puffs == null ? 0 : puffs[0];
            ClientSmoke.check(n > 0 && n <= BlastParticles.MAX, "частицы: " + r.label() + " клубов C4 " + n + " (не больше " + BlastParticles.MAX + ")");
        }
        for (var e : CENSUS.entrySet()) {
            long[] c = e.getValue();
            StringBuilder m = new StringBuilder();
            MAKERS.getOrDefault(e.getKey(), Map.of()).entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).limit(3)
                    .forEach(x -> m.append(m.isEmpty() ? "" : ", ").append(x.getKey()).append(' ').append(x.getValue()));
            CENSUS_ROWS.add(String.format(Locale.ROOT, "%s\t%s\t%s\t%d\t%d\t%d\t%d\t%d\t%s", r.label(), e.getKey(), origin(e.getKey()), c[0], c[1], c[2], c[3], c[4], m));
        }
        MAKERS.clear();
    }

    // the tables so far, after every run (a run cut short keeps what it had)
    private static void write() {
        try {
            Files.write(Path.of(DIR, "runs.tsv"), ROWS);
            Files.write(Path.of(DIR, "groups.tsv"), GROUPS);
            Files.write(Path.of(DIR, "census.tsv"), CENSUS_ROWS);
            Files.write(Path.of(DIR, "live.tsv"), LIVE);
            Files.write(Path.of(DIR, "drips.tsv"), DRIPS);
            Files.write(Path.of(DIR, "stream.tsv"), STREAM_ROWS);
        } catch (Exception e) {
            ClientSmoke.check(false, "частицы: запись " + e);
        }
    }

    private static void done() {
        Config.smokeQuality = savedQuality;
        write();
        // the X runs had no particle at all, the N runs had them
        for (String row : ROWS) {
            String[] f = row.split("\t");
            if (f[0].equals("run") || !f[1].equals("0-3s") && !f[1].equals("stream")) continue;
            double alive = Double.parseDouble(f[11]);
            if (f[0].contains("-X-")) ClientSmoke.check(alive == 0, "частицы: " + f[0] + " живых " + alive + " при запрете");
            // the Fat Mine's cloud is NTM's Torex, an entity: no particle
            // NTM's chemical thrower: its blobs are entities, the cloud the mod's: no particle
            // the new fire's lingering fires and burning mobs make no particle
            else if (f[0].startsWith("fire-") && !f[0].contains("-ntm-")) continue;
            else if (!f[0].startsWith("nuke-") && !f[0].startsWith("chem-")) ClientSmoke.check(alive > 0, "частицы: " + f[0] + " ни одной частицы");
        }
        ClientSmoke.finish();
    }
}
