package acup.gunfeel;

/**
 * How far the mod's sounds are heard. 26.2 has it in sounds.json (attenuation_distance); 1.7.10 fades every sound out
 * over 16 blocks, so one heard farther is played nearer the ear and one heard less far farther from it, on the same line.
 */
final class SoundReach {
    /** the game's own distance, 26.2's for a sound that says none */
    static final float GAME = 16F;

    private SoundReach() {
    }

    /** over how many blocks 26.2 fades the sound out (its sounds.json; SoundReachTest) */
    static float of(String id) {
        if (!id.startsWith("ntmgunfeel:")) return GAME;
        String path = id.substring("ntmgunfeel:".length());
        if (path.startsWith("bullet.whizz")) return 8F;
        if (path.startsWith("bullet.crack")) return 12F;
        if (path.startsWith("bullet.hit.")) return 24F;
        if (path.startsWith("bullet.ricochet.") || path.startsWith("ai.voice.")) return 32F;
        return GAME;
    }

    /**
     * where to play a sound made at a for an ear at e to hear it fade out over {@code reach} blocks; false: not heard.
     * One that reaches farther than the game's goes as on 26.2 (BulletFxBase.placed)
     */
    static boolean placed(double ax, double ay, double az, double ex, double ey, double ez, float reach, double[] p) {
        if (reach >= GAME) return BulletFxBase.placed(ax, ay, az, ex, ey, ez, reach, GAME, p);
        double dx = ax - ex, dy = ay - ey, dz = az - ez;
        if (reach <= 0F || dx * dx + dy * dy + dz * dz >= (double) reach * reach) return false;
        double k = GAME / reach;
        p[0] = ex + dx * k;
        p[1] = ey + dy * k;
        p[2] = ez + dz * k;
        return true;
    }
}
