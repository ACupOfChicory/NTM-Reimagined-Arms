package acup.gunfeel.ai;

import java.util.List;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import acup.gunfeel.ModelBox;
import acup.gunfeel.ModelHits;
import acup.gunfeel.Vec3d;
import acup.gunfeel.host.Body;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * An AI mob leaning round a corner, on the server: where its eyes are (what it sees, where its shots leave from: the
 * NTM bullet, MixinAiLeanShot), where the parts of its body are for those who look at it, and its body's boxes for
 * the shots at it while no client has drawn it (ModelHits: a head out past the corner is out of its upright hitbox).
 * The geometry is the pose layer's (AiLeanBase, AiPoseGeometryBase), so a shot leaves where the gun is drawn. Server thread.
 */
public final class AiLean extends AiLeanBase {
    private static final Vec3Maker<Vec3d> VECTOR = Vec3d::new;
    static final Staff STAFF = new Staff() {
        @Override public @Nullable LeanPose pose(Body b) { return AiPose.of((EntityLivingBase) EntityBody.entity(b)); }
        @Override public long gameTime(Body b) { return EntityBody.entity(b).worldObj.getTotalWorldTime(); }
        @Override public boolean hitsEnabled() { return ModelHits.enabled(); }
        @Override public long caught(Object level, Body b) { return ModelHits.caught((World) level, EntityBody.entity(b)); }
        @Override public void forget(Object level, Body b, long put) { ModelHits.forget((World) level, EntityBody.entity(b), put); }
        @Override public void put(Object level, Body b, float yaw, List<ModelBox> boxes) {
            ModelHits.put((World) level, (EntityLivingBase) EntityBody.entity(b), yaw, boxes);
        }
    };

    private AiLean() {
    }

    /** whether it may lean at all: shots at a leaned head need the model's boxes (else a step aside, as before) */
    static boolean may() {
        return AiLeanBase.may(STAFF);
    }

    /** the lean now, −1 .. 1 (0 for any mob that does not lean) */
    public static float frac(Entity entity) {
        return AiLeanBase.frac(STAFF, EntityBody.of(entity));
    }

    /** where its eyes are: leaned, or the game's own (the eyes of its stance: EntityBody) */
    public static Vec3d eye(Entity entity) {
        Vec3d answer = AiLeanBase.eye(STAFF, EntityBody.of(entity), VECTOR);
        if (answer != null) return answer;
        double[] at = new double[3];
        EntityBody.of(entity).eye(at);
        return new Vec3d(at[0], at[1], at[2]);
    }

    /** how far its eyes are from where they would be upright (what NTM's bullet starts off by) */
    public static Vec3d eyeShift(EntityLivingBase e) {
        Vec3d answer = AiLeanBase.eyeShift(STAFF, EntityBody.of(e), VECTOR);
        return answer == null ? Vec3d.ZERO : answer;
    }

    /** a point of its middle line, {@code up} blocks above its feet, where it is with the lean */
    public static Vec3d point(EntityLivingBase e, double up) {
        return AiLeanBase.point(STAFF, EntityBody.of(e), up, VECTOR);
    }

    // ------------------------------------------------------------------ boxes for shots, with no client

    public static List<ModelBox> boxes(byte stance, boolean aiming, float frac, float yBodyRot) { return AiLeanBase.boxes(stance, aiming, frac, yBodyRot); }

    /** its own boxes taken back, if they are still the ones kept (a client's newer pose stays); returns none */
    static long drop(WorldServer level, EntityLivingBase e, long put) {
        return AiLeanBase.drop(STAFF, level, EntityBody.of(e), put);
    }

    /**
     * Each tick: leaned, its boxes, unless a client drew it lately (a client's model is the real one); upright again,
     * the boxes it put taken back. {@code put} is the tick it last put its own (Long.MIN_VALUE: none); returns the new.
     */
    static long boxes(WorldServer level, EntityLivingBase e, boolean aiming, long put, long tick) {
        return AiLeanBase.boxes(STAFF, level, EntityBody.of(e), aiming, put, tick);
    }
}
