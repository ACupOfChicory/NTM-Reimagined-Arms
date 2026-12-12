package acup.gunfeel;

import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

// 1.21.1 only: how much the sky's light is lessened now, 0 (noon) to 11 (midnight), by the time, rain and thunder.
// Level.getSkyDarken() keeps it up to date on the server only: a client's is worked out once, as the level is made, at
// noon (26.2's client does it every tick). Level.updateSkyBrightness's own sum, the level left as it is.
public final class ClientSky {
    private ClientSky() {
    }

    public static int darken(Level level) {
        return darken(level.getRainLevel(1.0F), level.getThunderLevel(1.0F), level.getTimeOfDay(1.0F));
    }

    static int darken(float rain, float thunder, float timeOfDay) {
        double r = 1.0 - (double) (rain * 5.0F) / 16.0;
        double t = 1.0 - (double) (thunder * 5.0F) / 16.0;
        double day = 0.5 + 2.0 * Mth.clamp((double) Mth.cos(timeOfDay * (float) (Math.PI * 2)), -0.25, 0.25);
        return (int) ((1.0 - day * r * t) * 11.0);
    }
}
