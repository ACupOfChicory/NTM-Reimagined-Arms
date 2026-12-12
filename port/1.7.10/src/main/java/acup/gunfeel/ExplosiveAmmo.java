package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

/** The rounds that blow up, told by their ammo (AmmoPath), not by how fast they fly (26.2: ExplosiveAmmo). */
public final class ExplosiveAmmo {
    private ExplosiveAmmo() {
    }

    public static boolean heavy(@Nullable BulletConfig config) {
        return config != null && config.onImpact != null && ExplosiveRule.heavyPath(AmmoPath.of(config));
    }

    /** a rocket (Panzerschreck, Stinger, Quadro, the missile launcher), not a 40 mm shell */
    public static boolean rocket(@Nullable BulletConfig config) {
        return heavy(config) && ExplosiveRule.rocketPath(AmmoPath.of(config));
    }

    /** the Jeremy turret's 240 mm shells: fast, but drawn by NTM as a model, not a tracer */
    public static boolean shell(@Nullable BulletConfig config) {
        return ExplosiveRule.shellPath(AmmoPath.of(config));
    }

    static float holeScale(BulletConfig config) {
        return heavy(config) ? 1.5F : 1F;
    }
}
