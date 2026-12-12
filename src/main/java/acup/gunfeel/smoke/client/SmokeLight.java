package acup.gunfeel.smoke.client;

import acup.gunfeel.smoke.SmokeFogBase;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Client: how lit smoke in a cell is, 0..1 (core's curve, SmokeFogBase.brightness, of the cell's light here). */
public final class SmokeLight {
    private SmokeLight() {
    }

    public static float brightness(Level level, BlockPos pos) {
        //? if >=26 {
        return SmokeFogBase.brightness(level.getMaxLocalRawBrightness(pos));
        //?} else {
        /*// 1.21.1's client keeps the sky at noon's (ClientSky)
        return SmokeFogBase.brightness(level.getMaxLocalRawBrightness(pos, acup.gunfeel.ClientSky.darken(level)));
        *///?}
    }
}
