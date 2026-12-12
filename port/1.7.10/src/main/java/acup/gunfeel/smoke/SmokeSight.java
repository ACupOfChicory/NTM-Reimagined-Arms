package acup.gunfeel.smoke;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.WorldServer;

/** A mob's sight through smoke ({@link SmokeSightBase}, core) as canEntityBeSeen asks it (26.2: SmokeSight). */
public final class SmokeSight extends SmokeSightBase {
    private SmokeSight() {
    }

    /** {@code eyeHeight}: the y of the target's eyes, as {@code canEntityBeSeen} gets it. */
    public static boolean hides(EntityLivingBase looker, Entity target, double eyeHeight) {
        if (!(looker instanceof EntityLiving) || !(looker.worldObj instanceof WorldServer level)) return false;
        return hides(level, looker.posX, looker.posY + looker.getEyeHeight(), looker.posZ, target.posX, eyeHeight, target.posZ);
    }
}
