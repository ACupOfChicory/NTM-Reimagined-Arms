package acup.ntmarms;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;

import net.minecraft.client.Minecraft;

/**
 * 1.21.1's own: a held gun is all of it the hand's to a shader pack. Iris draws the hands with an eighth of the depth, and
 * a pack takes what is nearer than 0.56 for them: 2.5 blocks from the eye, enough for the game's hands. NTM's guns are
 * drawn large and far, and the part of them beyond it is the world to the pack, a tenth of a block from the eye: within
 * the player's own body, whose shadow lay on the end of every gun and on the hand there, whatever the sun. Photon, which
 * keeps the cracks of a block being broken apart, laid them over that part too. So once the hands are drawn the depth of
 * that part is set just below 0.56, in the same order. All nearer stays as it was: with the whole of the hands moved
 * nearer the player's own shadow fell on them. When the pack's picture is finished the depth is put back: the muzzle's
 * smoke and flash (MuzzleOverPack) are drawn by it.
 */
public final class HandNearPack {
    // the hands end at 0.5 + 0.5 * 0.125 = 0.5625; what the world has there is a tenth of a block from the eye
    private static final String FSH = """
            #version 330
            uniform sampler2D Depth;
            uniform float Back;
            void main() {
                float d = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
                if (d <= 0.5598 || d > (Back > 0.5 ? 0.5599356 : 0.56251)) discard;
                gl_FragDepth = 0.5598 + (d - 0.5598) * (Back > 0.5 ? 20.0 : 0.05);
            }
            """, VSH = """
            #version 330
            void main() {
                gl_Position = vec4(vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2)) * 2.0 - 1.0, 0.0, 1.0);
            }
            """;
    private static int program, vao;
    private static boolean broken, near;

    private HandNearPack() {
    }

    /** MixinIrisHand: Iris has drawn the hands' solid things, the pack's lighting is next */
    public static void drawn() {
        near = false;
        var mc = Minecraft.getInstance();
        if (broken || !Config.enabled || mc.player == null || !InstantSwitch.isGun(mc.player.getMainHandItem())) return;
        near = pass(false);
    }

    /** AFTER_LEVEL, before anything is laid over the pack's picture */
    static void back() {
        if (near) pass(true);
        near = false;
    }

    private static boolean pass(boolean back) {
        try {
            if (program == 0) program = link();
            if (vao == 0) vao = GL30.glGenVertexArrays();
            CoverDepths.after();
            draw(back);
            return true;
        } catch (RuntimeException | LinkageError e) {
            broken = true;
            NtmArms.LOGGER.error("[hands] with a shader pack the end of a gun may be dark from now on", e);
            return false;
        }
    }

    private static void draw(boolean back) {
        var main = Minecraft.getInstance().getMainRenderTarget();
        int x = GlStateManager.Viewport.x(), y = GlStateManager.Viewport.y(), w = GlStateManager.Viewport.width(), h = GlStateManager.Viewport.height();
        int unit = GlStateManager._getActiveTexture();
        RenderSystem.activeTexture(GL20.GL_TEXTURE0);
        int texture = GlStateManager._getInteger(GL11.GL_TEXTURE_BINDING_2D), sampler = GlStateManager._getInteger(GL33.GL_SAMPLER_BINDING);
        BufferUploader.reset();
        try {
            CoverDepths.bindDepthAlone();
            GlStateManager._viewport(0, 0, main.width, main.height);
            GlStateManager._bindTexture(CoverDepths.afterTexture());
            GL33.glBindSampler(0, 0);
            GlStateManager._disableCull();
            GlStateManager._enableDepthTest();
            GlStateManager._depthFunc(GL11.GL_ALWAYS);
            GlStateManager._depthMask(true);
            GlStateManager._glUseProgram(program);
            GlStateManager._glUniform1i(GlStateManager._glGetUniformLocation(program, "Depth"), 0);
            GL20.glUniform1f(GlStateManager._glGetUniformLocation(program, "Back"), back ? 1F : 0F);
            GlStateManager._glBindVertexArray(vao);
            GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        } finally {
            GlStateManager._glBindVertexArray(0);
            GlStateManager._glUseProgram(0);
            GlStateManager._depthFunc(GL11.GL_LEQUAL);
            GlStateManager._enableCull();
            GL33.glBindSampler(0, sampler);
            GlStateManager._bindTexture(texture);
            RenderSystem.activeTexture(unit);
            main.bindWrite(false);
            GlStateManager._viewport(x, y, w, h);
        }
    }

    private static int link() {
        int v = compile(GL20.GL_VERTEX_SHADER, VSH), f = compile(GL20.GL_FRAGMENT_SHADER, FSH), p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        GL20.glLinkProgram(p);
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) throw new IllegalStateException(GL20.glGetProgramInfoLog(p));
        return p;
    }

    private static int compile(int type, String text) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, text);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) throw new IllegalStateException(GL20.glGetShaderInfoLog(s));
        return s;
    }
}
