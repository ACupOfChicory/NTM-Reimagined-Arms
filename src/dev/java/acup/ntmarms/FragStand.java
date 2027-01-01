package acup.ntmarms;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import com.hbm.items.ModItems;

import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.gl54.frag.FragBurst;
import acup.ntmarms.gl54.frag.FragFx;
import acup.ntmarms.gl54.frag.FragSpec;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

// runCheckClient -PfragStand=<dir>: the GL-54's fragment grenades (airburst, armour-piercing airburst, incendiary) in the
// game, in numbers. Bursts are cast on the server with FragBurst (the grenade's own flight is the reflex branch's and
// the HE stand's business), husks stand where each case wants them, and the numbers go to <dir>/stand.tsv:
//   1-3 a husk 1.5 blocks ahead of the burst on the flight line, 3 ahead, 1 to the side (at 3 ahead): hits and damage
//   4   the cover: a wall of 2 blocks, 1 thick, at 20; a husk (and a baby one) behind it; burst 0.5 over the wall at 21
//   5   a husk in NTM titanium armour (physical threshold 3): airburst against armour-piercing airburst
//   6   the incendiary: burn time of a creature hit, the patch's area and time, the blocks it lights
//   7   the tracers on a frame: pixels that differ from the frame before the burst, counted by Python (frames in <dir>)
//   and the server time of each burst.
final class FragStand {
    static final boolean ENABLED = Boolean.getBoolean("ntmarms.fragStand");
    private static final Path DIR = Path.of(System.getProperty("ntmarms.fragStandDir", "../frag-stand"));
    private static final BlockPos O = new BlockPos(8, 100, 8);
    // bursts per case, and the seeds they use
    private static final int N = 60;

    private static final Deque<BooleanSupplier> TODO = new ArrayDeque<>();
    private static final List<String> OUT = new ArrayList<>();
    private static boolean started;
    private static int wait;
    private static volatile int pending;
    private static volatile Object[] last;
    private static volatile float[] view;
    private static final List<Double> NANOS = new ArrayList<>();
    private static final java.util.Map<String, List<Double>> NANOS_BY = new java.util.LinkedHashMap<>();

    private FragStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        FragBurst.watch = o -> last = o;
        try {
            Files.createDirectories(DIR);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "frag: папка " + e);
        }
    }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        float[] v = view;
        if (v != null && mc.player != null) {
            mc.player.setYRot(v[0]);
            mc.player.yRotO = v[0];
            mc.player.setXRot(v[1]);
            mc.player.xRotO = v[1];
        }
        if (!started) {
            started = true;
            plan(mc);
        }
        if (wait > 0) {
            wait--;
            return;
        }
        var next = TODO.peek();
        try {
            if (next != null && next.getAsBoolean()) TODO.poll();
        } catch (Throwable t) {
            NtmArms.LOGGER.error("[frag] failed", t);
            ClientSmoke.check(false, "frag: " + t);
            TODO.clear();
            TODO.add(FragStand::done);
        }
    }

    private static void sleep(int frames) {
        TODO.add(() -> {
            wait = frames;
            return true;
        });
    }

    private static void run(Runnable r) {
        TODO.add(() -> {
            r.run();
            return true;
        });
    }

    private static void line(Object... kv) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < kv.length; i++) {
            if (i > 0) b.append('\t');
            Object o = kv[i];
            b.append(o instanceof Double d ? String.format(Locale.ROOT, "%.3f", d) : o instanceof Float f ? String.format(Locale.ROOT, "%.3f", f) : String.valueOf(o));
        }
        OUT.add(b.toString());
        NtmArms.LOGGER.info("[frag] {}", b);
    }

    private static <T> T onServer(Minecraft mc, java.util.function.Supplier<T> job) {
        return mc.getSingleplayerServer().submit(job).join();
    }

    private static void onServer(Minecraft mc, Runnable job) {
        mc.getSingleplayerServer().submit(job).join();
    }

    private static long gameTime(Minecraft mc) {
        return mc.getSingleplayerServer().overworld().getGameTime();
    }

    // ---------------------------------------------------------------- the world

    // the player is out of reach of every burst; the arena: a floor, free air over it and the wall of case 4
    private static void arena(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            for (String c : new String[] {"time set noon", "weather clear", "difficulty normal", "gamerule advance_time false", "gamerule advance_weather false"}) {
                try {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), c);
                } catch (RuntimeException e) {
                    NtmArms.LOGGER.warn("[frag] {}: {}", c, e.toString());
                }
            }
            ServerLevel level = server.overworld();
            for (int x = -9; x <= 9; x++) for (int z = -5; z <= 32; z++) {
                level.setBlock(O.offset(x, -1, z), Blocks.SNOW_BLOCK.defaultBlockState(), 3);
                for (int y = 0; y <= 14; y++) level.setBlock(O.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
            // case 4's wall: 2 high, 1 thick, its front face at 20 blocks
            for (int x = -8; x <= 8; x++) for (int y = 0; y < 2; y++) level.setBlock(O.offset(x, y, 20), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            Config.cornerHud = false;
        }).join();
        park(mc);
    }

    private static void park(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        view = null;
        server.submit(() -> {
            ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
            p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            p.getAbilities().invulnerable = true;
            put(p, server.overworld(), O.getX() - 40.0, O.getY(), O.getZ() + 0.5);
            p.getInventory().clearContent();
        }).join();
    }

    private static void put(ServerPlayer p, ServerLevel level, double x, double y, double z) {
        //? if >=26 {
        p.teleportTo(level, x, y, z, java.util.Set.of(), 0F, 0F, false);
        //?} else {
        /*p.teleportTo(level, x, y, z, java.util.Set.of(), 0F, 0F);
        *///?}
    }

    private static <T extends net.minecraft.world.entity.Entity> T made(net.minecraft.world.entity.EntityType<T> type, ServerLevel level) {
        //? if >=26 {
        return type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*return type.create(level);
        *///?}
    }

    // where it stands, looking ahead
    private static void place(LivingEntity e, double x, double y, double z) {
        //? if >=26 {
        e.snapTo(x, y, z, 0F, 0F);
        //?} else {
        /*e.moveTo(x, y, z, 0F, 0F);
        *///?}
    }

    private static Husk husk(ServerLevel level, double x, double y, double z, boolean baby) {
        Husk h = made(EntityTypes.HUSK, level);
        h.setNoAi(true);
        h.setPersistenceRequired();
        h.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        h.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.setHealth(1000);
        h.setBaby(baby);
        place(h, x, y, z);
        level.addFreshEntity(h);
        return h;
    }

    private static void titanium(Husk h) {
        h.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.TITANIUM_HELMET.get()));
        h.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.TITANIUM_PLATE.get()));
        h.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.TITANIUM_LEGS.get()));
        h.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.TITANIUM_BOOTS.get()));
    }

    private static void clearHusks(ServerLevel level) {
        for (var e : level.getEntitiesOfClass(Husk.class, new AABB(O).inflate(60))) e.discard();
        for (var e : level.getEntitiesOfClass(com.hbm.entity.effect.FireLingeringEntity.class, new AABB(O).inflate(60))) e.discard();
    }

    // ---------------------------------------------------------------- the cases

    // N bursts of `spec` at `point` along `dir` at a fresh-healed husk: the average fragments that hit it (and the share of
    // the burst's rays), the damage and how often 20 health would be gone. `armour`: titanium on it. The server time of
    // each burst goes to NANOS.
    private static void trial(Minecraft mc, String name, FragSpec spec, Vec3 point, Vec3 dir, double hx, double hy, double hz, boolean baby, boolean armour) {
        run(() -> onServer(mc, () -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            clearHusks(level);
            Husk h = husk(level, hx, hy, hz, baby);
            if (armour) titanium(h);
            int hitsSum = 0, kills = 0, zero = 0;
            double damageSum = 0;
            double[] damages = new double[N];
            for (int i = 0; i < N; i++) {
                h.setHealth(1000);
                h.invulnerableTime = 0;
                last = null;
                FragBurst.burst(spec, level, null, null, point, dir, 0x5EED_0000L + i * 7919L);
                Object[] w = last;
                LivingEntity[] near = (LivingEntity[]) w[3];
                int[] hits = (int[]) w[4];
                int mine = 0;
                for (int k = 0; k < near.length; k++) if (near[k] == h) mine = hits[k];
                double damage = 1000 - h.getHealth();
                hitsSum += mine;
                damageSum += damage;
                damages[i] = damage;
                if (damage >= 20) kills++;
                if (mine == 0) zero++;
                double ns = (Long) w[2];
                NANOS.add(ns);
                NANOS_BY.computeIfAbsent(spec.kind().key + tag(spec).substring(spec.kind().code.length()), k -> new ArrayList<>()).add(ns);
            }
            Arrays.sort(damages);
            line(name, "kind", spec.kind().key, "even", spec.even(), "ahead", spec.ahead(), "bursts", N, "hits/burst", hitsSum / (double) N,
                    "share%", 100.0 * hitsSum / N / Math.max(1, spec.fragments()), "damage/burst", damageSum / N, "median", damages[N / 2],
                    "no-hit bursts%", 100.0 * zero / N, "kills(20hp)%", 100.0 * kills / N);
            clearHusks(level);
        }));
    }

    private static final Vec3 B = new Vec3(O.getX() + 0.5, O.getY() + 1.0, O.getZ() + 0.5);
    private static final Vec3 AHEAD = new Vec3(0, 0, 1);

    // the spec with only what it throws ahead (or only what goes every way)
    private static FragSpec part(FragSpec s, boolean cone) {
        return new FragSpec(s.kind(), cone ? 0 : s.even(), cone ? s.ahead() : 0, s.aheadDegrees(), s.range(), s.full(), s.damage(), s.threshold(), s.piercing(), s.igniteTicks(),
                s.near(), s.shiftBlock(), s.shiftEntity());
    }

    private static String tag(FragSpec s) {
        FragSpec full = FragSpec.of(s.kind());
        return s.kind().code + (full == null || s.equals(full) ? "" : s.even() == 0 ? "-ahead" : "-even");
    }

    private static void cases(Minecraft mc) {
        FragSpec ab = FragSpec.AIRBURST, ap = FragSpec.AP, inc = FragSpec.INCENDIARY;
        FragSpec abCone = part(ab, true), abRing = part(ab, false);
        // 1-3: the husk's feet on the floor; the burst at its middle height
        for (FragSpec s : new FragSpec[] {ab, abCone, abRing, ap, inc}) {
            String tag = tag(s);
            trial(mc, "1 ahead 1.5 " + tag, s, B, AHEAD, B.x, O.getY(), B.z + 1.5, false, false);
            trial(mc, "2 ahead 3 " + tag, s, B, AHEAD, B.x, O.getY(), B.z + 3.0, false, false);
            trial(mc, "3 side 1 at 3 " + tag, s, B, AHEAD, B.x + 1.0, O.getY(), B.z + 3.0, false, false);
        }
        // 4: the cover; the burst 0.5 over the wall's top at 21 blocks, the husk 1.3 / 1.6 / 1.9 past the wall's front face
        Vec3 over = new Vec3(O.getX() + 0.5, O.getY() + 2.5, O.getZ() + 21.0);
        for (FragSpec s : new FragSpec[] {abCone, abRing, ab, part(ap, true), part(ap, false), ap, part(inc, true), part(inc, false), inc}) {
            String tag = tag(s);
            for (double past : new double[] {1.3, 1.6, 1.9})
                for (boolean baby : new boolean[] {false, true})
                    trial(mc, "4 cover " + (baby ? "baby " : "") + "past " + past + " " + tag, s, over, AHEAD, over.x, O.getY(), O.getZ() + 20.0 + past, baby, false);
        }
        // 5: armour
        run(() -> onServer(mc, () -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            Husk h = husk(level, B.x, O.getY(), B.z + 1.5, false);
            titanium(h);
            //? if >=26 {
            DamageSource src = new DamageSource(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                    .getOrThrow(com.hbm.lib.ModDamageTypes.PHYSICAL));
            for (float[] pierce : new float[][] {{0, 0}, {4, 0.1F}}) {
                float[] v = StandHurts.resistance(h, src, 1.25F, pierce[0], pierce[1]);
                line("5 armour", "titanium set", "threshold", v[0], "resistance", v[1], "pierceDT", pierce[0], "pierce", pierce[1]);
            }
            //?}
            clearHusks(level);
        }));
        for (FragSpec s : new FragSpec[] {ab, ap, inc}) {
            trial(mc, "5 armour titanium ahead 1.5 " + s.kind().code, s, B, AHEAD, B.x, O.getY(), B.z + 1.5, false, true);
            trial(mc, "5 armour none ahead 1.5 " + s.kind().code, s, B, AHEAD, B.x, O.getY(), B.z + 1.5, false, false);
        }
    }

    // 6: the incendiary
    private static long t0;
    private static Husk burning;

    private static void incendiary(Minecraft mc) {
        FragSpec inc = FragSpec.INCENDIARY;
        // a creature hit, in the air out of the floor's reach (no patch): the fire it has at once and how long it burns
        run(() -> onServer(mc, () -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            clearHusks(level);
            Vec3 high = new Vec3(B.x, O.getY() + 20.0, B.z);
            burning = husk(level, high.x, high.y - 1.0, high.z + 1.5, false);
            burning.setNoGravity(true);
            FragBurst.burst(inc, level, null, null, high, AHEAD, 99L);
            Object[] w = last;
            int[] hits = (int[]) w[4];
            line("6 burn", "fragment hits", Arrays.stream(hits).sum(), "fire ticks at once", burning.getRemainingFireTicks());
            t0 = level.getGameTime();
        }));
        TODO.add(() -> {
            if (burning.getRemainingFireTicks() > 0 && gameTime(mc) - t0 < 400) return false;
            line("6 burn", "ticks until it is out", gameTime(mc) - t0, "seconds", (gameTime(mc) - t0) / 20.0);
            return true;
        });
        // the patch: a creature alone at each place, a few ticks after the burst
        double[][] places = {{0.5, 0}, {1.0, 0}, {2.0, 0}, {2.4, 0}, {2.6, 0}, {3.0, 0}, {3.4, 0}, {1.5, 1.5}, {2.0, 2.0}, {2.4, 2.4}, {2.8, 2.8}};
        for (double[] pl : places) {
            run(() -> onServer(mc, () -> {
                ServerLevel level = mc.getSingleplayerServer().overworld();
                clearHusks(level);
                Vec3 at = new Vec3(B.x, O.getY() + 1.5, B.z);
                burning = husk(level, B.x + pl[0], O.getY(), B.z + pl[1], false);
                FragBurst.burst(new FragSpec(GrenadeKind.INCENDIARY, 0, 0, 90, 6, 12, 15F, 0F, 0F, 80, 0, 0, 0), level, null, null, at, AHEAD, 1L);
                t0 = level.getGameTime();
            }));
            TODO.add(() -> {
                if (gameTime(mc) - t0 < 4) return false;
                var props = NtmApi.hazards(burning);
                double r = Math.hypot(pl[0], pl[1]);
                line("6 patch", "husk centre from the fire (dx, dz)", pl[0] + ", " + pl[1], "distance", r, "lit", props.fire > 0 || burning.getRemainingFireTicks() > 0,
                        "ntm fire", props.fire, "vanilla ticks", burning.getRemainingFireTicks());
                return true;
            });
        }
        // the patch's time, and what it lights: planks next to the burst light the air cells beside them inside the cube of 3
        run(() -> onServer(mc, () -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            clearHusks(level);
            BlockPos c = BlockPos.containing(B.x, O.getY() + 0.01, B.z);
            level.setBlock(c.offset(1, 0, 0), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            level.setBlock(c.offset(3, 0, 0), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            level.setBlock(c.offset(-1, -1, 0), Blocks.OAK_PLANKS.defaultBlockState(), 3);
            FragBurst.burst(new FragSpec(GrenadeKind.INCENDIARY, 0, 0, 90, 6, 12, 15F, 0F, 0F, 80, 0, 0, 0), level, null, null, new Vec3(B.x, O.getY() + 1.5, B.z), AHEAD, 2L);
            List<String> fires = new ArrayList<>();
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-4, -2, -4), c.offset(4, 3, 4)))
                if (level.getBlockState(p).is(Blocks.FIRE)) fires.add((p.getX() - c.getX()) + "," + (p.getY() - c.getY()) + "," + (p.getZ() - c.getZ()));
            line("6 blocks", "fire blocks (dx,dy,dz from the burst cell)", fires.size(), fires, "planks at (1,0,0) in the cube, (3,0,0) outside it, (-1,-1,0) is the floor's");
            t0 = level.getGameTime();
        }));
        TODO.add(() -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            var fire = level.getEntitiesOfClass(com.hbm.entity.effect.FireLingeringEntity.class, new AABB(O).inflate(60));
            if (!fire.isEmpty() && gameTime(mc) - t0 < 400) return false;
            line("6 patch", "ticks the fire entity lasted", gameTime(mc) - t0, "seconds", (gameTime(mc) - t0) / 20.0, "width", com.hbm.entity.effect.FireLingeringEntity.class.getSimpleName());
            return true;
        });
        run(() -> onServer(mc, () -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            clearHusks(level);
            BlockPos c = BlockPos.containing(B.x, O.getY() + 0.01, B.z);
            for (BlockPos p : BlockPos.betweenClosed(c.offset(-4, -2, -4), c.offset(4, 4, 4)))
                if (!level.getBlockState(p).isAir() && p.getY() >= O.getY()) level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        }));
    }

    // 9: a grenade in flight past someone, the player its shooter: does it go off by them, and what they lose
    private static void past(Minecraft mc, String name, GrenadeKind kind, double aside, boolean wall, boolean pet, boolean bursts) {
        past(mc, name, kind, aside, wall, pet, bursts, 16);
    }

    // from: how many blocks before them it is fired
    private static void past(Minecraft mc, String name, GrenadeKind kind, double aside, boolean wall, boolean pet, boolean bursts, double from) {
        Husk[] h = new Husk[1];
        net.minecraft.world.entity.LivingEntity[] who = new net.minecraft.world.entity.LivingEntity[1];
        run(() -> onServer(mc, () -> {
            ServerLevel level = mc.getSingleplayerServer().overworld();
            clearHusks(level);
            ServerPlayer p = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
            if (pet) {
                var wolf = made(EntityTypes.WOLF, level);
                wolf.setNoAi(true);
                wolf.tame(p);
                wolf.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                wolf.setHealth(1000);
                place(wolf, B.x, O.getY(), B.z + 12);
                level.addFreshEntity(wolf);
                who[0] = wolf;
            } else who[0] = h[0] = husk(level, B.x, O.getY(), B.z + 12, false);
            for (int y = 0; y < 4; y++) for (int z = 9; z <= 15; z++) level.setBlock(O.offset(1, y, z), (wall ? Blocks.STONE_BRICKS : Blocks.AIR).defaultBlockState(), 3);
            last = null;
            var grenade = new com.hbm.entity.projectile.BulletBaseMK4Entity(level, p, acup.ntmarms.gl54.Gl54Ammo.type(kind.key), 45F, 0F, B.x + aside, O.getY() + 1.3, B.z + 12 - from, 0, 0, 1);
            level.addFreshEntity(grenade);
            t0 = level.getGameTime();
        }));
        TODO.add(() -> gameTime(mc) - t0 > 12);
        run(() -> {
            Object[] w = last;
            // a world of an earlier run may be peaceful: no husk, and nothing to go off at
            ClientSmoke.check(!who[0].isRemoved(), "frag: мимо, " + name + ", " + kind.key + ": цель на месте");
            double lost = 1000 - who[0].getHealth();
            boolean by = w != null && ((Vec3) w[1]).distanceTo(new Vec3(B.x, O.getY() + 1, B.z + 12)) < 3;
            line("9 past", name, "kind", kind.key, "aside", aside, "burst at z", w == null ? "none" : ((Vec3) w[1]).z - B.z, "lost", lost);
            ClientSmoke.check(by == bursts && lost > 0 == bursts, "frag: мимо, " + name + ", " + kind.key + ": " + (bursts ? "рвётся рядом" : "летит дальше") + ", снято " + lost);
            onServer(mc, () -> {
                who[0].discard();
                for (int y = 0; y < 4; y++) for (int z = 9; z <= 15; z++) mc.getSingleplayerServer().overworld().setBlock(O.offset(1, y, z), Blocks.AIR.defaultBlockState(), 3);
            });
        });
    }

    private static void flights(Minecraft mc) {
        past(mc, "хаск в 2 блоках", GrenadeKind.AIRBURST, 2, false, false, true);
        past(mc, "хаск в 2 блоках", GrenadeKind.INCENDIARY, 2, false, false, true);
        past(mc, "хаск в 2 блоках", GrenadeKind.AP, 2, false, false, false);
        past(mc, "хаск в 4 блоках", GrenadeKind.AIRBURST, 4, false, false, false);
        past(mc, "хаск за стеной", GrenadeKind.AIRBURST, 2.2, true, false, false);
        past(mc, "свой волк", GrenadeKind.AIRBURST, 2, false, true, false);
        past(mc, "хаск в 5,5 блока от стрелка", GrenadeKind.AIRBURST, 1, false, false, true, 5.5);
        past(mc, "хаск в 3 блоках от стрелка", GrenadeKind.AIRBURST, 2, false, false, false, 3);
    }

    // 7: the burst on frames. The player stands 5 blocks behind it looking at it: a frame before it and four of its life
    private static final double[] AGES = {0.04, 0.12, 0.25, 0.45};

    private static void tracers(Minecraft mc) {
        for (GrenadeKind kind : new GrenadeKind[] {GrenadeKind.AIRBURST, GrenadeKind.AP, GrenadeKind.INCENDIARY}) {
            FragSpec s = FragSpec.of(kind);
            run(() -> {
                FragFx.puffs = true;
                FragFx.holdAge = Double.NaN;
                var server = mc.getSingleplayerServer();
                view = new float[] {0F, 0F};
                server.submit(() -> {
                    ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
                    put(p, server.overworld(), B.x, O.getY(), B.z - 5.0);
                }).join();
            });
            sleep(60);
            run(() -> shot("trace-" + kind.key + "-before.png"));
            TODO.add(() -> pending == 0);
            run(() -> {
                FragFx.holdAge = AGES[0];
                onServer(mc, () -> {
                    ServerLevel level = mc.getSingleplayerServer().overworld();
                    // the eye is at 1.62 over the floor: the burst is at the eye's height, 4 blocks ahead of the player
                    FragBurst.burst(s, level, null, null, new Vec3(B.x, O.getY() + 1.62, B.z - 1.0), AHEAD, 424242L);
                });
            });
            TODO.add(() -> FragFx.drawn > 0);
            for (double age : AGES) {
                run(() -> FragFx.holdAge = age);
                sleep(3);
                run(() -> {
                    line("7 tracers", "kind", kind.key, "age", age, "streaks drawn in the frame", FragFx.drawn);
                    shot("trace-" + kind.key + "-" + Math.round(age * 1000) + ".png");
                });
                TODO.add(() -> pending == 0);
            }
            run(() -> FragFx.holdAge = Double.NaN);
            sleep(30);
        }
    }

    // 8: the holes on a wall 2 blocks ahead of the burst (and on the floor 1.5 under it): the decals before and after, the
    // client's cost of the packet and the frames the queue took to empty
    private static int holesBefore, waited;

    private static void holes(Minecraft mc) {
        run(() -> {
            FragFx.puffs = false;
            onServer(mc, () -> {
                ServerLevel level = mc.getSingleplayerServer().overworld();
                clearHusks(level);
                for (int x = -8; x <= 8; x++) for (int y = 0; y < 5; y++) level.setBlock(O.offset(x, y, 26), Blocks.STONE_BRICKS.defaultBlockState(), 3);
            });
        });
        // the player near enough that the wall is drawn: holes are put on what the client has drawn
        run(() -> {
            var server = mc.getSingleplayerServer();
            view = new float[] {0F, 0F};
            server.submit(() -> {
                ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
                put(p, server.overworld(), B.x, O.getY(), O.getZ() + 17.0);
            }).join();
        });
        sleep(120);
        for (GrenadeKind kind : new GrenadeKind[] {GrenadeKind.AIRBURST, GrenadeKind.AP, GrenadeKind.INCENDIARY}) {
            FragSpec s = FragSpec.of(kind);
            run(() -> {
                Tracers.clearFragmentQueue();
            });
            sleep(10);
            run(() -> {
                waited = 0;
                holesBefore = Tracers.holesMadeTotal();
                onServer(mc, () -> FragBurst.burst(s, mc.getSingleplayerServer().overworld(), null, null, new Vec3(B.x, O.getY() + 1.5, O.getZ() + 24.0), AHEAD, 777L));
            });
            TODO.add(() -> Tracers.holesMadeTotal() > holesBefore + 5 || waited++ > 1500);
            sleep(30);
            run(() -> line("8 holes", "kind", kind.key, "rays", FragSpec.RAYS, "holes made", Tracers.holesMadeTotal() - holesBefore, "still queued", Tracers.pendingFragmentHits(),
                    "client packet ms", FragFx.lastHandleNanos / 1e6, "handed over", FragFx.lastHoles, "holes in total", Tracers.holeCount()));
        }
    }

    private static void plan(Minecraft mc) {
        run(() -> arena(mc));
        sleep(40);
        cases(mc);
        flights(mc);
        incendiary(mc);
        holes(mc);
        run(() -> park(mc));
        tracers(mc);
        run(FragStand::times);
        TODO.add(FragStand::done);
    }

    private static void times() {
        for (var e : NANOS_BY.entrySet()) {
            List<Double> v = new ArrayList<>(e.getValue());
            Collections.sort(v);
            double sum = 0;
            for (double d : v) sum += d;
            line("server time per burst, ms", "kind", e.getKey(), "bursts", v.size(), "mean", sum / v.size() / 1e6, "median", v.get(v.size() / 2) / 1e6,
                    "p95", v.get((int) (v.size() * 0.95)) / 1e6, "max", v.get(v.size() - 1) / 1e6, "first", e.getValue().get(0) / 1e6);
        }
    }

    private static boolean done() {
        if (pending != 0) return false;
        try {
            Files.write(DIR.resolve("stand.tsv"), OUT);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, "frag: " + e);
        }
        ClientSmoke.check(true, "frag: числа и кадры в " + DIR);
        ClientSmoke.finish();
        return true;
    }

    private static void shot(String name) {
        var mc = Minecraft.getInstance();
        pending++;
        //? if >=26 {
        net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> write(image, name));
        //?} else {
        /*write(net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget()), name);
        *///?}
    }

    private static void write(com.mojang.blaze3d.platform.NativeImage image, String name) {
        try (image) {
            image.writeToFile(DIR.resolve(name));
            OUT.add("#file\t" + name + "\t" + image.getWidth() + "x" + image.getHeight());
        } catch (java.io.IOException e) {
            NtmArms.LOGGER.warn("[frag] кадр не записан", e);
        } finally {
            pending--;
        }
    }
}
