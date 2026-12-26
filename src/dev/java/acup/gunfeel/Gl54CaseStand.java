package acup.gunfeel;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.mojang.blaze3d.vertex.PoseStack;

import acup.gunfeel.gl54.Gl54CaseClient;
import acup.gunfeel.gl54.Gl54Casing;
import acup.gunfeel.gl54.Gl54Items;
import acup.gunfeel.gl54.GunMag;
import acup.gunfeel.gl54.ItemRenderGl54;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// runCheckClient -Pgl54CaseStand, 26.2 and 1.21.1: does the GL-54's spent case come out of the gun's ejection port?
// In first person, from the hip, aimed and lying, and with the gun moved from its place: the case put into the world is
// set against the port of the gun drawn in the last frame. From the side (F5): standing, looking up aside, aimed,
// crouched, lying: against the gun in the hand, whose counted place is itself set against the muzzle flash NTM draws at the
// real gun's muzzle. A case that is not caught is a FAIL, as a flash that is not.
// Lines "[case] ..." in the log, PASS/FAIL in the report.
final class Gl54CaseStand {
    static final boolean ENABLED = Boolean.getBoolean("ntmgunfeel.gl54CaseStand");
    static final long TIMEOUT = 600_000_000_000L;
    private static final BlockPos O = new BlockPos(8, 100, 8);
    // the muzzle flash's root in the gun's model (items/gun_gl54.json, equipped_muzzles), its own X is the model's -Z
    private static final Vector3f MUZZLE = new Vector3f(0F, 1.3687F, 4.1552F);

    private enum Body { STANDS, CROUCHES, LIES }

    private record Case(String name, boolean side, boolean aimed, Body body, float yaw, float pitch, float moved) {
    }

    private static final List<Case> CASES = List.of(
            new Case("от бедра", false, false, Body.STANDS, 0F, -10F, 0F),
            new Case("от бедра, ствол сдвинут вперёд", false, false, Body.STANDS, 0F, -10F, 0.4F),
            new Case("в прицеле", false, true, Body.STANDS, 0F, -10F, 0F),
            new Case("в прицеле, ствол сдвинут вперёд", false, true, Body.STANDS, 0F, -10F, 0.2F),
            new Case("на корточках", false, false, Body.CROUCHES, 40F, -10F, 0F),
            new Case("лёжа", false, false, Body.LIES, 0F, -10F, 0F),
            new Case("со стороны, стоя", true, false, Body.STANDS, 0F, 0F, 0F),
            new Case("со стороны, взгляд вверх и вбок", true, false, Body.STANDS, 130F, -35F, 0F),
            new Case("со стороны, в прицеле", true, true, Body.STANDS, 0F, -10F, 0F),
            new Case("со стороны, на корточках", true, false, Body.CROUCHES, 0F, -10F, 0F),
            new Case("со стороны, лёжа", true, false, Body.LIES, 0F, -10F, 0F));

    private static final float HIP = ItemRenderGl54.hipZ, AIM = ItemRenderGl54.aimZ;
    private static int index, step, until;
    private static boolean armed, inWorld;
    private static Vec3 at;
    // the port drawn in the last frame and when the case came, in the world's view space; how far ahead it was from the hip, aimed
    private static Vector3f drawn, port;
    // the case in the view it came in (the shot's kick turns the view after), and that view
    private static Vector3f seen;
    private static float pitchThen;
    private static final double[] AHEAD = {Double.NaN, Double.NaN};
    // the flash set against the counted gun: frames, the farthest off (blocks), the most turned (degrees)
    private static int flashes;
    private static double off, turned;

    private Gl54CaseStand() {
    }

    static void start() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.pauseOnLostFocus = false;
        var server = mc.getSingleplayerServer();
        server.submit(() -> {
            ServerLevel level = server.overworld();
            for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
                level.setBlock(O.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 0; y <= 5; y++) level.setBlock(O.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
            }
        }).join();
        index = step = 0;
        until = now() + 40;
    }

    private static int now() {
        return Minecraft.getInstance().getSingleplayerServer().getTickCount();
    }

    private static void say(String text, Object... args) {
        GunFeel.LOGGER.info("[case] {}", String.format(Locale.ROOT, text, args));
    }

    private static void check(boolean ok, String text, Object... args) {
        String line = String.format(Locale.ROOT, text, args);
        GunFeel.LOGGER.info("[case] {} {}", ok ? "PASS" : "FAIL", line);
        ClientSmoke.check(ok, "гильза GL-54, " + line);
    }

    static void frame() {
        Minecraft mc = Minecraft.getInstance();
        if (now() < until) return;
        if (index == CASES.size()) {
            ItemRenderGl54.hipZ = HIP;
            ItemRenderGl54.aimZ = AIM;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            index++;
            ClientSmoke.finish();
            return;
        }
        if (index > CASES.size()) return;
        Case c = CASES.get(index);
        switch (step) {
            case 0 -> {
                place(mc, c);
                until = now() + 50;
                step = 1;
            }
            case 1 -> {
                if (!c.side && drawn == null) check(false, "%s: ствол не нарисован", c.name);
                if (!c.side) check(Math.abs(NtmClient.aim() - (c.aimed ? 1F : 0F)) < 1e-3F, "%s: прицел %.2f", c.name, NtmClient.aim());
                if (c.body != Body.STANDS) check(mc.player.getPose() == (c.body == Body.LIES ? Pose.SWIMMING : Pose.CROUCHING), "%s: поза %s", c.name, mc.player.getPose());
                at = null;
                port = null;
                inWorld = false;
                flashes = 0;
                off = turned = 0;
                armed = true;
                onServer(mc, p -> {
                    StandNtm.key(p, p.getMainHandItem(), KeybindType.GUN_PRIMARY, true);
                    StandNtm.key(p, p.getMainHandItem(), KeybindType.GUN_PRIMARY, false);
                });
                until = now() + 20;
                step = 2;
            }
            default -> {
                armed = false;
                judge(c);
                step = 0;
                index++;
            }
        }
    }

    private static void judge(Case c) {
        check(at != null, "%s: гильза %s", c.name, at != null ? "вылетела" : "не вылетела");
        if (at == null) return;
        check(inWorld, "%s: частица гильзы NTM %s", c.name, inWorld ? "стоит в этом месте" : "там не найдена");
        if (c.side) {
            check(flashes > 0 && off < 0.03 && turned < 1.5, "%s: ствол в руке сошёлся со вспышкой NTM: кадров %d, мимо %.4f бл., %.2f°", c.name, flashes, off, turned);
            check(port != null && port.length() < 0.03, "%s: от окна ствола в руке %.4f бл.", c.name, port == null ? -1F : port.length());
            return;
        }
        if (port == null) {
            check(false, "%s: место окна не снято", c.name);
            return;
        }
        Vector3f v = seen;
        double apart = v.distance(port), angle = Math.toDegrees(v.angle(port));
        say("%s: окно %.3f %.3f %.3f, гильза %.3f %.3f %.3f, взгляд потом ушёл на %.2f°", c.name, port.x, port.y, port.z, v.x, v.y, v.z,
                Minecraft.getInstance().player.getXRot() - pitchThen);
        // lying, the port shows over the floor and is under it: the case is this side of the floor on the same line of sight
        boolean near = c.body == Body.LIES ? angle < 1.5 && v.length() <= port.length() + 0.01 : apart < 0.01;
        check(near, "%s: от окна ствола на экране %.4f бл., %.3f°", c.name, apart, angle);
        check(c.aimed ? Math.abs(port.x) < 0.3 : port.x > 0.3, "%s: окно в стороне от взгляда на %.3f бл.", c.name, port.x);
        int k = c.aimed ? 1 : 0;
        if (c.moved == 0F && Double.isNaN(AHEAD[k])) AHEAD[k] = -v.z;
        if (c.moved != 0F) check(-v.z - AHEAD[k] > c.moved * 0.5, "%s: гильза ушла со стволом на %.3f бл.", c.name, -v.z - AHEAD[k]);
    }

    private static void onServer(Minecraft mc, java.util.function.Consumer<ServerPlayer> f) {
        var server = mc.getSingleplayerServer();
        server.submit(() -> f.accept(server.getPlayerList().getPlayers().getFirst())).join();
    }

    private static void place(Minecraft mc, Case c) {
        ItemRenderGl54.hipZ = HIP + (c.aimed ? 0F : c.moved);
        ItemRenderGl54.aimZ = AIM + (c.aimed ? c.moved : 0F);
        mc.options.setCameraType(c.side ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        mc.options.keyShift.setDown(c.body == Body.CROUCHES);
        Pose pose = c.body == Body.LIES ? Pose.SWIMMING : null;
        mc.player.setForcedPose(pose);
        drawn = null;
        onServer(mc, p -> {
            p.setGameMode(GameType.CREATIVE);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.setForcedPose(pose);
            p.setDeltaMovement(0, 0, 0);
            p.connection.teleport(O.getX() + 0.5, O.getY(), O.getZ() + 0.5, c.yaw, c.pitch);
            ItemStack stack = new ItemStack(Gl54Items.GUN.get());
            stack.set(Gl54Items.GUN_MAG.get(), new GunMag(Collections.nCopies(7, "he"), "he", List.of(), true, false));
            GunBaseNTItem.setIsDrawn(stack, true);
            GunBaseNTItem.setIsEquipped(stack, true);
            GunBaseNTItem.setState(stack, 0, GunBaseNTItem.GunState.IDLE);
            GunBaseNTItem.setTimer(stack, 0, 0);
            GunBaseNTItem.setIsAiming(stack, c.aimed);
            p.getInventory().clearContent();
            p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        });
    }

    // ---- what the game shows (ClientCheckHooks)

    /** The gun drawn in first person, the pose the model's. */
    static void drawn(PoseStack pose) {
        if (!ENABLED || Arms.aside()) return;
        Vector3f p = Gl54Casing.get().port(new Matrix4f());
        pose.pushPose();
        pose.translate(p.x, p.y, p.z);
        drawn = Tracers.view(pose);
        pose.popPose();
    }

    static void put(Vec3 where) {
        if (!armed || at != null) return;
        at = where;
        Minecraft mc = Minecraft.getInstance();
        seen = toView(where);
        pitchThen = mc.player.getXRot();
        if (CASES.get(index).side) {
            Vec3 held = Gl54CaseClient.held(mc.player, partial(mc));
            port = held == null ? null : where.subtract(held).toVector3f();
        } else port = drawn == null ? null : new Vector3f(drawn);
        List<Object> cases = new ArrayList<>();
        walk(mc.particleEngine, 0, cases, new IdentityHashMap<>());
        for (Object o : cases) inWorld |= where(o).distanceTo(where) < 0.05;
    }

    /** NTM's flash at the muzzle: from the side its pose is the camera's offset in the world's axes. */
    static void flash(PoseStack pose) {
        Minecraft mc = Minecraft.getInstance();
        if (!armed || !CASES.get(index).side || GunFeel.current != null) return;
        float partial = partial(mc);
        Matrix4f gun = Gl54CaseClient.gun(mc.player, partial);
        if (gun == null) return;
        Vector3f root = pose.last().pose().transformPosition(new Vector3f());
        Vec3 real = camera(mc).add(root.x, root.y, root.z);
        Vector3f m = gun.transformPosition(new Vector3f(MUZZLE));
        flashes++;
        off = Math.max(off, real.distanceTo(mc.player.getPosition(partial).add(m.x, m.y, m.z)));
        Vector3f ahead = pose.last().pose().transformDirection(new Vector3f(-1F, 0F, 0F)), counted = gun.transformDirection(new Vector3f(0F, 0F, 1F));
        turned = Math.max(turned, Math.toDegrees(ahead.angle(counted)));
        if (flashes == 1) say("вспышка: камера + %.3f %.3f %.3f, посчитано от ног %.3f %.3f %.3f", root.x, root.y, root.z, m.x, m.y, m.z);
    }

    private static float partial(Minecraft mc) {
        //? if >=26 {
        return mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        //?} else {
        /*return mc.getTimer().getGameTimeDeltaPartialTick(true);
        *///?}
    }

    private static Vec3 camera(Minecraft mc) {
        //? if >=26 {
        return mc.gameRenderer.mainCamera().position();
        //?} else {
        /*return mc.gameRenderer.getMainCamera().getPosition();
        *///?}
    }

    private static Vector3f toView(Vec3 p) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=26 {
        Quaternionf turn = new Quaternionf(mc.gameRenderer.mainCamera().rotation());
        //?} else {
        /*Quaternionf turn = new Quaternionf(mc.gameRenderer.getMainCamera().rotation());
        *///?}
        return turn.conjugate().transform(p.subtract(camera(mc)).toVector3f());
    }

    private static Vec3 where(Object particle) {
        try {
            return new Vec3(number(particle, "x"), number(particle, "y"), number(particle, "z"));
        } catch (ReflectiveOperationException e) {
            return Vec3.ZERO;
        }
    }

    private static double number(Object o, String name) throws ReflectiveOperationException {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass())
            for (Field f : k.getDeclaredFields())
                if (f.getName().equals(name)) {
                    f.setAccessible(true);
                    return f.getDouble(o);
                }
        throw new NoSuchFieldException(name);
    }

    // the casings in the particle engine, those not yet among the living too
    private static void walk(Object o, int depth, List<Object> out, Map<Object, Boolean> seen) {
        if (o == null || depth > 6 || seen.put(o, true) != null) return;
        String n = o.getClass().getName();
        // NTM NEXT's name, and that of NTM: Decentralized Edition
        if (n.endsWith("CasingParticle") || n.endsWith("ParticleSpentCasing")) {
            out.add(o);
        } else if (o instanceof Collection<?> c) {
            for (Object e : c) walk(e, depth + 1, out, seen);
        } else if (o instanceof Map<?, ?> m) {
            for (Object e : m.values()) walk(e, depth + 1, out, seen);
        } else if (n.startsWith("net.minecraft.client.particle")) {
            for (Class<?> k = o.getClass(); k != null && k != Object.class; k = k.getSuperclass())
                for (Field f : k.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive()) continue;
                    try {
                        f.setAccessible(true);
                        walk(f.get(o), depth + 1, out, seen);
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        // not readable
                    }
                }
        }
    }
}
