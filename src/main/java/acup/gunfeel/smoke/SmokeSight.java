package acup.gunfeel.smoke;

import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

/** A mob's sight through smoke ({@link SmokeSightBase}, core) as 26.2's hasLineOfSight asks it (MixinSmokeSight). */
public final class SmokeSight extends SmokeSightBase {
    private SmokeSight() {
    }

    /** {@code eyeHeight}: the y of the target's eyes, as {@code hasLineOfSight} gets it. */
    @Hook(HookPoint.SMOKE_SIGHT)
    public static boolean hides(LivingEntity looker, Entity target, double eyeHeight) {
        if (!(looker instanceof Mob) || !(looker.level() instanceof ServerLevel level)) return false;
        return hides(level, looker.getX(), looker.getEyeY(), looker.getZ(), target.getX(), eyeHeight, target.getZ());
    }
}
