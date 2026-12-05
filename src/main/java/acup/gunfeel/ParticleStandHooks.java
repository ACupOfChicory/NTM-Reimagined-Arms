package acup.gunfeel;

/**
 * ParticleStand's switch, apart from the stand: the particle engine's mixins read it every tick and every frame of every
 * game, and reading the stand's own field made the whole stand class (its scenes and all) in a player's game, where a
 * slip in it crashed the game (X1738). Its statics are made only when the switch is on.
 */
public final class ParticleStandHooks {
    /** -PparticleStand=<dir>: the stand's folder; without it the stand is off */
    public static final String DIR = System.getProperty("ntmgunfeel.particleStand", "");
    public static final boolean ON = !DIR.isBlank();

    private ParticleStandHooks() {
    }
}
