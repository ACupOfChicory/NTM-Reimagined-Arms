package acup.gunfeel;

import java.util.Map;
import java.util.WeakHashMap;

import acup.gunfeel.guard.GuardSettings;
import acup.gunfeel.guard.PlayerBody;
import acup.gunfeel.guard.PlayerBody.Arm;
import acup.gunfeel.guard.PlayerBody.Stance;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;

/**
 * With the guard on a player's own client is not asked how its player stands: one whom no other client has drawn lately
 * is hit by the body the server builds itself (PlayerBody), not by the plain box, which is larger. Server thread.
 */
final class PlayerBodies {
    private static final Map<ServerPlayer, PlayerBody.Walk> WALKS = new WeakHashMap<>();
    /** the stand's: steps are its own, the guard off */
    static boolean stand;

    private PlayerBodies() {
    }

    /** the level's tick is over */
    static void tick(ServerLevel level) {
        if (!GuardSettings.get().refuses()) {
            if (!stand) WALKS.clear();
            ModelHits.unbuild(level);
            return;
        }
        for (ServerPlayer p : level.players()) {
            if (!p.isAlive() || p.isSpectator()) continue;
            step(p);
            ModelHits.build(level, p, walk(p).yaw(), () -> PlayerBody.boxes(look(p)));
        }
    }

    static void step(ServerPlayer p) {
        walk(p).tick(p.getX(), p.getZ(), p.getYRot(), sits(p) && p.getVehicle() instanceof LivingEntity mount ? mount.yBodyRot : Float.NaN);
    }

    static PlayerBody.Walk walk(ServerPlayer p) {
        return WALKS.computeIfAbsent(p, k -> new PlayerBody.Walk());
    }

    /**
     * The turn of a player's body. The game's own on the server follows only the head: a player stands still within
     * their tick there, and one who runs sideways would have the pose a client drew turned back by up to 50 degrees.
     */
    static float yaw(ServerPlayer p) {
        var walk = WALKS.get(p);
        return walk == null ? p.yBodyRot : walk.yaw();
    }

    /** the stand's: from the start */
    static void forget() {
        WALKS.clear();
    }

    private static boolean sits(Entity e) {
        return e.isPassenger() && e.getVehicle() != null && e.getVehicle().shouldRiderSit();
    }

    static PlayerBody.Look look(ServerPlayer p) {
        var walk = walk(p);
        Stance stance = switch (p.getPose()) {
            case CROUCHING -> Stance.CROUCH;
            case SWIMMING -> Stance.LIE;
            case FALL_FLYING -> Stance.GLIDE;
            case SPIN_ATTACK -> Stance.SPIN;
            case SLEEPING -> Stance.SLEEP;
            default -> Stance.STAND;
        };
        float fallen = p.getFallFlyingTicks() + 1, bed = walk.yaw(), bedX = 0, bedZ = 0;
        Direction d = stance == Stance.SLEEP ? p.getBedOrientation() : null;
        if (d != null) {
            float off = p.getEyeHeight(Pose.STANDING) - 0.1F;
            bedX = -d.getStepX() * off;
            bedZ = -d.getStepZ() * off;
            bed = switch (d) {
                case SOUTH -> 90;
                case NORTH -> 270;
                case EAST -> 180;
                default -> 0;
            };
        }
        boolean right = p.getMainArm() == HumanoidArm.RIGHT;
        Arm main = arm(p.getMainHandItem()), off = arm(p.getOffhandItem());
        // a gun takes both hands, one in the other hand is only held
        if (off == Arm.GUN) off = Arm.ITEM;
        // on its elytra the faster it flies, the stiller its limbs
        float still = stance == Stance.GLIDE ? (float) Math.max(Math.pow(p.getKnownMovement().lengthSqr() / 0.2, 3), 1) : 1;
        return new PlayerBody.Look(stance, walk.yaw(), p.getYRot() - walk.yaw(), p.getXRot(), walk.walk(), walk.speed() / still, p.getSwimAmount(1), p.isInWater(),
                Math.min(fallen * fallen / 100, 1), bed, bedX, bedZ, sits(p), right ? main : off, right ? off : main, p.getScale());
    }

    private static Arm arm(ItemStack held) {
        return held.isEmpty() ? Arm.EMPTY : held.getItem() instanceof ItemGunBaseNT ? Arm.GUN : Arm.ITEM;
    }
}
