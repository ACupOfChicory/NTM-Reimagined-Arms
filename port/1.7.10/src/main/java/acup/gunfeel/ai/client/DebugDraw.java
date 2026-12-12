package acup.gunfeel.ai.client;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * The /armsai debug drawings' shapes (26.2: the game's per-tick gizmos; 1.21.1-de's copy collects them the same way):
 * the shapes a client tick asks for are kept till the next tick and drawn each frame, after the world
 * (RenderWorldLastEvent), by fixed-function GL: lines, boxes and floors by the Tessellator, texts by the font as a
 * billboard. With a shader pack this comes after its composite pass, so the drawings are over everything: right for a
 * debug view. The GL state touched is put back.
 */
public final class DebugDraw {
    private DebugDraw() {}

    private interface Shape {}

    private record Line(double ax, double ay, double az, double bx, double by, double bz, int argb, float width) implements Shape {}

    private record Box(double x0, double y0, double z0, double x1, double y1, double z1, int argb, boolean filled, float width) implements Shape {}

    private record Text(String text, double x, double y, double z, int argb, float scale) implements Shape {}

    private record MobText(Entity e, int line, String text, int argb, float scale) implements Shape {}

    private static List<Shape> shapes = new ArrayList<>();
    private static boolean listening;
    /** 26.2's text gizmo at scale 1 is about as big as the game's name tag at this */
    private static final float TEXT = 0.025F;

    /** a client tick's drawing begins: the last tick's shapes go */
    public static void tick() {
        if (!listening) {
            listening = true;
            MinecraftForge.EVENT_BUS.register(new DebugDraw.Events());
        }
        shapes = new ArrayList<>();
    }

    public static void line(Vec3 a, Vec3 b, int argb, float width) {
        shapes.add(new Line(a.xCoord, a.yCoord, a.zCoord, b.xCoord, b.yCoord, b.zCoord, argb, width));
    }

    public static void fill(AxisAlignedBB b, int argb) {
        shapes.add(new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, argb, true, 1F));
    }

    public static void stroke(AxisAlignedBB b, int argb, float width) {
        shapes.add(new Box(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ, argb, false, width));
    }

    /** a flat rectangle facing up, from one corner to the other */
    public static void floor(Vec3 a, Vec3 b, int argb) {
        shapes.add(new Box(Math.min(a.xCoord, b.xCoord), Math.min(a.yCoord, b.yCoord), Math.min(a.zCoord, b.zCoord),
                Math.max(a.xCoord, b.xCoord), Math.max(a.yCoord, b.yCoord), Math.max(a.zCoord, b.zCoord), argb, true, 1F));
    }

    /** where 26.2's Gizmos.billboardTextOverBlock puts it */
    public static void textOverBlock(String text, int x, int y, int z, int line, int argb, float scale) {
        shapes.add(new Text(text, x + 0.5, y + 1.3 + line * 0.2, z + 0.5, argb, scale));
    }

    /** where 26.2's Gizmos.billboardTextOverMob puts it, at the mob's place when drawn */
    public static void textOverMob(Entity e, int line, String text, int argb, float scale) {
        shapes.add(new MobText(e, line, text, argb, scale));
    }

    public static final class Events {
        @SubscribeEvent
        public void draw(RenderWorldLastEvent e) {
            List<Shape> now = shapes;
            if (!now.isEmpty()) DebugDraw.draw(now, e.partialTicks);
        }
    }

    private static void draw(List<Shape> now, float partial) {
        Minecraft mc = Minecraft.getMinecraft();
        double cx = RenderManager.renderPosX, cy = RenderManager.renderPosY, cz = RenderManager.renderPosZ;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_LINE_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_CURRENT_BIT);
        GL11.glPushMatrix();
        GL11.glTranslated(-cx, -cy, -cz);
        mc.entityRenderer.disableLightmap(partial);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        Tessellator t = Tessellator.instance;
        for (Shape s : now) {
            if (s instanceof Line l) {
                GL11.glLineWidth(l.width());
                t.startDrawing(GL11.GL_LINES);
                colour(t, l.argb());
                t.addVertex(l.ax(), l.ay(), l.az());
                t.addVertex(l.bx(), l.by(), l.bz());
                t.draw();
            } else if (s instanceof Box b && b.filled()) {
                t.startDrawingQuads();
                colour(t, b.argb());
                box(t, b);
                t.draw();
            } else if (s instanceof Box b) {
                GL11.glLineWidth(b.width());
                edges(t, b);
            }
        }
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        FontRenderer font = mc.fontRenderer;
        for (Shape s : now) {
            if (s instanceof Text x) text(font, x.text(), x.x(), x.y(), x.z(), x.argb(), x.scale());
            else if (s instanceof MobText m && !m.e().isDead) {
                Entity en = m.e();
                double px = en.lastTickPosX + (en.posX - en.lastTickPosX) * partial, pz = en.lastTickPosZ + (en.posZ - en.lastTickPosZ) * partial,
                        py = en.lastTickPosY + (en.posY - en.lastTickPosY) * partial - en.yOffset;
                text(font, m.text(), Math.floor(px) + 0.5, py + 2.4 + m.line() * 0.25, Math.floor(pz) + 0.5, m.argb(), m.scale());
            }
        }
        mc.entityRenderer.enableLightmap(partial);
        GL11.glPopMatrix();
        GL11.glPopAttrib();
    }

    private static void colour(Tessellator t, int argb) {
        t.setColorRGBA(argb >> 16 & 0xFF, argb >> 8 & 0xFF, argb & 0xFF, argb >>> 24);
    }

    private static void box(Tessellator t, Box b) {
        double x0 = b.x0(), y0 = b.y0(), z0 = b.z0(), x1 = b.x1(), y1 = b.y1(), z1 = b.z1();
        // a floor (no height): its top face only
        if (y1 - y0 < 1E-6) {
            t.addVertex(x0, y0, z0);
            t.addVertex(x0, y0, z1);
            t.addVertex(x1, y0, z1);
            t.addVertex(x1, y0, z0);
            return;
        }
        t.addVertex(x0, y0, z0); t.addVertex(x1, y0, z0); t.addVertex(x1, y0, z1); t.addVertex(x0, y0, z1);
        t.addVertex(x0, y1, z0); t.addVertex(x0, y1, z1); t.addVertex(x1, y1, z1); t.addVertex(x1, y1, z0);
        t.addVertex(x0, y0, z0); t.addVertex(x0, y1, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y0, z0);
        t.addVertex(x0, y0, z1); t.addVertex(x1, y0, z1); t.addVertex(x1, y1, z1); t.addVertex(x0, y1, z1);
        t.addVertex(x0, y0, z0); t.addVertex(x0, y0, z1); t.addVertex(x0, y1, z1); t.addVertex(x0, y1, z0);
        t.addVertex(x1, y0, z0); t.addVertex(x1, y1, z0); t.addVertex(x1, y1, z1); t.addVertex(x1, y0, z1);
    }

    private static void edges(Tessellator t, Box b) {
        double x0 = b.x0(), y0 = b.y0(), z0 = b.z0(), x1 = b.x1(), y1 = b.y1(), z1 = b.z1();
        t.startDrawing(GL11.GL_LINES);
        colour(t, b.argb());
        double[][] c = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
        for (int i = 0; i < 4; i++) {
            double[] p = c[i], q = c[(i + 1) % 4];
            t.addVertex(p[0], y0, p[1]); t.addVertex(q[0], y0, q[1]);
            t.addVertex(p[0], y1, p[1]); t.addVertex(q[0], y1, q[1]);
            t.addVertex(p[0], y0, p[1]); t.addVertex(p[0], y1, p[1]);
        }
        t.draw();
    }

    private static void text(FontRenderer font, String s, double x, double y, double z, int argb, float scale) {
        RenderManager rm = RenderManager.instance;
        GL11.glPushMatrix();
        GL11.glTranslated(x, y, z);
        GL11.glRotatef(-rm.playerViewY, 0F, 1F, 0F);
        GL11.glRotatef(rm.playerViewX, 1F, 0F, 0F);
        float k = scale * TEXT;
        GL11.glScalef(-k, -k, k);
        // the font draws a colour with no alpha fully clear: an opaque one if none is given
        font.drawString(s, -font.getStringWidth(s) / 2, 0, (argb >>> 24) == 0 ? argb | 0xFF000000 : argb);
        GL11.glPopMatrix();
    }
}
