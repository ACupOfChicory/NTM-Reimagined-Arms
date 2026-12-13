package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

/** A round's family by its ammunition, not by its starting speed (26.2: ExplosiveAmmo). */
public final class ExplosiveAmmo {
    private ExplosiveAmmo() {
    }

    /** a launcher's round: a 40 mm shell or a rocket */
    public static boolean heavy(@Nullable BulletConfig config) {
        if (config == null || config.onImpact == null) return false;
        String path = AmmoNames.path(config);
        return path != null && ExplosiveRule.heavyPath(path);
    }

    /** a rocket (Panzerschreck, Stinger, Quadro, the missile launcher), not a 40 mm shell */
    public static boolean rocket(@Nullable BulletConfig config) {
        return heavy(config) && ExplosiveRule.rocketPath(AmmoNames.path(config));
    }

    /** the Jeremy turret's 240 mm shells: fast, but drawn by NTM as a model, not a tracer */
    public static boolean shell(@Nullable BulletConfig config) {
        String path = AmmoNames.path(config);
        return path != null && ExplosiveRule.shellPath(path);
    }

    /** the round leaves a scorch on a block, not a hole: it blows up or burns there */
    static boolean scorches(BulletConfig config) {
        if (config.onImpact == null) return false;
        String path = AmmoNames.path(config);
        return path == null || !ExplosiveRule.creatureOnlyPath(path);
    }

    static float holeScale(@Nullable BulletConfig config) {
        return heavy(config) ? 1.5F : 1F;
    }
}
