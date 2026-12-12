package acup.gunfeel.render;

import java.io.File;
import java.io.PrintWriter;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GLContext;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.Arms;
import acup.gunfeel.GunFeel;
import acup.gunfeel.GunFeelClient;
import acup.gunfeel.host.render.Blend;
import acup.gunfeel.host.render.Intent;
import acup.gunfeel.host.render.Layouts;
import acup.gunfeel.host.render.MaterialSpec;
import acup.gunfeel.host.render.ParamsWriter;
import acup.gunfeel.host.render.Part;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.host.render.RenderSink;
import acup.gunfeel.host.render.VertexWriter;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Not in the mod: a stand of the render port, in a jar built with -Pstand. From the main menu it makes a flat world with
 * a stone wall and a pane of stained glass, draws one of each kind of material there, takes pictures with and without
 * them, holds the game's GL state before and after the port's places against each other and the copied depth against the
 * frame's, writes renderstand.txt (a line "PASS ..." or "FAIL ..." each, "done" last) and closes the game.
 */
@Mod(modid = "ntmgunfeel_renderstand", name = "Render stand", version = "1", dependencies = "required-after:ntmgunfeel", acceptableRemoteVersions = "*")
public final class RenderStand {
    private static final String WORLD = "renderstand";
    private static final int LIT = 15 << 20;
    // the render port's scenes, then a gun in hand at the hip and aimed (the arms)
    private static final String[] SCENES = {"front", "side", "third", "night", "g3", "light_revolver", "maresleg"};
    private static final int GUNS = 4;

    private final Minecraft mc = Minecraft.getMinecraft();
    private final List<String> lines = new ArrayList<>();
    private final SceneDepth depth = new SceneDepth();
    private int state, wait, scene;
    private boolean show, check, depthAsked, shot, built;
    private int hole, ribbon, particle, cubes, holeLate;
    private int kept, cube, poses;
    private int holes, ribbons, particles, glass;

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        if (event.getSide().isServer() || acup.gunfeel.PartsStand.ON) return;
        FMLCommonHandler.instance().bus().register(this);
        MinecraftForge.EVENT_BUS.register(this);
    }

    private void line(boolean pass, String what) {
        lines.add((pass ? "PASS " : "FAIL ") + what);
        GunFeel.LOGGER.info("RenderStand: {}", lines.get(lines.size() - 1));
    }

    // ---- the run, a step a tick

    @SubscribeEvent
    public void server(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || state != 1 || mc.getIntegratedServer() == null) return;
        WorldServer w = mc.getIntegratedServer().worldServers[0];
        if (mc.getIntegratedServer().getConfigurationManager().playerEntityList.isEmpty()) return;
        if (!built) {
            built = true;
            w.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            w.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
            build(w);
        }
        w.setWorldTime("night".equals(SCENES[Math.min(scene, SCENES.length - 1)]) ? 18000 : 6000);
        w.getWorldInfo().setRaining(false);
        if (scene >= GUNS && scene < SCENES.length) gun((EntityPlayerMP) mc.getIntegratedServer().getConfigurationManager().playerEntityList.get(0));
        EntityPlayerMP p = (EntityPlayerMP) mc.getIntegratedServer().getConfigurationManager().playerEntityList.get(0);
        if (wait == 1) {
            boolean side = scene == 1;
            p.playerNetServerHandler.setPlayerLocation(side ? -3.5 : 0.5, 4, side ? 2.5 : 0.5, side ? -45F : 0F, side ? 10F : 0F);
        }
    }

    private void gun(EntityPlayerMP p) {
        // (the server's ticks and the client's counter do not meet at each number)
        Item gun = (Item) Item.itemRegistry.getObject("hbm:item.gun_" + SCENES[scene]);
        ItemStack held = p.inventory.getStackInSlot(0);
        if (wait >= 2 && wait < 60 && (held == null || held.getItem() != gun)) p.inventory.setInventorySlotContents(0, held = new ItemStack(gun));
        if (wait > 81 && held != null && !ItemGunBaseNT.getIsAiming(held)) ItemGunBaseNT.setIsAiming(held, true);
    }

    private static void build(World w) {
        for (int x = -6; x <= 6; x++) for (int y = 4; y <= 8; y++) w.setBlock(x, y, 6, Blocks.stone);
        for (int y = 4; y <= 6; y++) for (int x = 2; x <= 3; x++) w.setBlock(x, y, 4, Blocks.stained_glass, 3, 3);
        for (int x = -1; x <= 1; x++) w.setBlock(x, 3, 3, Blocks.water);
    }

    @SubscribeEvent
    public void client(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        try {
            step();
        } catch (Throwable ex) {
            GunFeel.LOGGER.error("RenderStand", ex);
            line(false, "thrown: " + ex);
            finish();
        }
    }

    private void step() {
        if (state == 0 && mc.currentScreen instanceof GuiMainMenu) {
            mc.gameSettings.pauseOnLostFocus = false;
            mc.gameSettings.hideGUI = true;
            mc.gameSettings.renderDistanceChunks = 6;
            mc.getSaveLoader().deleteWorldDirectory(WORLD);
            context();
            setup();
            mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1, WorldSettings.GameType.CREATIVE, false, false, WorldType.FLAT));
            state = 1;
        } else if (state == 1 && mc.theWorld != null && mc.thePlayer != null) {
            if (mc.currentScreen != null) mc.displayGuiScreen(null);
            wait++;
            if (scene >= GUNS) {
                guns();
                return;
            }
            // the first scene waits for the chunks
            int from = scene == 0 ? 160 : 60;
            mc.gameSettings.thirdPersonView = scene == 2 ? 1 : 0;
            if (wait == from) shot("off");
            if (wait == from + 5) show = true;
            if (wait == from + 10) shot("on");
            if (wait == from + 15) check = true;
            if (wait == from + 20) depthAsked = true;
            if (wait == from + 25) {
                show = false;
                wait = 0;
                if (++scene == SCENES.length) finish();
            }
        }
    }

    private void guns() {
        mc.gameSettings.thirdPersonView = 0;
        mc.gameSettings.hideGUI = false;
        mc.thePlayer.inventory.currentItem = 0;
        if (wait == 80) {
            ItemStack held = mc.thePlayer.getHeldItem();
            line(GunFeelClient.isGun(held), SCENES[scene] + ": the gun is in hand");
            line(GunFeelClient.isGun(held) && Arms.geometry(held.getItem()) != null, SCENES[scene] + ": its shape is read");
            shot("hip");
        }
        if (wait == 79 || wait == 130) Arms.debugArms = true;
        if (wait == 81) Arms.debugArms = false;
        if (wait == 131) {
            Arms.debugArms = false;
            line(ItemGunBaseNT.aimingProgress == 1F, SCENES[scene] + ": the gun is aimed (" + ItemGunBaseNT.aimingProgress + ")");
            int e = GL11.glGetError();
            line(e == 0, SCENES[scene] + ": no GL error (" + e + ")");
            shot("aim");
        }
        if (wait == 135) {
            wait = 0;
            if (++scene == SCENES.length) finish();
        }
    }

    private void finish() {
        if (state == 2) return;
        state = 2;
        line(GL11.glGetError() == 0, "no GL error at the end");
        try (PrintWriter w = new PrintWriter(new File(mc.mcDataDir, "renderstand.txt"), "UTF-8")) {
            for (String l : lines) w.println(l);
            w.println("done");
        } catch (java.io.IOException ex) {
            GunFeel.LOGGER.error("RenderStand", ex);
        }
        mc.shutdown();
    }

    private String shotName;

    private void shot(String what) {
        shotName = "k1-" + SCENES[scene] + "-" + what + ".png";
        shot = true;
    }

    @SubscribeEvent
    public void frame(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !shot) return;
        shot = false;
        ScreenShotHelper.saveScreenshot(mc.mcDataDir, shotName, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    // ---- what is there

    private void context() {
        ContextCapabilities c = GLContext.getCapabilities();
        int profile = c.OpenGL32 ? GL11.glGetInteger(0x9126) : 0;
        line(true, "GL " + GL11.glGetString(GL11.GL_VERSION) + ", " + GL11.glGetString(GL11.GL_RENDERER) + ", GLSL "
                + GL11.glGetString(GL20.GL_SHADING_LANGUAGE_VERSION) + ", OpenGL33 " + c.OpenGL33 + ", OpenGL21 " + c.OpenGL21 + ", profile mask "
                + profile + ", Java " + System.getProperty("java.version"));
    }

    private static MaterialSpec holeSpec(String name) {
        return new MaterialSpec(name, "ntmgunfeel:core/bullet_hole", Layouts.DECAL, Blend.TRANSLUCENT, 0.1F, true, false, 1, 10, true,
                "ntmgunfeel:textures/effect/" + texture() + ".png", true, true);
    }

    private static String texture() {
        return System.getProperty("ntmgunfeel.stand.hole", "hole_soot");
    }

    private void setup() {
        RenderPort1710 p = RenderFrame1710.PORT;
        hole = p.material(holeSpec("ntmgunfeel_bullet_hole"));
        holeLate = p.material(holeSpec("ntmgunfeel_bullet_hole_late"));
        ribbon = p.material(new MaterialSpec("debug_quads", "minecraft:core/position_color", Layouts.COLOR, Blend.TRANSLUCENT, 0, true, false, 0, 0,
                false, null, false, false));
        particle = p.material(new MaterialSpec("ntmgunfeel_water_ring", "minecraft:core/particle", Layouts.PARTICLE, Blend.TRANSLUCENT, 0.1F, true,
                true, 0, 0, true, "minecraft:textures/particle/particles.png", true, false));
        ResourceLocation iron = new ResourceLocation("textures/blocks/iron_block.png");
        p.instancedSource("ntmgunfeel_casing_instances", new Instanced("casing_instances", () -> {
            mc.getTextureManager().bindTexture(iron);
            return mc.getTextureManager().getTexture(iron).getGlTextureId();
        }, "CasingPoses", 64 * 160));
        cubes = p.material(new MaterialSpec("ntmgunfeel_casing_instances", "ntmgunfeel:core/casing_instances", Layouts.MESH_ENTITY, Blend.OPAQUE,
                0.1F, true, true, 0, 0, true, null, true, true));
        line(cubes != RenderPort.NONE, "the instanced program compiles and links");
        Vertices v = new Vertices();
        cube(v);
        cube = p.keep(v.data(), v.count());
        poses = p.params("stand poses");
        kept = p.buffer(Layouts.DECAL, 8);
        VertexWriter w = p.fill(kept, 8);
        // (around an origin of its own at (-2, 5, 6))
        wall(w, 0.25F, 1.5F, -0.002F, 0.25F, LIT);
        wall(w, 1.25F, 1.5F, -0.002F, 0.25F, LIT);
        w.done();
        holes = p.part(at(w1 -> {
            wall(w1, x(-0.5), y(6), z(6 - 0.002), 0.25F, LIT);
            // no light at all: dark by day
            wall(w1, x(0.5), y(6), z(6 - 0.002), 0.25F, 0);
            // behind the glass
            wall(w1, x(3), y(5.6), z(6 - 0.002), 0.25F, LIT);
        }));
        glass = p.part(at(w1 -> wall(w1, x(2.5), y(5.5), z(4 - 0.002), 0.25F, LIT)));
        ribbons = p.part(at(w1 -> {
            band(w1, 7.2, 5, 0xFFFF2000);
            // behind the wall: not to be seen
            band(w1, 6.5, 7, 0xFF00FF00);
        }));
        particles = p.part(at(w1 -> {
            // a bubble of the game's sheet lying on the ground, seen from above
            float u = 0F, t = 2 / 16F, s = 1 / 16F;
            w1.particle(x(-2), y(4.02), z(3), 0xFFFFFFFF, u, t, LIT);
            w1.particle(x(-2), y(4.02), z(4), 0xFFFFFFFF, u, t + s, LIT);
            w1.particle(x(-1), y(4.02), z(4), 0xFFFFFFFF, u + s, t + s, LIT);
            w1.particle(x(-1), y(4.02), z(3), 0xFFFFFFFF, u + s, t, LIT);
        }));
        p.drawer(Intent.AFTER_OPAQUE_SOLID, this::instances);
        p.drawer(Intent.AFTER_OPAQUE, s -> {
            if (!show) return;
            s.drawAt(hole, kept, 0, 8, -2, 5, 6, 0.9995F);
            s.queue(ribbon, ribbons, 8);
        });
        p.drawer(Intent.QUEUE, s -> {
            if (!show) return;
            s.queue(hole, holes, 12);
            s.queue(particle, particles, 4);
        });
        p.drawer(Intent.OVER_GLASS, s -> {
            if (show) s.queue(holeLate, glass, 4);
            if (depthAsked) depth();
            depthAsked = false;
        });
    }

    private double cx, cy, cz;

    private float x(double v) {
        return (float) (v - cx);
    }

    private float y(double v) {
        return (float) (v - cy);
    }

    private float z(double v) {
        return (float) (v - cz);
    }

    private Part at(Part p) {
        return w -> {
            cx = RenderFrame1710.PORT.camX();
            cy = RenderFrame1710.PORT.camY();
            cz = RenderFrame1710.PORT.camZ();
            p.write(w);
        };
    }

    // a square on a face looking north, counter-clockwise from there
    private static void wall(VertexWriter w, float x, float y, float z, float half, int light) {
        w.decal(x + half, y - half, z, -1, 0, 1, light, 0, 0, -1);
        w.decal(x - half, y - half, z, -1, 1, 1, light, 0, 0, -1);
        w.decal(x - half, y + half, z, -1, 1, 0, light, 0, 0, -1);
        w.decal(x + half, y + half, z, -1, 0, 0, light, 0, 0, -1);
    }

    private void band(VertexWriter w, double y, double z, int argb) {
        int clear = argb & 0xFFFFFF;
        w.color(x(3), y(y), z(z), clear);
        w.color(x(-3), y(y), z(z), argb);
        w.color(x(-3), y(y + 0.2), z(z), argb);
        w.color(x(3), y(y + 0.2), z(z), clear);
    }

    private static void cube(Vertices v) {
        float[][] n = {{0, 0, -1}, {0, 0, 1}, {0, -1, 0}, {0, 1, 0}, {-1, 0, 0}, {1, 0, 0}};
        for (float[] f : n) {
            // the face's axes: (a, b, f) right-handed, so a, b turn counter-clockwise seen from outside
            float[] a = {f[1], f[2], f[0]}, b = {f[1] * a[2] - f[2] * a[1], f[2] * a[0] - f[0] * a[2], f[0] * a[1] - f[1] * a[0]};
            int[][] c = {{-1, -1}, {1, -1}, {1, 1}, {-1, -1}, {1, 1}, {-1, 1}};
            for (int[] k : c) {
                v.add((f[0] + a[0] * k[0] + b[0] * k[1]) / 2, (f[1] + a[1] * k[0] + b[1] * k[1]) / 2, (f[2] + a[2] * k[0] + b[2] * k[1]) / 2, -1,
                        (k[0] + 1) / 2F, (k[1] + 1) / 2F, 0, f[0], f[1], f[2]);
            }
        }
    }

    private void instances(RenderSink s) {
        if (!show || cubes == RenderPort.NONE) return;
        ParamsWriter w = RenderFrame1710.PORT.map(poses, 64 * 160);
        org.joml.Matrix4f m = new org.joml.Matrix4f(), n = new org.joml.Matrix4f();
        for (int i = 0; i < 64; i++) {
            m.translation((float) (-3 + i % 8 * 0.6 - s.frame().camX()), (float) (4.25 - s.frame().camY()), (float) (4.5 - i / 8 * 0.1 - s.frame().camZ()))
                    .rotateY(0.5F).scale(0.25F);
            n.rotationY(0.5F);
            w.mat4(m).mat4(n);
            w.vec4((i & 1) == 0 ? 1 : 0.3F, (i & 2) == 0 ? 1 : 0.3F, (i & 4) == 0 ? 1 : 0.3F, 1);
            // (ints in the shader: 240, 240)
            float l = Float.intBitsToFloat(240);
            w.vec4(l, l, 0, 0);
        }
        w.done();
        s.drawInstanced(cubes, cube, poses, 0, 8);
    }

    // ---- the checks

    private void depth() {
        int w = mc.displayWidth, h = mc.displayHeight, t = depth.copy(w, h);
        line(GL11.glGetError() == 0, SCENES[scene] + ": no GL error from the copy of the depth");
        if (t == 0) {
            line(false, SCENES[scene] + ": the depth is copied");
            return;
        }
        FloatBuffer a = BufferUtils.createFloatBuffer(w * h), b = BufferUtils.createFloatBuffer(w * h);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, a);
        int was = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, t);
        // (Angelica's GL has no such call with a FloatBuffer)
        ByteBuffer raw = BufferUtils.createByteBuffer(w * h * 4);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, raw);
        b.put(raw.asFloatBuffer()).flip();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, was);
        int differ = 0;
        float min = 1, max = 0;
        for (int i = 0; i < w * h; i++) {
            if (Math.abs(a.get(i) - b.get(i)) > 1e-6F) differ++;
            min = Math.min(min, b.get(i));
            max = Math.max(max, b.get(i));
        }
        line(differ == 0 && min < max, SCENES[scene] + ": the copied depth is the frame's (" + differ + " of " + w * h + " differ, " + min + ".." + max + ")");
        ByteBuffer c = BufferUtils.createByteBuffer(w * h * 4);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, c);
        int whole = 0;
        for (int i = 0; i < w * h; i++) if ((c.get(i * 4 + 3) & 255) == 255) whole++;
        line(true, SCENES[scene] + ": the frame's alpha over the glass: 255 in " + whole + " of " + w * h + " pixels");
        line(GL11.glGetError() == 0, SCENES[scene] + ": no GL error from reading it");
    }

    @SubscribeEvent
    public void last(RenderWorldLastEvent event) {
        if (!check) return;
        check = false;
        int before = GL11.glGetError();
        line(before == 0, SCENES[scene] + ": no GL error in the frame (" + before + ")");
        String[] a = state();
        RenderFrame1710.opaque();
        String[] b = state();
        RenderFrame1710.last();
        String[] c = state();
        int after = GL11.glGetError();
        line(after == 0, SCENES[scene] + ": no GL error from the port's places (" + after + ")");
        line(Arrays.equals(a, b), SCENES[scene] + ": the GL state is as it was after the first place" + differ(a, b));
        line(Arrays.equals(b, c), SCENES[scene] + ": the GL state is as it was after the last place" + differ(b, c));
        // the game's own drawing still works after it
        Tessellator t = Tessellator.instance;
        t.startDrawingQuads();
        t.addVertex(0, 0, 0);
        t.addVertex(0, 0, 0);
        t.addVertex(0, 0, 0);
        t.addVertex(0, 0, 0);
        t.draw();
        line(GL11.glGetError() == 0, SCENES[scene] + ": no GL error from the game's Tessellator after it");
    }

    public static String differ(String[] a, String[] b) {
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < a.length; i++) if (!a[i].equals(b[i])) s.append(", ").append(a[i]).append(" -> ").append(b[i]);
        return s.toString();
    }

    public static String[] state() {
        List<String> s = new ArrayList<>();
        int[] caps = {GL11.GL_BLEND, GL11.GL_ALPHA_TEST, GL11.GL_DEPTH_TEST, GL11.GL_CULL_FACE, GL11.GL_FOG, GL11.GL_LIGHTING,
                GL11.GL_COLOR_MATERIAL, GL11.GL_POLYGON_OFFSET_FILL, GL11.GL_TEXTURE_2D, GL11.GL_VERTEX_ARRAY, GL11.GL_COLOR_ARRAY,
                GL11.GL_NORMAL_ARRAY, GL11.GL_TEXTURE_COORD_ARRAY};
        String[] capNames = {"blend", "alpha test", "depth test", "cull", "fog", "lighting", "colour material", "polygon offset", "texture",
                "vertex array", "colour array", "normal array", "uv array"};
        for (int i = 0; i < caps.length; i++) s.add(capNames[i] + " " + GL11.glIsEnabled(caps[i]));
        int[] ints = {GL14.GL_BLEND_SRC_RGB, GL14.GL_BLEND_DST_RGB, GL14.GL_BLEND_SRC_ALPHA, GL14.GL_BLEND_DST_ALPHA, GL11.GL_ALPHA_TEST_FUNC,
                GL11.GL_DEPTH_FUNC, GL11.GL_DEPTH_WRITEMASK, GL11.GL_SHADE_MODEL, GL11.GL_MATRIX_MODE, GL13.GL_ACTIVE_TEXTURE,
                GL13.GL_CLIENT_ACTIVE_TEXTURE, GL11.GL_TEXTURE_BINDING_2D, GL11.GL_MODELVIEW_STACK_DEPTH, GL15.GL_ARRAY_BUFFER_BINDING,
                GL20.GL_CURRENT_PROGRAM};
        String[] intNames = {"blend src", "blend dst", "blend src alpha", "blend dst alpha", "alpha func", "depth func", "depth mask", "shade model",
                "matrix mode", "active texture", "client texture", "bound texture", "modelview depth", "array buffer", "program"};
        for (int i = 0; i < ints.length; i++) s.add(intNames[i] + " " + GL11.glGetInteger(ints[i]));
        if (GLContext.getCapabilities().OpenGL30) s.add("vertex array object " + GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING));
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        s.add("lightmap on " + GL11.glIsEnabled(GL11.GL_TEXTURE_2D));
        s.add("lightmap texture " + GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D));
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        FloatBuffer f = BufferUtils.createFloatBuffer(16);
        for (int m : new int[] {GL11.GL_MODELVIEW_MATRIX, GL11.GL_PROJECTION_MATRIX, GL11.GL_CURRENT_COLOR}) {
            f.clear();
            GL11.glGetFloat(m, f);
            float[] v = new float[16];
            f.get(v);
            s.add((m == GL11.GL_MODELVIEW_MATRIX ? "modelview " : m == GL11.GL_CURRENT_COLOR ? "colour " : "projection ") + Arrays.toString(v));
        }
        return s.toArray(new String[0]);
    }
}
