package acup.gunfeel.crosshair;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.Crosshair;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

// Client: the dynamic crosshair in place of NTM's while an NTM gun is in the main hand (MixinClientRegistry). Look and
// behaviour after the dynamic crosshair of TACZ Refabricated (Sh1roCu, The Unnamed), itself after TaCZ: Labs by
// Txt-Text (GPL-3.0); written here from how it looks and moves, with the numbers of its settings the owner plays with
// (the widest spread 20, the speed 20, the shot's jump 2.0), no code taken.
//  - The gap: the style's base, plus the spread of a shot fired now (CrosshairSpread: NTM's and the mod's, the stance,
//    moving, the air), plus the jump each shot gives. The spread as TaCZ's inaccuracy would be for the same scatter, and
//    0.8 GUI pixels to each of it, at most 20.
//  - The jump: the shot's upward kick (NTM's recoil, degrees) × 5, at least 1, × 2.0, all of it at most 20; it dies
//    away and the gap follows the sum smoothly, both at the speed 20 a second (frame rate free).
//  - Aiming down the sights it fades out where NTM hides its own crosshair; a gun NTM draws none for gets none.
//  - Kept NTM's: the Stinger's (its lock-on), the guns of no class (CrosshairClass). Always on, no setting.
public final class DynamicCrosshair {
    private DynamicCrosshair() {
    }

    public static final float MAX_SPREAD = CrosshairGap.MAX_SPREAD, SPEED = CrosshairGap.SPEED,
            SHOT_JUMP = CrosshairGap.SHOT_JUMP, PIXELS_PER_INACCURACY = CrosshairGap.PIXELS_PER_INACCURACY;
    public static final double INACCURACY_SPREAD = CrosshairGap.INACCURACY_SPREAD;

    /** the gap and the jump; NaN before the first frame */
    public static final class Gap extends CrosshairGap.Gap {
    }

    private static final Gap GAP = new Gap();
    private static final CrosshairFrame FRAME = new CrosshairFrame(GAP);
    private static final CrosshairFrame.StyleCache STYLE = new CrosshairFrame.StyleCache();
    private static final Drawing DRAW = new Drawing();

    private static final class Drawing implements CrosshairFrame.Fill {
        GuiGraphicsExtractor g;
        @Override public int width() { return g.guiWidth(); }
        @Override public int height() { return g.guiHeight(); }
        @Override public void fill(int x0, int y0, int x1, int y1, int color) { g.fill(x0, y0, x1, y1, color); }
    }

    // the stand: the gap and the style last drawn, the spread then (NTM's)
    public static int lastGap;
    public static @Nullable CrosshairStyle lastStyle;
    public static float lastSpread;
    // the stand: frames it took NTM's place, frames it drew lines in
    public static int took, drawn;

    /** the spread as TaCZ's inaccuracy for the same scatter */
    public static double inaccuracy(float spread) {
        return CrosshairGap.inaccuracy(spread);
    }

    /** NTM's recoil asked for a kick this tick (MixinItemGunBaseNT) */
    public static void kick(float vertical) {
        if (vertical != 0F) GAP.shot(vertical);
    }

    /** the GUI pixel the crosshair stands on: vanilla's, the left (upper) of the two middle ones */
    public static int centre(int size) {
        return CrosshairGap.centre(size);
    }

    /** the style for this gun, or null for NTM's crosshair */
    public static @Nullable CrosshairStyle style(ItemStack stack) {
        Item item = stack.getItem();
        long now = System.nanoTime();
        // the class looked up once a second at most (the gun editor may change the kick preset)
        if (STYLE.miss(item, now)) {
            STYLE.styled = CrosshairClass.of(BuiltInRegistries.ITEM.getKey(item).toString());
        }
        return STYLE.styled;
    }

    /**
     * Draws the crosshair for the gun in the main hand instead of NTM's: true when it took NTM's place (drawn or hidden
     * while aiming), false for NTM's own
     */
    public static boolean render(GuiGraphicsExtractor g) {
        if (!Config.enabled || !acup.gunfeel.compat.Feature.DYNAMIC_CROSSHAIR.on()) return false;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return false;
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof ItemGunBaseNT gun) || gun instanceof com.hbm.items.weapon.sedna.impl.ItemGunStinger) return false;
        CrosshairStyle style = style(stack);
        if (style == null) return false;
        var config = gun.getConfig(stack, 0);
        long now = System.nanoTime();
        // another gun, or none drawn for a while: from scratch, no jump kept from before
        if (FRAME.resetNeeded(stack.getItem(), now)) {
            FRAME.resetGap();
            FRAME.start(stack.getItem(), now);
        }
        double dt = FRAME.elapsed(now);
        boolean aiming = ItemGunBaseNT.getIsAiming(stack);
        float spread = CrosshairSpread.spread(player, stack, aiming);
        int gap = FRAME.step(style, spread, dt);
        lastGap = gap;
        lastStyle = style;
        lastSpread = spread;
        took = FRAME.take(took);
        if (config.getCrosshair(stack) == Crosshair.NONE) return true;
        // fading out with the sights where NTM hides its crosshair
        //? if >=26 {
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        //?} else {
        /*float pt = mc.getTimer().getGameTimeDeltaPartialTick(false);
        *///?}
        float aim = config.getHideCrosshair(stack) ? ItemGunBaseNT.prevAimingProgress + (ItemGunBaseNT.aimingProgress - ItemGunBaseNT.prevAimingProgress) * pt : 0F;
        FRAME.drawn = drawn;
        if (!FRAME.lines(aim)) return true;
        drawn = FRAME.drawn;
        DRAW.g = g;
        FRAME.draw(style, gap, DRAW);
        DRAW.g = null;
        return true;
    }
}
