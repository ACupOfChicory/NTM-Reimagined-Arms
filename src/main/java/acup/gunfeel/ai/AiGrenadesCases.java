package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import acup.gunfeel.EntityBody;
import acup.gunfeel.PosLong;
import acup.gunfeel.Vecs;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.EntityView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/** Unspawned decision inputs; the working and former code read the same ports. */
final class AiGrenadesCases implements AiGrenadesBase.Staff {
    private final ServerLevel level;
    private final AiGrenadesAlike alike;
    private final PlayerTeam team = new PlayerTeam(new Scoreboard(), "grenadeCases");
    private final Mob mob;
    private final AiBot bot;
    private final List<Body> players = new ArrayList<>();
    private final java.util.Map<Long, SectionCells> sections = new java.util.HashMap<>();
    private final TacticalMapBase map = new TacticalMapBase(-4, 8) {
        @Override public SectionCells cells(long key) { return sections.get(key); }
        @Override protected SectionSnapshot copy(long key, int x, int y, int z, int stamp) { throw new AssertionError(); }
    };
    private VoxelRay.Source src = (x, y, z) -> Voxel.OPEN;

    private AiGrenadesCases(ServerLevel level, AiGrenadesAlike alike) {
        this.level = level;
        this.alike = alike;
        mob = person();
        mob.setPos(0.5, 0, 0.5);
        bot = AiBots.attach(mob, AiProfile.SOLDIER);
        bot.brain = new AiSoldier();
        for (int sx = -2; sx <= 2; sx++) for (int sz = -2; sz <= 2; sz++) {
            short[] pos = new short[256], cols = new short[257];
            for (int i = 0; i < 256; i++) { pos[i] = (short) i; cols[i] = (short) i; }
            cols[256] = 256;
            long key = PosLong.section(sx, 0, sz);
            sections.put(key, new SectionCells(key, 0, pos, new int[256], new short[256], cols, 0));
        }
    }

    private Mob person() {
        return new Zombie(level) {
            @Override public PlayerTeam getTeam() { return team; }
        };
    }

    static void run(ServerLevel level) {
        AiGrenadesAlike alike = AiGrenades.alike;
        if (alike == null) return;
        var live = AiGrenadesBase.LEVELS.remove(level);
        var bots = AiBotsBase.LEVELS.put(level, new AiBots.PerLevel(level));
        boolean trace = AiGrenadesBase.trace, dodge = AiGrenades.dodgeOn;
        try { new AiGrenadesCases(level, alike).run(); }
        finally {
            AiGrenadesBase.LEVELS.remove(level);
            if (live != null) AiGrenadesBase.LEVELS.put(level, live);
            if (bots == null) AiBotsBase.LEVELS.remove(level); else AiBotsBase.LEVELS.put(level, bots);
            AiGrenadesBase.trace = trace;
            AiGrenades.dodgeOn = dodge;
            AiGrenadesBase.journal = null;
            AiGrenadesOld.journal = null;
            AiGrenadesOld.LEVELS.remove(level);
            AiGrenadesOld.notes.clear();
        }
    }

    private AiGrenadesBase.Live grenade(boolean own, double x, double y, double z) {
        var g = new com.hbm.entity.grenade.EntityGrenadeUniversal(level,
                com.hbm.items.weapon.grenade.ItemGrenadeUniversal.make(
                        com.hbm.items.weapon.grenade.ItemGrenadeShell.EnumGrenadeShell.FRAG,
                        com.hbm.items.weapon.grenade.ItemGrenadeFilling.EnumGrenadeFilling.HE,
                        com.hbm.items.weapon.grenade.ItemGrenadeFuze.EnumGrenadeFuze.S3));
        g.setPos(x, y, z);
        if (own) ((net.minecraft.world.entity.projectile.Projectile) g).setOwner(mob);
        var live = AiGrenadesBase.joined(level, EntityBody.of(g));
        live.burst = new acup.gunfeel.Vec3d(x, y, z);
        live.burstRef = new Vec3(x, y, z);
        return live;
    }

    private void danger() {
        alike.beforeDecision(level, bot);
        var answer = AiGrenadesBase.dangerNow(this, level, bot.body, bot, 10, AiGrenades.dodgeOn,
                (r, c, o) -> new AiGrenades.Danger((Vec3) r, c, o));
        alike.danger(level, bot, 10, answer, src);
    }

    private void refuge(Vec3 burst) {
        var tried = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        alike.beforeDecision(level, null);
        long answer = AiGrenadesBase.refugeNow(this, level, bot.body, burst, Vecs.of(burst), 12, false, tried);
        alike.refuge(level, mob, burst, 12, false, tried, answer, map, src);
    }

    private void near(double x, double down) {
        AiGrenadesBase.ownNear(this, level, src, bot.body, x, 0, 0.5, down);
    }

    private static void field(AiSoldier soldier, String name, Object value) {
        set(soldier, name, value);
    }

    private static void set(Object object, String name, Object value) {
        try {
            var field = object.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(object, value);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static Object make(Class<?> outer, String name, Object... args) {
        try {
            Class<?> type = Class.forName(outer.getName() + "$" + name);
            for (var ctor : type.getDeclaredConstructors()) if (ctor.getParameterCount() == args.length) {
                ctor.setAccessible(true);
                return ctor.newInstance(args);
            }
            throw new AssertionError(type);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    @SuppressWarnings("unchecked")
    private static <K, V> java.util.Map<K, V> values(Class<?> type, Object object, String name) {
        try {
            var field = type.getDeclaredField(name); field.setAccessible(true);
            return (java.util.Map<K, V>) field.get(object);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    /** Only input records are installed; keeps itself still runs in Entry, Bunker and Hatch. */
    private void keeps(AiGrenadesBase.Live grenade) {
        var burst = grenade.burst;
        Object token = grenade.burstRef;
        grenade.burst = new acup.gunfeel.Vec3d(100, 0, 0.5);
        grenade.burstRef = new Vec3(100, 0, 0.5);
        try {
            for (Class<?> type : new Class<?>[] {AiEntry.class, AiBunker.class, AiHatch.class}) {
                String name = type == AiEntry.class ? "OPS" : "LEVELS";
                java.util.Map<ServerLevel, Object> levels = values(type, null, name);
                Object op, input;
                if (type == AiEntry.class) {
                    op = make(type, "Op");
                    input = java.util.Map.of(0L, op);
                } else {
                    op = type == AiBunker.class ? make(type, "Op", "case", null, null, null, 0L, 0L)
                            : make(type, "Op", "case", new AiHatch.Shaft(0, PosLong.block(0, -1, 0), 0, 0, null, 0, 0), List.of(), null, 0L);
                    input = make(type, "PerLevel");
                    values(input.getClass(), input, "ops").put("case", op);
                }
                set(op, "fragId", grenade.e.id());
                Object saved = levels.put(level, input);
                try { danger(); }
                finally { if (saved == null) levels.remove(level); else levels.put(level, saved); }
            }
        } finally { grenade.burst = burst; grenade.burstRef = token; }
    }

    private void run() {
        AiGrenadesBase.trace = false;
        AiGrenades.dodgeOn = false; danger(); AiGrenades.dodgeOn = true; danger();
        var foreign = grenade(false, 1, 0, 0.5);
        var projectile = EntityBody.entity(foreign.e);
        for (double x : new double[] {5, Math.nextUp(5.0), 24, Math.nextUp(24.0), Double.NaN}) {
            projectile.setPos(mob.getX() + x, mob.getEyeY(), mob.getZ());
            for (boolean wall : new boolean[] {false, true}) {
                src = wall ? (a, b, c) -> a == 3 ? Voxel.SOLID | Voxel.SIGHT : Voxel.OPEN : (a, b, c) -> Voxel.OPEN;
                foreign.known.clear(); danger();
                foreign.known.clear(); AiGrenadesBase.knows(this, src, bot.body, foreign);
                AiGrenadesBase.knows(this, src, bot.body, foreign);
            }
        }
        AiGrenadesBase.LEVELS.remove(level);
        var own = grenade(true, 8.5, 0, 0.5);
        keeps(own);
        bot.mover.goTo(PosLong.block(8, 0, 0), 0, 1); danger();
        AiSoldier soldier = (AiSoldier) bot.brain;
        field(soldier, "downGrenade", own.e.id());
        field(soldier, "downHeight", 0.6);
        field(soldier, "throwUntil", Long.MAX_VALUE / 2);
        AiGrenadesBase.trace = true; danger();
        src = (x, y, z) -> Voxel.OPEN; danger(); danger();
        field(soldier, "downHeight", 0.0); soldier.throwNote = "throw"; danger();
        AiGrenadesBase.trace = false;

        var tried = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        Vec3 burst = new Vec3(-1, 0, 0.5);
        AiGrenadesBase.rings(this, map, src, bot.body, burst, Vecs.of(burst), 1e6, true, tried, List.of());
        AiGrenadesBase.rings(this, map, src, bot.body, burst, Vecs.of(burst), 12, false, tried, List.of());
        AiGrenadesBase.LEVELS.remove(level); refuge(burst);
        for (double[] p : new double[][] {{16, 0}, {-16, 0}, {0, 16}, {0, -16}}) grenade(true, p[0], 0, p[1]);
        refuge(burst);
        AiGrenades.othersReach(level, mob, burst, PosLong.block(16, 0, 0));
        var equal = grenade(false, burst.x, burst.y, burst.z);
        var same = grenade(false, burst.x, burst.y, burst.z); same.burstRef = burst;
        AiGrenades.othersReach(level, mob, burst, PosLong.block(0, 0, 0));
        equal.burst = null; equal.burstRef = null;
        AiGrenades.othersReach(level, mob, burst, PosLong.block(0, 0, 0));

        // The cheap ally checks precede any shield rays.
        Mob friend = person(); friend.setPos(100, 0, 0.5);
        AiBot ally = AiBots.attach(friend, AiProfile.SOLDIER);
        AiSoldier mind = new AiSoldier(); ally.brain = mind;
        ally.mover.goTo(PosLong.block(40, 0, 0), 0, 1); near(40, 0);
        ally.mover.goTo(Long.MIN_VALUE, 0, 1);
        mind.spot = new CoverQuery.Spot(PosLong.block(40, 0, 0), 0, 0, false, Long.MIN_VALUE, new long[0]); near(40, 0);
        mind.spot = new CoverQuery.Spot(PosLong.block(90, 0, 0), 0, 0, false, PosLong.block(40, 0, 0), new long[0]); near(40, 0);
        mind.spot = null;
        boolean[] spectator = {false};
        var player = new net.neoforged.neoforge.common.util.FakePlayer(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "grenadeCases")) {
            @Override public PlayerTeam getTeam() { return team; }
            @Override public boolean isSpectator() { return spectator[0]; }
        };
        player.setPos(40, 0, 0.5); players.add(EntityBody.of(player)); near(40, 0);
        spectator[0] = true; near(40, 0);
        players.clear(); near(8.5, 0.6);
    }

    @Override public AiGrenadesBase.DecisionObserver decisions() { return alike; }
    @Override public VoxelRay.Source voxels(Object level) { return src; }
    @Override public TacticalMapBase map(Object level) { return map; }
    @Override public java.util.Collection<? extends AiBotBase> bots(Object level) { return AiGrenades.STAFF.bots(level); }
    @Override public EntityView entities(Object level) {
        return new EntityView() {
            @Override public Body byId(int id) { return null; }
            @Override public int players(Body[] out) {
                if (out.length < players.size()) return -players.size();
                for (int i = 0; i < players.size(); i++) out[i] = players.get(i);
                return players.size();
            }
            @Override public int near(int kind, double x0, double y0, double z0, double x1, double y1, double z1, Body[] out) { return 0; }
        };
    }
    @Override public boolean own(Body mob, Body other) { return AiGrenades.STAFF.own(mob, other); }
    @Override public CoverQuery.Spot spot(AiBotBase bot) { return AiGrenades.STAFF.spot(bot); }
    @Override public boolean soldier(AiBotBase bot) { return AiGrenades.STAFF.soldier(bot); }
    @Override public boolean downFor(AiBotBase bot, Body grenade) { return AiGrenades.STAFF.downFor(bot, grenade); }
    @Override public double downShield(AiBotBase bot, long tick) { return AiGrenades.STAFF.downShield(bot, tick); }
    @Override public String downWhy(AiBotBase bot, long tick) { return AiGrenades.STAFF.downWhy(bot, tick); }
    @Override public String throwNote(AiBotBase bot) { return AiGrenades.STAFF.throwNote(bot); }
    @Override public void appendThrowNote(AiBotBase bot, String text) { AiGrenades.STAFF.appendThrowNote(bot, text); }
    @Override public boolean keeps(Object level, AiBotBase bot, int id, Object burst, VoxelRay.Source src, int kind) {
        return AiGrenades.STAFF.keeps(level, bot, id, burst, src, kind);
    }
}
