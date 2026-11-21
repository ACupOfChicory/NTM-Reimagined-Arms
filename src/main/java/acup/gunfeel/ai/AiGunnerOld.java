package acup.gunfeel.ai;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.ai.AiN05bAlike.Branch;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The stands' check of N05b: AiGunner's line of fire and its own cover (friendInLine, muzzle, ownCover, clearCrouched)
 * as they were before core took them, word for word but the lines marked "alike:" (the gunner's mob, aim and level
 * by its fields, the branch counts of AiN05bAlike, the offset's Vec3 made each time). Goes with the check, in the
 * cleanup after it.
 */
final class AiGunnerOld {
    private AiGunnerOld() {
    }

    static boolean friendInLine(AiGunner g) {
        Mob mob = g.mob(); // alike: the gunner's
        Vec3 aim = new Vec3(g.aimX, g.aimY, g.aimZ); // alike: the gunner's
        ServerLevel level = (ServerLevel) g.tickLevel; // alike: the base's
        ItemStack stack = mob.getMainHandItem();
        Vec3 eye = AiLean.eye(mob);
        double cone = AiBotsBase.wideLine ? g.clearCone() : AiGunnerBase.CLEAR_CONE; // alike: g., AiGunnerBase.
        AiN05bAlike.hit(AiBotsBase.wideLine ? Branch.WIDE : Branch.NARROW); // alike: hit
        double far = Math.max(2, aim.distanceTo(eye));
        // NTM sends the bullet along the body's turn (getYRot), not the head's
        double yaw = Math.toRadians(mob.getYRot()), pitch = Math.toRadians(mob.getXRot());
        Vec3 body = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        // the bullet leaves NTM's gun at its muzzle, off the eye to the side and down, and flies along the body's
        // line from there (AiBotsBase.leadLine)
        if (!AiBotsBase.leadLine) AiN05bAlike.hit(Branch.LEAD_OFF); // alike: hit
        Vec3 from = AiBotsBase.leadLine ? muzzle(g, eye, stack) : eye; // alike: g
        boolean first = AiBots.friendInLine(level, mob, eye, aim, cone); // alike: hit
        if (first) { AiN05bAlike.hit(Branch.FIRST); return true; } // alike: hit
        boolean second = AiBotsBase.wideLine && AiBots.friendInLine(level, mob, from, from.add(mob.getViewVector(1F).scale(far)), cone); // alike: hit
        if (second) { AiN05bAlike.hit(Branch.SECOND); return true; } // alike: hit
        boolean third = AiBotsBase.wideLine && AiBots.friendInLine(level, mob, from, from.add(body.scale(far)), cone); // alike: hit
        AiN05bAlike.hit(third ? Branch.THIRD : Branch.NONE); // alike: hit
        return third; // alike: hit
    }

    static boolean clearCrouched(AiGunner g, ServerLevel level) {
        Mob mob = g.mob(); // alike: the gunner's
        if (!g.hasAim) { AiN05bAlike.hit(Branch.CROUCH_NO_AIM); return false; } // alike: g.hasAim, hit
        Vec3 aim = new Vec3(g.aimX, g.aimY, g.aimZ); // alike: the gunner's
        Vec3 from = mob.position().add(0, AiPose.CROUCH_SIZE.eyeHeight() - AiGunnerBase.MUZZLE_DROP, 0); // alike: AiGunnerBase.
        boolean r = VoxelRay.blocked(AiBots.voxels(level), from.x, from.y, from.z, aim.x, aim.y, aim.z, Voxel.PROTECT_MASK) < 0; // alike: hit
        AiN05bAlike.hit(r ? Branch.CROUCH_CLEAR : Branch.CROUCH_BLOCKED); // alike: hit
        return r; // alike: hit
    }

    /** a block that stops bullets within MUZZLE_CLEAR of the gun along the line to the aim */
    static boolean ownCover(AiGunner g, ServerLevel level) {
        Mob mob = g.mob(); // alike: the gunner's
        Vec3 aim = new Vec3(g.aimX, g.aimY, g.aimZ); // alike: the gunner's
        Vec3 from = AiLean.eye(mob).add(0, -AiGunnerBase.MUZZLE_DROP, 0); // alike: AiGunnerBase.
        double len = from.distanceTo(aim);
        if (len < 1e-3) { AiN05bAlike.hit(Branch.OWN_SHORT); return false; } // alike: hit
        double t = VoxelRay.blocked(AiBots.voxels(level), from.x, from.y, from.z, aim.x, aim.y, aim.z, Voxel.PROTECT_MASK);
        AiN05bAlike.hit(t < 0 ? Branch.OWN_CLEAR : t * len < AiGunnerBase.MUZZLE_CLEAR ? Branch.OWN_NEAR : Branch.OWN_FAR); // alike: hit
        return t >= 0 && t * len < AiGunnerBase.MUZZLE_CLEAR; // alike: AiGunnerBase.
    }

    /**
     * Where its gun's bullet starts: the eye and the receiver's projectile offset (scoped when it aims), turned with
     * the body as EntityBulletBaseMK4 turns it (NTM's offset is forward, up, aside; its Vec3 the other way round)
     */
    static Vec3 muzzle(AiGunner g, Vec3 eye, ItemStack stack) {
        Mob mob = g.mob(); // alike: the gunner's
        ItemGunBaseNT gun = g.gun(); // alike: g.
        if (gun == null) { AiN05bAlike.hit(Branch.NO_GUN); return eye; } // alike: hit
        acup.gunfeel.Vec3d o = g.offset(ItemGunBaseNT.getIsAiming(stack)); // alike: g.
        Vec3 offsetMc = o == null ? null : new Vec3(o.x(), o.y(), o.z()); // alike: made each time
        if (offsetMc == null) { AiN05bAlike.hit(Branch.NO_OFFSET); return eye; } // alike: hit
        AiN05bAlike.hit(Branch.OFFSET); // alike: hit
        return eye.add(offsetMc.xRot((float) Math.toRadians(-mob.getXRot())).yRot((float) Math.toRadians(-mob.getYRot())));
    }
}
