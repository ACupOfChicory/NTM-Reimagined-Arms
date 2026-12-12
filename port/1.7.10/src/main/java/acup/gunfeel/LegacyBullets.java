package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBullet;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;

import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;

/**
 * NTM's old bullet, EntityBullet (26.2: LegacyBullets): the hunter chopper's and the cyber crab's; no gun of a player
 * fires it. NTM counts its hit at the creature's middle, leaves no hole and breaks only vanilla glass. With npcShots
 * (server, on by default; MixinLegacyBullet) it is counted where it met the model, follows the bullet rules for blocks
 * ("break", "pass"; not "pierce": it has no BulletConfig to pierce with) and leaves a hole where it stops in a block.
 */
public final class LegacyBullets {
    private LegacyBullets() {
    }

    public static boolean on() {
        return ReaimTimes.flag("npcShots", true);
    }

    // the round whose hole it leaves: a plain one; the hole's look comes from the block, not the round
    static BulletConfig holeRound() {
        return XFactory762mm.r762_fmj;
    }

    /**
     * the head's or a limb's multiplier of {@code target} hit at {@code point} (null: NTM's middle, none), taken after the
     * armour: waits for foxtrot's HeadDamage (beamMultiplier), as BeamTurrets
     */
    public static float multiplier(Entity target, @Nullable Vec3 point) {
        return 1F;
    }

    /** it stopped in this block: its hole on the players' screens around */
    public static void stuck(EntityBullet bullet, double vx, double vy, double vz, BlockHit hit) {
        if (bullet.worldObj.isRemote) return;
        if (TestLog.server)
            TestLog.s(bullet.getEntityId(), "legacy_hole", "block", WorldLog.block(bullet.worldObj, hit.pos), "pos", hit.pos, "at", hit.hitVec);
        ImpactHolePayload.send(bullet.worldObj, holeRound().id, hit, vx, vy, vz, bullet.getEntityId());
    }
}
