package acup.gunfeel.smoke.client;

import acup.gunfeel.smoke.SmokeFogBase;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Client: how lit smoke in a cell is, 0..1 (core's curve, SmokeFogBase.brightness, of the cell's light here). */
public final class SmokeLight {
    private SmokeLight() {
    }

    public static float brightness(Level level, BlockPos pos) {
        return SmokeFogBase.brightness(level.getMaxLocalRawBrightness(pos));
    }
}
