package acup.gunfeel;

import com.mojang.blaze3d.systems.RenderSystem;

/**
 * 1.21.1's default blend (RenderSystem.defaultBlendFunc: particles, rain, the GUI's pictures) leaves the last alpha
 * drawn in the target; 26.2's adds the cover up. Where a target's alpha is read as the cover of what was drawn into it
 * (the smoke's composite: SmokeRender; the shocked HUD's texture: ShockHud), a faint particle over glass would leave
 * the glass's cover lost. While {@link #on} the default blend adds it up too (MixinBlendCover); the colours are the same.
 */
public final class BlendCover {
    private static boolean on;

    private BlendCover() {
    }

    public static boolean on() {
        return on;
    }

    /** Switched, and the blend now set brought to it (much is drawn with the default taken as already set). */
    public static void set(boolean cover) {
        on = cover;
        RenderSystem.defaultBlendFunc();
    }
}
