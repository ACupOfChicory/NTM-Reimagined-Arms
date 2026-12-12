package acup.gunfeel;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import acup.gunfeel.host.PierceShots;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * The blocks a bullet pierced this tick, so that a creature hit on the way gets the damage the bullet has where it is
 * (26.2: PierceSteps; the account is core's, PierceStepsBase). NTM 1.7.10 asks for the blocks of the whole tick's path
 * first and looks for creatures after, as on 26.2.
 */
public final class PierceSteps extends PierceStepsBase {
    /** the bullet's own steps (MixinBulletServer) */
    public interface Holder {
        PierceSteps gunfeel$steps();
    }

    public PierceSteps() {
        from = Vec3.createVectorHelper(0, 0, 0);
    }

    public static PierceSteps of(EntityBulletBaseMK4 bullet) {
        return ((Holder) bullet).gunfeel$steps();
    }

    /** a new tick's path from {@code from}: kept, so never one the game may move */
    public void start(Vec3 from) {
        startOf(from);
    }

    /** a block pierced, paid for at once: the damage was {@code before} */
    public void pierced(BlockHit in, BlockHit out, float before, double spentBefore) {
        piercedOf(in, out, before, spentBefore);
    }

    /** a creature is hit at {@code at}: the bullet's damage as it is there */
    public void enter(EntityBulletBaseMK4 bullet, Vec3 at) {
        enterOf(bullet, at);
    }

    /** the tick is over: what is still owed is paid by the damage the bullet has now */
    public void finish(EntityBulletBaseMK4 bullet) {
        finishOf(bullet);
    }

    static final class Reads implements PierceShots {
        @Override public Object location(Object hit) { return ((BlockHit) hit).hitVec; }
        @Override public double distance(Object point, Object from) { return ((Vec3) point).distanceTo((Vec3) from); }
        @Override public float water(Object bullet, Object in) { return BulletServer.water((EntityBulletBaseMK4) bullet, ((BlockHit) in).hitVec); }
        @Override public float damage(Object bullet) { return ((EntityBulletBaseMK4) bullet).damage; }
        @Override public void damage(Object bullet, float value) { ((EntityBulletBaseMK4) bullet).damage = value; }

        @Override
        public float pierced(Object level, Object in, Object out, float damage, Object bullet, Materials.Penetration penetration) {
            return PassableClip.pierced((World) level, (BlockHit) in, (BlockHit) out, damage, ((EntityBulletBaseMK4) bullet).config, penetration);
        }

        @Override
        public void stopAt(Object bullet, Object in) {
            Vec3 p = ((BlockHit) in).hitVec;
            ((EntityBulletBaseMK4) bullet).setPosition(p.xCoord, p.yCoord, p.zCoord);
            ((EntityBulletBaseMK4) bullet).setDead();
        }

        @Override
        public void logLater(int id, int blocks, Object bullet) {
            TestLog.s(id, "pierce_later", "blocks", blocks, "damage", ((EntityBulletBaseMK4) bullet).damage);
        }

        @Override
        public void logBlock(Object raw, Object world, Object hit, float left) {
            EntityBulletBaseMK4 bullet = (EntityBulletBaseMK4) raw;
            World level = (World) world;
            BlockHit in = (BlockHit) hit;
            TestLog.s(bullet.getEntityId(), "block", "block", WorldLog.block(level, in.pos), "pos", in.pos, "at", in.hitVec, "material",
                    WorldLog.material(level, in), "result", left < 0F ? "stop" : "pierce", "why", "after_entity", "damage", bullet.damage, "left", left);
        }
    }
}
