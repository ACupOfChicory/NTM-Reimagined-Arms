package acup.gunfeel.smoke.client;

import java.util.List;

import acup.gunfeel.Config;
import acup.gunfeel.render.RenderFrame1710;
import acup.gunfeel.smoke.SmokeClouds;
import net.minecraft.client.Minecraft;

/**
 * Client: the drawn clouds' cells in one texture, for the raymarch (26.2: SmokeAtlas, whose texels these are). The
 * slots, the rows sent and the texels are core's ({@link SmokeAtlasSlots}, {@link SmokeAtlasTexels}); here the clouds
 * to draw and the world's light.
 */
public final class SmokeAtlas {
    private static boolean wired;

    private SmokeAtlas() {
    }

    private static void wire() {
        if (wired) return;
        wired = true;
        SmokeAtlasSlots.init(RenderFrame1710.PORT, (x, y, z) -> SmokeLight.brightness(Minecraft.getMinecraft().theWorld, x, y, z));
    }

    /** the atlas's GL texture (0: none) */
    static int view() {
        return RenderFrame1710.PORT.textureName(SmokeAtlasSlots.texture());
    }

    /** The clouds in the atlas now, nearest first. */
    public static List<SmokeAtlasSlots.Slot> drawn() {
        return SmokeAtlasSlots.drawn();
    }

    /**
     * Every client tick after the clouds stepped: picks the nearest clouds to draw (up to smokeMaxClouds, within
     * smokeDistance, none still catching up) and sends the tiles of those that changed.
     */
    public static void update() {
        wire();
        SmokeClouds all = SmokeClient.current();
        var level = Minecraft.getMinecraft().theWorld;
        if (all == null || all.isEmpty() || level == null || !SmokeRender.wanted()) {
            SmokeAtlasSlots.none();
            return;
        }
        long t0 = System.nanoTime();
        SmokeAtlasSlots.ensure();
        SmokeAtlasSlots.update(SmokeClient.nearest(all, RenderFrame1710.camX(), RenderFrame1710.camY(), RenderFrame1710.camZ(),
                level.getTotalWorldTime(), Config.smokeDistance, Math.min(SmokeAtlasSlots.SLOTS, Config.smokeMaxClouds)));
        SmokeStats.add(SmokeStats.ATLAS, System.nanoTime() - t0);
    }

    /** Frees the atlas and its upload buffer; the next cloud to draw makes them again. */
    public static void close() {
        wire();
        SmokeAtlasSlots.close();
    }
}
