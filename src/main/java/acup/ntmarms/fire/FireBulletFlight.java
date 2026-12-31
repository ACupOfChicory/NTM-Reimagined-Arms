package acup.ntmarms.fire;

import acup.ntmarms.BulletMotion;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

/** NTM's flame bullets' flight ({@link FireFlight}, core's): read off their config, the gas's rise given to MK4. */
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
    static boolean gunReady(com.hbm.items.weapon.sedna.GunBaseNTItem.GunState state) {
        return state == com.hbm.items.weapon.sedna.GunBaseNTItem.GunState.IDLE || state == com.hbm.items.weapon.sedna.GunBaseNTItem.GunState.COOLDOWN;
    }

    /** Change the swept segment BEFORE NTM tests collisions, not the position after an impact. */
    public static void gasTick(BulletBaseMK4Entity bullet) {
        if (!risingGas(bullet.config)) return;
        double mult = bullet.config.velocity + bullet.accel;
        if (mult <= 0) return;
        // the level counts the tick before it ticks the bullet: its first move is at tickCount 1, its step 0
        int tick = bullet.tickCount - 1;
        if (tick < 0) return;
        double speed = mult * 20, previous = tick == 0 ? 0 : FireFlight.gasStep(tick - 1, speed);
        double rise = FireFlight.gasStep(tick, speed) - previous;
        bullet.setDeltaMovement(bullet.getDeltaMovement().add(0, BulletMotion.ntm() == BulletMotion.SPEED ? rise : rise / mult, 0));
    }
}
