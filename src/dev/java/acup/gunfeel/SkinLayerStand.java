package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.main.ResourceManager;
import com.mojang.authlib.GameProfile;

import acup.gunfeel.ai.AiPose;
import acup.gunfeel.guard.GuardSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * What a shot at the outer layer of a skin counts as, in the game itself (-PskinStand=<file>: runBlastStand, on 1.21.1
 * runCheckClient). The client draws another player, all of its second layer on and whole, and an FBI agent whose hat is
 * whole, and sends their poses; the player shoots at the forehead, the hat's edge, a sleeve, a trouser leg and the
 * jacket, the guard on. The part is to be the one under the layer for the client and on the server, no hit refused, by a
 * quick connection and a slow one. Then the same client lies: of hits off the bullet's way none is taken, of a chest said
 * to be the head none is counted as one. (The skins' pictures stay the game's own: what is made whole here is their mask,
 * by which the mod knows a pixel that is drawn from one that is not.)
 */
final class SkinLayerStand {
    static final String FILE = System.getProperty("ntmgunfeel.skinStand", "");
    static final boolean ON = !FILE.isEmpty();
    static final long TIMEOUT = 600_000_000_000L;

    private static final int Y = 100, READY = 160, EVERY = 6, ROUNDS = 4, AFTER = 60;
    private static final Vec3 A = new Vec3(0.5, Y, 4.5);

    private enum Lie {
        NONE, ASIDE, HEAD
    }

    private record Phase(String what, int ping, int swing, Lie lie) {
    }

    private static final Phase[] PHASES = { new Phase("связь 0 мс", 0, 0, Lie.NONE), new Phase("связь 150 ±50 мс", 150, 50, Lie.NONE),
            new Phase("обман: мимо пути", 0, 0, Lie.ASIDE), new Phase("обман: всё в голову", 0, 0, Lie.HEAD) };

    /** at a part of the drawn model, {@code aside} of its half width from its middle */
    private record Mark(String what, boolean agent, String part, double aside, byte zone) {
    }

    private static final Mark[] MARKS = { new Mark("игрок, лоб (шляпа)", false, "/hat", 0, ClientHitRules.HEAD),
            new Mark("игрок, край шляпы", false, "/hat", .95, ClientHitRules.HEAD),
            new Mark("игрок, рукав", false, "/right_sleeve", 0, ClientHitRules.LIMB), new Mark("игрок, штанина", false, "/left_pants", 0, ClientHitRules.LIMB),
            new Mark("игрок, куртка", false, "/jacket", 0, ClientHitRules.BODY), new Mark("агент, лоб (шляпа)", true, "/hat", 0, ClientHitRules.HEAD),
            new Mark("агент, край шляпы", true, "/hat", .95, ClientHitRules.HEAD), new Mark("агент, рука", true, "root/right_arm", 0, ClientHitRules.LIMB),
            new Mark("агент, нога", true, "root/left_leg", 0, ClientHitRules.LIMB), new Mark("агент, грудь", true, "root/body", 0, ClientHitRules.BODY) };

    private record Fired(int bullet, Mark mark) {
    }

    /** another player, in the world of a server that has one client */
    private static final class Other extends FakePlayer {
        Other(ServerLevel level) {
            super(level, new GameProfile(new UUID(0, 0), "skinStand"));
            // every layer on, as a player's own options have it
            entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7F);
        }
    }

    private static final SlowWire WIRE = new SlowWire();
    private static final List<String> LINES = new ArrayList<>(List.of("случай\tкуда\tу клиента\tна сервере"));
    private static final List<Fired> FIRED = new ArrayList<>();
    private static Mob agent;
    private static Other other;
    private static int at = -1, t;
    private static long taken, refused;
    private static volatile boolean comparing, done, masked;
    private static volatile Throwable broken;

    private SkinLayerStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        SlowWire.put(mc.getConnection().getConnection().channel().pipeline(), WIRE);
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            try {
                build(server.overworld(), server.getPlayerList().getPlayers().get(0));
            } catch (Throwable x) {
                broken = x;
                done = true;
                return;
            }
            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
                if (done) return;
                try {
                    tick(server.overworld(), server.getPlayerList().getPlayers().get(0));
                } catch (Throwable x) {
                    broken = x;
                    done = true;
                }
            });
        });
    }

    /** the client's frames: the masks once it has the other player, then the end */
    static void frame() throws Exception {
        Minecraft mc = Minecraft.getInstance();
        if (!masked && other != null && mc.level != null && mc.level.getEntity(other.getId()) instanceof AbstractClientPlayer p) {
            //? if >=26 {
            Identifier skin = p.getSkin().body().texturePath();
            //?} else {
            /*Identifier skin = p.getSkin().texture();
            *///?}
            ModelTextureMask.clear();
            whole(skin);
            whole(ResourceManager.fbi_tex);
            masked = true;
        }
        if (!done) return;
        WIRE.ping = WIRE.swing = 0;
        WIRE.lie = null;
        if (broken != null) {
            GunFeel.LOGGER.error("[skin] the stand broke", broken);
            ClientSmoke.check(false, "слой скина: " + broken);
        }
        Files.write(Path.of(FILE), LINES);
        ClientSmoke.finish();
    }

    // the picture's every pixel drawn
    @SuppressWarnings("unchecked")
    private static void whole(Identifier texture) throws ReflectiveOperationException {
        int[] pixels = new int[64 * 64];
        java.util.Arrays.fill(pixels, -1);
        var masks = ModelTextureMask.class.getDeclaredField("TEXTURES");
        masks.setAccessible(true);
        var cache = Class.forName(ModelTextureMask.class.getName() + "$Cache").getDeclaredConstructors()[0];
        cache.setAccessible(true);
        ((java.util.Map<Object, Object>) masks.get(null)).put(texture, cache.newInstance(MaskAlpha.alpha(64, 64, pixels), new java.util.IdentityHashMap<>()));
    }

    // ---------------------------------------------------------------- the server's ticks

    private static void build(ServerLevel level, ServerPlayer p) {
        for (int x = -8; x <= 8; x++) for (int z = -10; z <= 12; z++) for (int y = -1; y <= 6; y++)
            level.setBlock(new BlockPos(x, Y + y, z), (y < 0 ? Blocks.COBBLESTONE : Blocks.AIR).defaultBlockState(), 2);
        level.getEntitiesOfClass(LivingEntity.class, new AABB(BlockPos.containing(A)).inflate(64), e -> e != p).forEach(LivingEntity::discard);
        GuardSettings.fix(GuardSettings.DEFAULTS);
        p.setGameMode(GameType.CREATIVE);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        double y = Y + 1.62 - p.getEyeHeight();
        //? if >=26 {
        p.teleportTo(level, A.x, y, A.z - 8, java.util.Set.of(), 0F, 0F, false);
        var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath("hbm", "entity_fbi"));
        var made = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*p.teleportTo(level, A.x, y, A.z - 8, 0F, 0F);
        var type = BuiltInRegistries.ENTITY_TYPE.get(Identifier.fromNamespaceAndPath("hbm", "entity_fbi"));
        var made = type.create(level);
        *///?}
        if (!(made instanceof Mob m)) throw new IllegalStateException("no agent");
        agent = m;
        m.setNoAi(true);
        m.setPersistenceRequired();
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100_000);
        stand(m, -1.25);
        level.addFreshEntity(m);
        m.setData(AiPose.Sync.TYPE, new AiPose(AiPose.STAND, (byte) 0, (byte) 0, (int) level.getGameTime() - 40, AiPose.HOLD, AiPose.NONE, 0, (short) 0, AiPose.FIGHT));
        Other o = new Other(level);
        o.setGameMode(GameType.SURVIVAL);
        o.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        stand(o, 1.25);
        // the client makes no player it has no word of
        p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(o)));
        level.addNewPlayer(o);
        //? if >=26 {
        o.connection.markClientLoaded();
        //?}
        other = o;
    }

    private static void stand(LivingEntity e, double x) {
        //? if >=26 {
        e.snapTo(A.x + x, Y, A.z, 180F, 0F);
        //?} else {
        /*e.moveTo(A.x + x, Y, A.z, 180F, 0F);
        *///?}
        e.setYBodyRot(180F);
        e.setYHeadRot(180F);
        e.setDeltaMovement(Vec3.ZERO);
        e.setOnGround(true);
        e.setHealth(e.getMaxHealth());
    }

    private static void tick(ServerLevel level, ServerPlayer p) throws Exception {
        if (comparing) return;
        stand(agent, -1.25);
        stand(other, 1.25);
        if (at < 0) {
            if (t++ < READY) return;
            if (!masked) throw new IllegalStateException("the client has no other player");
            next(p);
            return;
        }
        int shots = MARKS.length * ROUNDS;
        if (t % EVERY == 0 && t / EVERY < shots) fire(level, p, MARKS[t / EVERY % MARKS.length]);
        if (t++ < shots * EVERY + AFTER) return;
        comparing = true;
        Minecraft.getInstance().execute(() -> {
            try {
                compare(PHASES[at]);
            } catch (Throwable x) {
                broken = x;
                done = true;
            }
            p.level().getServer().execute(() -> {
                try {
                    next(p);
                } catch (Throwable x) {
                    broken = x;
                    done = true;
                }
                comparing = false;
            });
        });
    }

    private static void next(ServerPlayer p) throws Exception {
        t = 0;
        if (++at == PHASES.length) {
            done = true;
            return;
        }
        Phase f = PHASES[at];
        WIRE.ping = f.ping;
        WIRE.swing = f.swing;
        WIRE.lie = f.lie == Lie.NONE ? null : c -> lied(f.lie, c);
        // the game learns a ping in a minute: this player's has long been so
        var latency = ServerCommonPacketListenerImpl.class.getDeclaredField("latency");
        latency.setAccessible(true);
        latency.setInt(p.connection, f.ping);
        FIRED.clear();
        ClientHitsBase.STAND_LOG.clear();
        ClientHitsBase.WHY.clear();
        ClientHitsBase.standLog = true;
        taken = ClientHitsBase.taken;
        refused = ClientHitsBase.refused;
        Minecraft.getInstance().execute(() -> {
            HitReportsBase.STAND_LOG.clear();
            HitReportsBase.standLog = true;
        });
    }

    private static List<HitReport.Claim> lied(Lie lie, HitReport.Claim c) {
        if (lie == Lie.HEAD) return List.of(new HitReport.Claim(c.entity(), c.age(), c.point(), ClientHitRules.HEAD));
        LivingEntity beside = c.entity() == agent.getId() ? other : agent;
        Vec3 middle = beside.position().add(0, 0.9, 0);
        return List.of(new HitReport.Claim(beside.getId(), c.age(), Vecs.of(middle), c.zone()));
    }

    private static void fire(ServerLevel level, ServerPlayer p, Mark m) {
        // the pose the client drew and sent
        var boxes = ModelHits.worldBoxes(m.agent ? agent : other);
        ModelBox b = null;
        for (ModelBox o : boxes) if (b == null && o.part().endsWith(m.part)) b = o;
        if (b == null) throw new IllegalStateException(m.what + ": not drawn, of " + boxes.stream().map(ModelBox::part).toList());
        double half = (Math.abs(b.ux()) + Math.abs(b.vx()) + Math.abs(b.wx())) / 2, deep = (Math.abs(b.uz()) + Math.abs(b.vz()) + Math.abs(b.wz())) / 2;
        Vec3 eye = p.getEyePosition();
        // on its near side
        Vec3 aim = new Vec3(b.x() + (b.ux() + b.vx() + b.wx()) / 2 + m.aside * half, b.y() + (b.uy() + b.vy() + b.wy()) / 2, b.z() + (b.uz() + b.vz() + b.wz()) / 2 - deep);
        Vec3 d = aim.subtract(eye).normalize();
        BulletConfig round = XFactory50.bmg50_fmj;
        var bullet = new BulletBaseMK4Entity(level, p, round, 10F, -round.spread, eye.x, eye.y, eye.z, d.x, d.y, d.z);
        level.addFreshEntity(bullet);
        FIRED.add(new Fired(bullet.getId(), m));
    }

    // on the client's thread, all the bullets done
    private static void compare(Phase f) {
        ClientHitsBase.standLog = HitReportsBase.standLog = false;
        long yes = ClientHitsBase.taken - taken, no = ClientHitsBase.refused - refused;
        int wrong = 0, heads = 0, blunt = 0;
        for (Fired s : FIRED) {
            int saw = -1, by = -1, counted = -1;
            int id = s.mark.agent ? agent.getId() : other.getId();
            for (int[] h : HitReportsBase.STAND_LOG) if (h[0] == s.bullet && h[1] == id) saw = h[2];
            synchronized (ClientHitsBase.STAND_LOG) {
                for (int[] h : ClientHitsBase.STAND_LOG) if (h[0] == s.bullet && h[1] == id) {
                    by = h[2];
                    counted = h[3];
                }
            }
            LINES.add(f.what + "\t" + s.mark.what + "\t" + name(saw) + "\t" + (by < 0 ? "не по клиенту" : name(counted)));
            // of a client caught at a lie about the head the server says the part by its own pose, by which a limb may be the
            // body: only a head made of another part is the liar's gain
            boolean right = f.lie == Lie.NONE ? counted == s.mark.zone : f.lie == Lie.ASIDE || (counted == ClientHitRules.HEAD) == (s.mark.zone == ClientHitRules.HEAD);
            if (saw != s.mark.zone || !right) wrong++;
            if (f.lie == Lie.HEAD && s.mark.zone == ClientHitRules.LIMB && counted == ClientHitRules.BODY) blunt++;
            if (counted == ClientHitRules.HEAD) heads++;
        }
        String row = String.format(Locale.ROOT, "%s: выстрелов %d, часть не та %d, в голову %d, принято %d, отказов %d %s", f.what, FIRED.size(), wrong, heads, yes, no,
                new java.util.TreeMap<>(ClientHitsBase.WHY));
        if (blunt > 0) row += ", рука или нога засчитана телом " + blunt;
        LINES.add(row);
        int shots = MARKS.length * ROUNDS;
        ClientSmoke.check(FIRED.size() == shots && wrong == 0 && (f.lie == Lie.ASIDE ? yes == 0 && no == shots : no == 0 && yes == shots), "слой скина, " + row);
    }

    private static String name(int zone) {
        return zone == ClientHitRules.HEAD ? "голова" : zone == ClientHitRules.LIMB ? "рука или нога" : zone == ClientHitRules.BODY ? "тело" : "мимо";
    }
}
