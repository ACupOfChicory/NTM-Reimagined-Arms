package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.datafixers.util.Pair;

import acup.gunfeel.ai.AiPose;
import acup.gunfeel.guard.GuardSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.armortrim.ArmorTrim;
import net.minecraft.world.item.armortrim.TrimMaterials;
import net.minecraft.world.item.armortrim.TrimPatterns;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The hitbox of worn armour against what is drawn, in the game itself (-PwornStand=<file.tsv>, runCheckClient): a player,
 * a zombie, a skeleton, a bot of the mob AI and an armour stand put on every set in turn. What is drawn is found without
 * the mod's capture: the mob's own renderer draws it once more into a list of triangles, and a ray stops at the first
 * opaque pixel of a texture. The same rays (a quarter of a pixel apart, from the shooter's eye, the side and the back) go
 * at the hitbox. Then shots: a ray by the armour, up to half a pixel off it, is to pass, one on its very edge to hit, by
 * the server's hitbox for every set, and by real bullets in iron.
 */
final class WornHitStand {
    static final String FILE = System.getProperty("ntmgunfeel.wornStand", "");
    static final boolean ON = !FILE.isEmpty();
    static final long TIMEOUT = 600_000_000_000L;

    private static final int Y = 100, READY = 100, SETTLE = 12, AIMS = 40, BULLETS = 4;
    private static final double PX = 1 / 16., STEP = PX / 4;
    private static final Vec3 A = new Vec3(0.5, Y, 4.5);
    private static final String[] WHO = { "игрок", "зомби", "скелет", "бот", "стойка" };
    private static final EquipmentSlot[] SLOTS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

    /** how: "" plain, "trim", "glint", "glow"; vanilla: judged, NTM's are only written down */
    private record Set4(String name, String[] items, String how, boolean vanilla) {
    }

    private static Set4 vanilla(String material, String how) {
        return new Set4(material + (how.isEmpty() ? "" : "+" + how), new String[] { "minecraft:" + material + "_helmet", "minecraft:" + material + "_chestplate",
                "minecraft:" + material + "_leggings", "minecraft:" + material + "_boots" }, how, true);
    }

    private static Set4 only(int slot) {
        String[] all = vanilla("iron", "").items, one = new String[4];
        one[slot] = all[slot];
        return new Set4(all[slot].substring(10), one, "", true);
    }

    private static Set4 ntm(String set) {
        return new Set4("ntm " + set, new String[] { "hbm:" + set + "_helmet", "hbm:" + set + "_plate", "hbm:" + set + "_legs", "hbm:" + set + "_boots" }, "", false);
    }

    private static final Set4[] SETS = { new Set4("без брони", new String[4], "", true), vanilla("leather", ""), vanilla("chainmail", ""), vanilla("iron", ""),
            vanilla("golden", ""), vanilla("diamond", ""), vanilla("netherite", ""), new Set4("turtle_helmet", new String[] { "minecraft:turtle_helmet", null, null, null }, "", true),
            only(0), only(1), only(2), only(3), vanilla("iron", "trim"), vanilla("iron", "glint"), vanilla("iron", "glow"), ntm("steel"), ntm("t51") };

    /** kind: 0 by the armour, 1 on its edge, 2 a pixel and more inside it */
    private record Aim(int who, Vec3 at, int kind) {
        boolean hit() {
            return kind > 0;
        }
    }

    private static final String[] KINDS = { "рядом", "в край", "вглубь" };

    private static final class Other extends FakePlayer {
        Other(ServerLevel level) {
            super(level, new GameProfile(new UUID(0, 0), "wornStand"));
            entityData.set(DATA_PLAYER_MODE_CUSTOMISATION, (byte) 0x7F);
        }
    }

    private static final List<String> LINES = new ArrayList<>(List.of("набор\tкто\tвид\tлишнее, px²\tпотеряно, px²\tшире на, px\tближе на, px\tрамка F3+B шире на, px\tчасти лишнего, px²"));
    private static final LivingEntity[] WORN = new LivingEntity[WHO.length];
    private static Vec3 eye;
    private static int at = -1, t;
    // the server asks for a set to be measured, the client answers with where to shoot
    private static volatile int wanted = -1;
    private static volatile List<Aim> aims;
    private static int frames;
    private static List<Aim> bullets;
    private static final List<int[]> FIRED = new ArrayList<>();
    private static final List<String> WAYS = new ArrayList<>();
    private static final List<EntityBulletBaseMK4> FLYING = new ArrayList<>();
    private static final List<StringBuilder> LIVES = new ArrayList<>();
    private static final double[] WORST = new double[3];
    private static final int[] CLIP = new int[4], SHOT = new int[4], HAIR = new int[1];
    private static volatile boolean done;
    private static volatile Throwable broken;

    private WornHitStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        LINES.add("# пак шейдеров: " + RenderPort1211.irisPack());
        NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, e -> {
            // the buffers the mobs are drawn into: Iris changes them for the level's pass
            String buffers = "# буфер мира: " + mc.renderBuffers().bufferSource().getClass().getName();
            if (!done && wanted >= 0 && !LINES.contains(buffers)) LINES.add(buffers);
        });
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Pre.class, e -> still());
        NeoForge.EVENT_BUS.addListener(RenderFrameEvent.Post.class, e -> {
            if (done || wanted < 0 || aims != null) return;
            try {
                if (dressed(SETS[wanted]) && ++frames > 3) aims = measure(SETS[wanted], e.getPartialTick().getGameTimeDeltaPartialTick(true));
            } catch (Throwable x) {
                fail(x);
            }
        });
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            try {
                build(server.overworld(), server.getPlayerList().getPlayers().get(0));
            } catch (Throwable x) {
                fail(x);
                return;
            }
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                if (done) return;
                try {
                    tick(server.overworld(), server.getPlayerList().getPlayers().get(0));
                } catch (Throwable x) {
                    fail(x);
                }
            });
        });
    }

    private static void fail(Throwable x) {
        if (broken == null) broken = x;
        done = true;
    }

    static void frame() throws Exception {
        if (!done) return;
        if (broken != null) {
            GunFeel.LOGGER.error("[worn] the stand broke", broken);
            ClientSmoke.check(false, "броня: " + broken);
        } else {
            ClientSmoke.check(WORST[0] <= 0.3 && WORST[1] <= 0.3 && WORST[2] <= 0.3, String.format(Locale.ROOT,
                    "обычная броня: хитбокс шире нарисованного до %.2f px, ближе до %.2f px, рамка F3+B шире до %.2f px", WORST[0], WORST[1], WORST[2]));
            ClientSmoke.check(CLIP[0] == 0 && CLIP[2] == CLIP[3] && CLIP[3] > 0, "сервер, лучи: рядом с бронёй попало " + CLIP[0] + " из " + CLIP[1] + ", в броню попало " + CLIP[2] + " из " + CLIP[3]
                    + " (на 1/8 px в стороне " + HAIR[0] + ")");
            ClientSmoke.check(SHOT[0] == 0 && SHOT[2] == SHOT[3] && SHOT[3] > 0, "пули, железо: рядом с бронёй попало " + SHOT[0] + " из " + SHOT[1] + ", в броню попало " + SHOT[2] + " из " + SHOT[3]);
        }
        Files.write(Path.of(FILE), LINES);
        ClientSmoke.finish();
    }

    // ---------------------------------------------------------------- the server's ticks

    private static void build(ServerLevel level, ServerPlayer p) {
        for (int x = -9; x <= 9; x++) for (int z = -10; z <= 12; z++) for (int y = -1; y <= 6; y++)
            // no floor under the shooter, whose eyes are at the armour's height
            level.setBlock(new BlockPos(x, Y + y, z), (y < 0 && z > -2 ? Blocks.COBBLESTONE : Blocks.AIR).defaultBlockState(), 2);
        level.getEntitiesOfClass(LivingEntity.class, new AABB(BlockPos.containing(A)).inflate(64), e -> e != p).forEach(LivingEntity::discard);
        GuardSettings.fix(GuardSettings.DEFAULTS);
        // a creative player's bullet breaks an armour stand at once
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().mayfly = p.getAbilities().flying = p.getAbilities().invulnerable = true;
        p.onUpdateAbilities();
        p.teleportTo(level, A.x, Y + 1.2 - p.getEyeHeight(), A.z - 9, 0F, 0F);
        for (int i = 0; i < WHO.length; i++) {
            LivingEntity e = switch (i) {
                case 0 -> new Other(level);
                case 1 -> EntityType.ZOMBIE.create(level);
                case 2 -> EntityType.SKELETON.create(level);
                case 3 -> (LivingEntity) BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("hbm", "entity_fbi")).create(level);
                default -> EntityType.ARMOR_STAND.create(level);
            };
            WORN[i] = e;
            if (e instanceof Mob m) {
                m.setNoAi(true);
                m.setPersistenceRequired();
                m.setSilent(true);
            }
            if (e.getAttribute(Attributes.MAX_HEALTH) != null) e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            stand(i);
            if (e instanceof Other o) {
                o.setGameMode(GameType.SURVIVAL);
                p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(o)));
                level.addNewPlayer(o);
            } else level.addFreshEntity(e);
            if (i == 3) e.setData(AiPose.Sync.TYPE, new AiPose(AiPose.STAND, (byte) 0, (byte) 0, (int) level.getGameTime() - 40, AiPose.HOLD, AiPose.NONE, 0, (short) 0, AiPose.CALM));
        }
    }

    private static void stand(int i) {
        LivingEntity e = WORN[i];
        e.moveTo(A.x + (i - 2) * 2.5, Y, A.z, 180F, 0F);
        e.setYBodyRot(180F);
        e.setYHeadRot(180F);
        e.setDeltaMovement(Vec3.ZERO);
        e.setOnGround(true);
        e.clearFire();
        e.setHealth(e.getMaxHealth());
    }

    private static void wear(ServerLevel level, ServerPlayer p, Set4 set) {
        var trims = level.registryAccess();
        for (LivingEntity e : WORN) {
            var sent = new ArrayList<Pair<EquipmentSlot, ItemStack>>();
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                int s = Arrays.asList(SLOTS).indexOf(slot);
                if (slot == EquipmentSlot.BODY) continue;
                ItemStack item = ItemStack.EMPTY;
                if (s >= 0 && set.items[s] != null) {
                    item = new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(set.items[s])).orElseThrow(() -> new IllegalStateException(set.items[s])));
                    if (set.how.equals("glint")) item.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
                    if (set.how.equals("trim")) item.set(DataComponents.TRIM, new ArmorTrim(trims.lookupOrThrow(Registries.TRIM_MATERIAL).getOrThrow(TrimMaterials.GOLD),
                            trims.lookupOrThrow(Registries.TRIM_PATTERN).getOrThrow(TrimPatterns.COAST)));
                }
                e.setItemSlot(slot, item);
                sent.add(Pair.of(slot, item.copy()));
            }
            e.setGlowingTag(set.how.equals("glow"));
            // a fake player does not tick, and so does not send what it wears
            p.connection.send(new ClientboundSetEquipmentPacket(e.getId(), sent));
        }
    }

    private static void tick(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < WORN.length; i++) stand(i);
        t++;
        if (at < 0) {
            if (t < READY) return;
            next(level, p);
        } else if (bullets != null) {
            for (int i = 0; i < FLYING.size(); i++) {
                var b = FLYING.get(i);
                if (LIVES.get(i).length() < 90 && LIVES.get(i).indexOf("DIS") < 0) LIVES.get(i).append(String.format(Locale.ROOT, " %d:%.1f%s", b.ticksInAir, b.getZ(), b.isRemoved() ? "DIS" : ""));
            }
            // one bullet a tick, then the time for the last to fly and for the client's word of it
            if (t <= bullets.size()) fire(level, p, bullets.get(t - 1), t - 1);
            else if (t > bullets.size() + 40) {
                count();
                bullets = null;
                next(level, p);
            }
        } else if (t == SETTLE) {
            eye = p.getEyePosition();
            aims = null;
            wanted = at;
        } else if (wanted == at && aims != null) {
            // the measure held the frames up: the poses are to come again
            wanted = -1;
            t = SETTLE + 1;
        } else if (wanted < 0 && aims != null && t == 2 * SETTLE) {
            Set4 set = SETS[at];
            // the pose the client has sent by now, with this set on
            if (set.vanilla) for (Aim a : aims) {
                boolean hit = ModelHits.clip(WORN[a.who], eye, eye.add(a.at.subtract(eye).scale(1.5)), WORN[a.who].getBoundingBox()).isPresent();
                if (!hit && a.hit() && beside(a)) {
                    hit = true;
                    HAIR[0]++;
                }
                if (hit != a.hit()) LINES.add("# луч сервера\t" + set.name + "\t" + WHO[a.who] + "\t" + KINDS[a.kind] + "\t" + (hit ? "попал" : "мимо") + "\t"
                        + a.at.subtract(WORN[a.who].position()).scale(16));
                CLIP[a.hit() ? 3 : 1]++;
                if (hit) CLIP[a.hit() ? 2 : 0]++;
            }
            if (set.name.equals("iron")) {
                bullets = few(aims);
                FIRED.clear();
                ClientHitsBase.STAND_LOG.clear();
                ClientHitsBase.STAND_SELF.clear();
                ClientHitsBase.STAND_LEFT.clear();
                ClientHitsBase.WHY.clear();
                ClientHitsBase.standLog = true;
                HitReportsBase.standLog = true;
                t = 0;
            } else next(level, p);
        } else if (t > 600) throw new IllegalStateException("no measure of " + SETS[at].name);
    }

    /** the arms sway between two frames, and the server has another frame's pose: an edge an eighth of a pixel off is the same edge */
    private static boolean beside(Aim a) {
        for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) {
            Vec3 at = a.at.add(x * PX / 8, y * PX / 8, 0);
            if (ModelHits.clip(WORN[a.who], eye, eye.add(at.subtract(eye).scale(1.5)), WORN[a.who].getBoundingBox()).isPresent()) return true;
        }
        return false;
    }

    private static void next(ServerLevel level, ServerPlayer p) {
        t = 0;
        if (++at == SETS.length) done = true;
        else wear(level, p, SETS[at]);
    }

    /** BULLETS of each kind for each wearer, spread over the aims */
    private static List<Aim> few(List<Aim> all) {
        var out = new ArrayList<Aim>();
        for (int who = 0; who < WORN.length; who++) for (int k = 0; k < KINDS.length; k++) {
            int w = who, kind = k;
            var some = all.stream().filter(a -> a.who == w && a.kind == kind).toList();
            for (int i = 0; i < BULLETS && !some.isEmpty(); i++) out.add(some.get((2 * i + 1) * some.size() / (2 * BULLETS)));
        }
        return out;
    }

    private static void fire(ServerLevel level, ServerPlayer p, Aim a, int n) {
        Vec3 from = p.getEyePosition(), d = a.at.subtract(from).normalize();
        BulletConfig round = XFactory50.bmg50_fmj;
        var bullet = new EntityBulletBaseMK4(level, p, round, 1F, -round.spread, from.x, from.y, from.z, d.x, d.y, d.z);
        Vec3 way = bullet.getDeltaMovement(), to = from.add(way.normalize().scale(a.at.distanceTo(from) * 1.5));
        // the bullet's own way: how far it passes from the aim, and whether the server's hitbox is on it
        double off = a.at.subtract(from).cross(way.normalize()).length() / PX;
        WAYS.add(String.format(Locale.ROOT, "%.3f px от цели, ход %.2f, хитбокс на пути: %s", off, way.length(),
                ModelHits.clip(WORN[a.who], from, to, WORN[a.who].getBoundingBox()).isPresent() ? "да" : "нет"));
        boolean added = level.addFreshEntity(bullet);
        FLYING.add(bullet);
        LIVES.add(new StringBuilder(added ? "" : "не принята миром"));
        FIRED.add(new int[] { bullet.getId(), n });
    }

    private static void count() {
        ClientHitsBase.standLog = HitReportsBase.standLog = false;
        Set<Integer> server = new HashSet<>(), self = new HashSet<>(), client = new HashSet<>();
        synchronized (ClientHitsBase.STAND_LOG) {
            for (int[] h : ClientHitsBase.STAND_LOG) server.add(h[0]);
        }
        synchronized (ClientHitsBase.STAND_SELF) {
            for (int[] h : ClientHitsBase.STAND_SELF) self.add(h[0]);
        }
        for (int[] h : List.copyOf(HitReportsBase.STAND_LOG)) client.add(h[0]);
        for (int k = 0; k < FIRED.size(); k++) {
            int id = FIRED.get(k)[0];
            Aim a = bullets.get(FIRED.get(k)[1]);
            boolean hit = server.contains(id) || self.contains(id);
            SHOT[a.hit() ? 3 : 1]++;
            if (hit) SHOT[a.hit() ? 2 : 0]++;
            LINES.add("# пуля\t" + WHO[a.who] + "\t" + String.format(Locale.ROOT, "%.2f", (a.at.y - Y) / PX) + " px от пола\t" + KINDS[a.kind] + "\t" + (hit ? "попала" : "мимо") + "\tклиент: " + (client.contains(id) ? "да" : "нет")
                    + "\tсервер сам: " + (self.contains(id) ? "да" : "нет") + "\t" + ClientHitsBase.STAND_LEFT.getOrDefault(id, "-") + "\t" + WAYS.get(k) + "\tтик:z" + LIVES.get(k)
                    + "\tждала " + ClientHitsBase.STAND_WAITED.getOrDefault(id, 0));
        }
        LINES.add("# отказы: " + new java.util.TreeMap<>(ClientHitsBase.WHY));
    }

    // ---------------------------------------------------------------- the client's frames

    private static LivingEntity mine(int i) {
        var level = Minecraft.getInstance().level;
        return WORN[i] != null && level != null && level.getEntity(WORN[i].getId()) instanceof LivingEntity e ? e : null;
    }

    /** the arms sway by the mob's age: it is kept, so a pose sent a few ticks ago is the one drawn now */
    private static void still() {
        for (int i = 0; i < WORN.length; i++) {
            LivingEntity e = mine(i);
            if (e != null) e.tickCount = 40;
        }
    }

    private static boolean dressed(Set4 set) {
        for (int i = 0; i < WORN.length; i++) {
            LivingEntity e = mine(i);
            if (e == null || e.isCurrentlyGlowing() != set.how.equals("glow")) return frames(0);
            for (int s = 0; s < 4; s++) {
                ItemStack item = e.getItemBySlot(SLOTS[s]);
                String has = item.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(item.getItem()).toString();
                if (!java.util.Objects.equals(has, set.items[s]) || has != null && item.has(DataComponents.TRIM) != set.how.equals("trim")) return frames(0);
            }
        }
        return true;
    }

    private static boolean frames(int n) {
        frames = n;
        return false;
    }

    /** a drawn triangle: its corners, their texture coordinates, its picture (null: opaque all over), armour or not */
    private record Tri(double[] p, double[] uv, NativeImage image, boolean armour) {
        /** how far along the ray the triangle's opaque pixel is met, 2: not */
        double clip(double ox, double oy, double oz, double dx, double dy, double dz) {
            double ax = p[3] - p[0], ay = p[4] - p[1], az = p[5] - p[2], bx = p[6] - p[0], by = p[7] - p[1], bz = p[8] - p[2];
            double hx = dy * bz - dz * by, hy = dz * bx - dx * bz, hz = dx * by - dy * bx, det = ax * hx + ay * hy + az * hz;
            if (Math.abs(det) < 1e-14) return 2;
            double sx = ox - p[0], sy = oy - p[1], sz = oz - p[2], u = (sx * hx + sy * hy + sz * hz) / det;
            if (u < 0 || u > 1) return 2;
            double qx = sy * az - sz * ay, qy = sz * ax - sx * az, qz = sx * ay - sy * ax, v = (dx * qx + dy * qy + dz * qz) / det;
            if (v < 0 || u + v > 1) return 2;
            double t = (bx * qx + by * qy + bz * qz) / det;
            if (t < 0 || t > 1) return 2;
            return opaque(u, v) ? t : 2;
        }

        /** a drawn pixel there or a hair beside it: the points on a pixel's very edge are both its neighbours' */
        boolean touches(double u, double v) {
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++)
                if (opaque(Math.clamp(u + x * 1e-3, 1e-4, 1 - 1e-4), Math.clamp(v + y * 1e-3, 1e-4, 1 - 1e-4))) return true;
            return false;
        }

        /** the picture's pixel there is drawn */
        boolean opaque(double u, double v) {
            if (image == null) return true;
            double tu = uv[0] + u * (uv[2] - uv[0]) + v * (uv[4] - uv[0]), tv = uv[1] + u * (uv[3] - uv[1]) + v * (uv[5] - uv[1]);
            int x = Math.clamp((int) Math.floor(tu * image.getWidth()), 0, image.getWidth() - 1), y = Math.clamp((int) Math.floor(tv * image.getHeight()), 0, image.getHeight() - 1);
            // the shaders of the entities drop a pixel under 0.1
            return (image.getPixelRGBA(x, y) >>> 24) >= 26;
        }
    }

    private static final class Drawn implements VertexConsumer {
        final RenderType type;
        final List<double[]> at = new ArrayList<>();

        Drawn(RenderType type) {
            this.type = type;
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) {
            at.add(new double[] { x, y, z, 0, 0 });
            return this;
        }

        @Override public VertexConsumer setUv(float u, float v) {
            double[] last = at.getLast();
            last[3] = u;
            last[4] = v;
            return this;
        }

        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    private static final Map<ResourceLocation, NativeImage> IMAGES = new HashMap<>();

    private static NativeImage image(ResourceLocation id) {
        return IMAGES.computeIfAbsent(id, k -> {
            try (var in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(k).open()) {
                return NativeImage.read(in);
            } catch (java.io.IOException x) {
                throw new java.io.UncheckedIOException(x);
            }
        });
    }

    /** the mob as its renderer draws it, in the world; the glint and the trim lie over the armour and are left out */
    @SuppressWarnings("unchecked")
    private static List<Tri> drawn(LivingEntity e, float partial) {
        var buffers = new ArrayList<Drawn>();
        MultiBufferSource into = type -> {
            for (Drawn d : buffers) if (d.type == type) return d;
            var d = new Drawn(type);
            buffers.add(d);
            return d;
        };
        var renderer = (EntityRenderer<LivingEntity>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e);
        renderer.render(e, e.getYRot(), partial, new PoseStack(), into, 0xF000F0);
        var out = new ArrayList<Tri>();
        for (Drawn d : buffers) {
            ResourceLocation texture = ModelTextureMask.texture(d.type);
            if (d.type.format() != DefaultVertexFormat.NEW_ENTITY || texture == null || texture.getPath().contains("glint") || texture.getPath().startsWith("textures/atlas/")) continue;
            NativeImage image = image(texture);
            boolean armour = texture.getPath().contains("models/armor/");
            int each = d.type.mode() == VertexFormat.Mode.QUADS ? 4 : 3;
            for (int i = 0; i + each <= d.at.size(); i += each) {
                out.add(tri(e, d.at, i, i + 1, i + 2, image, armour));
                if (each == 4) out.add(tri(e, d.at, i, i + 2, i + 3, image, armour));
            }
        }
        return out;
    }

    private static Tri tri(LivingEntity e, List<double[]> v, int a, int b, int c, NativeImage image, boolean armour) {
        double[] p = new double[9], uv = new double[6];
        int n = 0;
        for (int i : new int[] { a, b, c }) {
            double[] q = v.get(i);
            p[n * 3] = q[0] + e.getX();
            p[n * 3 + 1] = q[1] + e.getY();
            p[n * 3 + 2] = q[2] + e.getZ();
            uv[n * 2] = q[3];
            uv[n * 2 + 1] = q[4];
            n++;
        }
        return new Tri(p, uv, image, armour);
    }

    private static final int W = (int) Math.round(2.2 / STEP), H = (int) Math.round(2.5 / STEP);

    /** rays through a net of points on a plane through the mob: right (rx, rz) and up; from one point, or side by side */
    private record View(String name, Vec3 centre, double rx, double rz, Vec3 from) {
        Vec3 cell(int i, int j) {
            double a = (i - W / 2 + .5) * STEP;
            return new Vec3(centre.x + a * rx, centre.y - 0.15 + (j + .5) * STEP, centre.z + a * rz);
        }

        // the way the rays go, level: right turned
        Vec3 way() {
            return new Vec3(-rz, 0, rx);
        }

        Vec3 start(Vec3 cell) {
            return from != null ? from : cell.subtract(way().scale(4));
        }

        int[] cellOf(double x, double y, double z) {
            Vec3 p = new Vec3(x, y, z);
            if (from != null) p = from.add(p.subtract(from).scale(centre.subtract(from).dot(way()) / p.subtract(from).dot(way())));
            Vec3 d = p.subtract(centre);
            return new int[] { (int) Math.floor((d.x * rx + d.z * rz) / STEP + W / 2.), (int) Math.floor((d.y + 0.15) / STEP) };
        }
    }

    private static List<Aim> measure(Set4 set, float partial) {
        var out = new ArrayList<Aim>();
        for (int who = 0; who < WORN.length; who++) {
            LivingEntity e = mine(who);
            var tris = drawn(e, partial);
            var boxes = ModelHits.worldBoxes(e);
            double frame = frame(tris, ModelHits.outlines(e));
            if (boxes.isEmpty()) throw new IllegalStateException(WHO[who] + ": no pose, " + set.name);
            Vec3 c = e.position();
            for (View view : List.of(new View("спереди", c, 1, 0, eye), new View("сбоку", c, 0, 1, null), new View("сзади", c, -1, 0, null)))
                compare(set, who, view, tris, boxes, frame, out);
        }
        return out;
    }

    /**
     * how far F3+B's lines go off what is drawn, in pixels, in space: a face seen edge-on (a helmet's front from the side)
     * has no width in a view, though the lines round it are right. The drawn is taken by points, a quarter of a pixel apart
     */
    private static double frame(List<Tri> tris, List<Vec3d[]> edges) {
        Map<Long, List<double[]>> near = new HashMap<>();
        for (Tri t : tris) {
            double[] p = t.p;
            double a = Math.sqrt(sq(p[3] - p[0]) + sq(p[4] - p[1]) + sq(p[5] - p[2])), b = Math.sqrt(sq(p[6] - p[0]) + sq(p[7] - p[1]) + sq(p[8] - p[2]));
            int n = Math.max(1, (int) Math.ceil(a / STEP)), m = Math.max(1, (int) Math.ceil(b / STEP));
            for (int i = 0; i <= n; i++) for (int j = 0; j <= m; j++) {
                double u = (double) i / n, v = (double) j / m;
                if (u + v > 1 + 1e-9 || !t.touches(u, v)) continue;
                double[] q = { p[0] + u * (p[3] - p[0]) + v * (p[6] - p[0]), p[1] + u * (p[4] - p[1]) + v * (p[7] - p[1]), p[2] + u * (p[5] - p[2]) + v * (p[8] - p[2]) };
                near.computeIfAbsent(cube(q[0], q[1], q[2], 0, 0, 0), k -> new ArrayList<>()).add(q);
            }
        }
        double worst = 0;
        for (Vec3d[] edge : edges) for (Vec3d p : edge) {
            // nothing drawn in the cubes round it: five pixels off, that is far
            double best = sq(5 * PX);
            for (int x = -1; x <= 1; x++) for (int y = -1; y <= 1; y++) for (int z = -1; z <= 1; z++)
                for (double[] q : near.getOrDefault(cube(p.x(), p.y(), p.z(), x, y, z), List.of())) best = Math.min(best, sq(q[0] - p.x()) + sq(q[1] - p.y()) + sq(q[2] - p.z()));
            worst = Math.max(worst, Math.sqrt(best) / PX);
        }
        return worst;
    }

    private static double sq(double v) {
        return v * v;
    }

    // a cube of space, five pixels wide, and its neighbours
    private static long cube(double x, double y, double z, int dx, int dy, int dz) {
        double w = 5 * PX;
        return ((long) (Math.floor(x / w) + dx + 100000) << 42) ^ ((long) (Math.floor(y / w) + dy + 100000) << 21) ^ (long) (Math.floor(z / w) + dz + 100000);
    }

    private static void compare(Set4 set, int who, View view, List<Tri> tris, List<ModelBox> boxes, double frame, List<Aim> out) {
        double[] drawn = new double[W * H], hitbox = new double[W * H];
        boolean[] armour = new boolean[W * H];
        String[] part = new String[W * H];
        // the cells each triangle covers, by its corners
        int[][] cover = new int[tris.size()][];
        for (int k = 0; k < cover.length; k++) {
            double[] p = tris.get(k).p;
            int[] a = view.cellOf(p[0], p[1], p[2]), b = view.cellOf(p[3], p[4], p[5]), c = view.cellOf(p[6], p[7], p[8]);
            cover[k] = new int[] { Math.min(a[0], Math.min(b[0], c[0])) - 1, Math.max(a[0], Math.max(b[0], c[0])) + 1, Math.min(a[1], Math.min(b[1], c[1])) - 1,
                    Math.max(a[1], Math.max(b[1], c[1])) + 1 };
        }
        IntStream.range(0, H).parallel().forEach(j -> {
            for (int i = 0; i < W; i++) {
                Vec3 cell = view.cell(i, j), from = view.start(cell), to = from.add(cell.subtract(from).scale(1.5)), d = to.subtract(from);
                double near = 2;
                for (int k = 0; k < cover.length; k++) {
                    int[] r = cover[k];
                    if (i < r[0] || i > r[1] || j < r[2] || j > r[3]) continue;
                    double at = tris.get(k).clip(from.x, from.y, from.z, d.x, d.y, d.z);
                    if (at < near) {
                        near = at;
                        armour[j * W + i] = tris.get(k).armour;
                    }
                }
                drawn[j * W + i] = near == 2 ? Double.NaN : near * d.length();
                near = 2;
                for (ModelBox b : boxes) {
                    double at = b.clip(from.x, from.y, from.z, to.x, to.y, to.z);
                    if (at >= 0 && at < near) {
                        near = at;
                        part[j * W + i] = b.part();
                    }
                }
                hitbox[j * W + i] = near == 2 ? Double.NaN : near * d.length();
            }
        });
        double area = (STEP / PX) * (STEP / PX), extra = 0, lost = 0, wide = 0, close = 0;
        Map<String, Double> parts = new java.util.TreeMap<>();
        for (int n = 0; n < W * H; n++) {
            boolean seen = !Double.isNaN(drawn[n]), hit = !Double.isNaN(hitbox[n]);
            if (hit && !seen) {
                extra += area;
                parts.merge(part[n], area, Double::sum);
                wide = Math.max(wide, off(drawn, n % W, n / W, 16, true));
            } else if (seen && !hit) lost += area;
            else if (seen) {
                double nearer = (drawn[n] - hitbox[n]) / PX;
                // at a drawn hole's edge a ray may pass a hair by the pixel the hitbox has: the neighbours tell
                if (nearer > 0.05 && nearer > close && inside(drawn, hitbox, n)) close = nearer;
            }
        }
        String worst = parts.entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).limit(6)
                .map(p -> p.getKey() + "=" + String.format(Locale.ROOT, "%.1f", p.getValue())).reduce((a, b) -> a + ", " + b).orElse("-");
        LINES.add(String.format(Locale.ROOT, "%s\t%s\t%s\t%.1f\t%.1f\t%.2f\t%.2f\t%.2f\t%s", set.name, WHO[who], view.name, extra, lost, wide, close, frame, worst));
        if (!set.vanilla) return;
        WORST[0] = Math.max(WORST[0], wide);
        WORST[1] = Math.max(WORST[1], close);
        WORST[2] = Math.max(WORST[2], frame);
        if (view.from == null || Arrays.stream(set.items).allMatch(java.util.Objects::isNull)) return;
        // where to shoot: half a pixel off the armour, and on its last quarter of a pixel
        List<Vec3> by = new ArrayList<>(), on = new ArrayList<>(), in = new ArrayList<>();
        for (int j = 2; j < H - 2; j++) for (int i = 2; i < W - 2; i++) {
            // the boots' soles are drawn a pixel under the floor: a shot there meets the floor
            if (view.cell(i, j).y < Y + PX / 4) continue;
            boolean seen = !Double.isNaN(drawn[j * W + i]);
            if (!seen) {
                double d = off(drawn, i, j, 3, true);
                if (d >= 0.45 && d <= 0.55 && besideArmour(armour, drawn, i, j)) by.add(view.cell(i, j));
            } else if (armour[j * W + i] && off(drawn, i, j, 2, false) == 0.25) on.add(view.cell(i, j));
            else if (armour[j * W + i] && off(drawn, i, j, 4, false) >= 1) in.add(view.cell(i, j));
        }
        var kinds = List.of(by, on, in);
        for (int kind = 0; kind < kinds.size(); kind++) {
            var list = kinds.get(kind);
            for (int k = 0; k < AIMS && !list.isEmpty(); k++) out.add(new Aim(who, list.get(k * list.size() / AIMS), kind));
        }
    }

    private static boolean besideArmour(boolean[] armour, double[] drawn, int i, int j) {
        for (int y = -2; y <= 2; y++) for (int x = -2; x <= 2; x++) {
            int n = (j + y) * W + i + x;
            if (!Double.isNaN(drawn[n]) && !armour[n]) return false;
        }
        return true;
    }

    /** every neighbour is drawn and nearer in the hitbox too: not one ray at an edge */
    private static boolean inside(double[] drawn, double[] hitbox, int n) {
        int i = n % W, j = n / W;
        if (i == 0 || j == 0 || i == W - 1 || j == H - 1) return false;
        for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
            int m = (j + y) * W + i + x;
            if (Double.isNaN(drawn[m]) || Double.isNaN(hitbox[m]) || drawn[m] - hitbox[m] < 0.05 * PX) return false;
        }
        return true;
    }

    /** how far, in pixels, the nearest cell is that is drawn (or, {@code to} false, is not), up to {@code reach} cells */
    private static double off(double[] drawn, int i, int j, int reach, boolean to) {
        double best = (reach + 1) * (reach + 1);
        for (int y = -reach; y <= reach; y++) for (int x = -reach; x <= reach; x++) {
            int a = i + x, b = j + y;
            boolean seen = a >= 0 && b >= 0 && a < W && b < H && !Double.isNaN(drawn[b * W + a]);
            if (seen == to) best = Math.min(best, x * x + y * y);
        }
        return Math.sqrt(best) * STEP / PX;
    }
}
