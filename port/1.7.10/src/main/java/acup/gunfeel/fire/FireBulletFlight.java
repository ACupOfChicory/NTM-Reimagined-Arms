package acup.gunfeel.fire;

import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT.GunState;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

/** NTM's flame bullets' flight ({@link FireFlight}, core's): read off their config. */
public final class FireBulletFlight {
    private FireBulletFlight() {
    }

    public static FireFlight of(BulletConfig c) {
        return new FireFlight(c.velocity * 20.0, c.gravity, c.spread, c.expires, risingGas(c));
    }

    public static boolean risingGas(BulletConfig c) {
        return c != null && (c == XFactoryFlamer.flame_gas || c == XFactoryFlamer.flame_topaz_gas);
    }

    /**
     * Whether NTM fires a gun in this state when its key is held: idle, or between two shots (its cooldown); not while
     * it is being drawn, reloaded or is jammed (Lego fires from IDLE, and a held automatic goes IDLE again on its own).
     */
    static boolean gunReady(GunState state) {
        return state == GunState.IDLE || state == GunState.COOLDOWN;
    }

    /**
     * The gas bullet's rise (both sides, MixinFlamerGas): its way of this tick changed before NTM tests what it meets, as
     * the client's stream draws it (26.2's gasTick).
     */
    public static void gasTick(com.hbm.entity.projectile.EntityBulletBaseMK4 bullet) {
        if (!risingGas(bullet.config)) return;
        double mult = bullet.config.velocity + bullet.accel;
        if (mult <= 0) return;
        // the level counts the tick before it ticks the bullet: its first move is at ticksExisted 1, its step 0
        int tick = bullet.ticksExisted - 1;
        if (tick < 0) return;
        double speed = mult * 20, previous = tick == 0 ? 0 : FireFlight.gasStep(tick - 1, speed);
        bullet.motionY += (FireFlight.gasStep(tick, speed) - previous) / mult;
    }
}
