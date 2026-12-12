package acup.gunfeel.fire;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

/** Burning fuel that sticks (26.2: StickyFuel): here which bullets are a flamethrower's. */
public final class StickyFuel {
    private StickyFuel() {
    }

    /**
     * A flamethrower's stream bullet (diesel, gas, napalm, balefire; the Topaz's too), not the Daybreaker's shell: a
     * flame, not a projectile. It wears no block and shatters no glass.
     */
    public static boolean stream(BulletConfig c) {
        return c != null && !daybreaker(c) && (c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_FIRE || c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_BALEFIRE);
    }

    /** the Daybreaker's shell */
    public static boolean daybreaker(BulletConfig c) {
        return c == XFactoryFlamer.flame_daybreaker_diesel || c == XFactoryFlamer.flame_daybreaker_gas || c == XFactoryFlamer.flame_daybreaker_napalm
                || c == XFactoryFlamer.flame_daybreaker_balefire;
    }
}
