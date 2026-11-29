package acup.gunfeel.ai.client.old;

import static acup.gunfeel.ai.client.old.BotAnimator.*;
import acup.gunfeel.ai.AiPose;
import acup.gunfeel.ai.client.BotAnimatorBase.Seen;
import net.minecraft.util.Mth;

/** Drives the unchanged animator with entity reads already captured; private state stays in the original class. */
public final class OldFrame {
    private OldFrame() {
    }

    private static final java.util.Map<String, java.lang.reflect.Field> FIELDS = new java.util.HashMap<>();

    private static java.lang.reflect.Field field(String name) throws ReflectiveOperationException {
        java.lang.reflect.Field f = FIELDS.get(name);
        if (f == null) {
            f = BotAnimator.class.getDeclaredField(name);
            f.setAccessible(true);
            FIELDS.put(name, f);
        }
        return f;
    }

    private static Object field(BotAnimator a, String name) throws ReflectiveOperationException {
        return field(name).get(a);
    }

    private static void field(BotAnimator a, String name, Object value) throws ReflectiveOperationException {
        field(name).set(a, value);
    }

    public static Frame frame(BotAnimator a, Seen e, AiPose pose, long gameTime, float partial, boolean crouching)
            throws ReflectiveOperationException {
        float[] arms = (float[]) field(a, "arms");
        float alert = (float) field(a, "alert");
        float lastHealth = (float) field(a, "lastHealth");
        double motionX = (double) field(a, "motionX");
        double motionZ = (double) field(a, "motionZ");
        float[] kickNow = (float[]) field(a, "kickNow");
            double now = gameTime + (double) partial;
            // the turn and the feet go by the mob's own ticks on this client: the world's time steps back when the
            // server, behind, sends its own (and their springs would stand still till it came back)
            double own = e.tickCount + (double) partial;
            // in a fight or on the move the yaws the server sent last (the body's, the head's), each drawn going there
            // over the time between two (BotAnimator.Sent): the mob AI turns the body and the head with the aim
            // (AiGunner.face; on the run the head alone), a mob on the move faces its way and looks with its head;
            // else the game's own body and head as drawn (a calm mob looking round: its body follows its head later)
            boolean fight = pose.alert() == AiPose.FIGHT, moving = a.speed > BotPoser.MOVE_FROM;
            float sent = a.sent.at(e.yRot, own), head = a.sentHead.at(e.headSent, own);
            a.turn(fight || moving ? sent : Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot),
                    fight || moving ? head : Mth.rotLerp(partial, e.yHeadRotO, e.yHeadRot), Math.max(alert, arms[AiPose.AIM]), own);
            a.move(e.x - e.xo, e.z - e.zo, a.bodyYaw, now, BotGaitOverride.of(e.id), e.tickCount);
            // the push a hit gives it comes as its motion before it shows as steps
            a.push = (float) Math.sqrt(e.deltaX * e.deltaX + e.deltaZ * e.deltaZ);
            a.fly(!e.onGround && !e.inWater && !e.inLava && !e.passenger && !e.climbing && !e.fallFlying,
                    e.y - e.yo, gameTime + (double) partial);
            Frame f = a.step(pose, gameTime, partial, e.hurtTime, e.deathTime > 0, e.tickCount + partial, e.id,
                    crouching);
            float death = e.deathTime > 0 ? (e.deathTime - 1 + partial) / 20F : -1F;
            // the feet stand where they were put: standing upright and alive, not crouched, not in the air or a dash,
            // and still (or a start or a stop holding them)
            float body = (1F - a.air) * (1F - f.dashed()), low = smooth(f.crouch());
            if (e.deathTime > 0 || e.swimAmount > 0F || e.passenger) body = 0F;
            float upright = (1F - low) * body;
            // a move from recordings (BotMoves: a turn on the spot played by its own turn, a start or a stop by its
            // way; a down or an up by the crouch, then its way) on its feet fully: the feet's lock keeps the feet it has
            // down
            Seen at = e;
            a.moves(body >= 1F - 1e-4F, low, a.still() >= 1F - 1e-4F, own, fight || moving ? sent : Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot),
                    at.positionX, at.positionZ);
            float stand = upright * Math.max(a.still(), a.pathFeet);
            a.feet(at.positionX, at.positionZ, stand, own);
            // a hit's push to the trunk (BotImpulse): as the health it took shows (twice its share of all, as a
            // flinch's), the way the push it got goes: the motion the game sent with it less the motion it had (its own
            // run), from the front with none (the way it faces is mostly the foe's)
            float health = e.health;
            Seen motion = e;
            if (health < lastHealth && e.hurtTime > 0 && e.deathTime <= 0) {
                double px = motion.deltaX - motionX, pz = motion.deltaZ - motionZ;
                if (px * px + pz * pz < PUSHED * PUSHED) px = pz = 0.0;
                float[] way = toModel(px, pz, a.bodyYaw);
                a.impulse.hit(way[0], 0F, way[1], Float.NaN, Float.NaN, Float.NaN, 2F * (lastHealth - health) / e.maxHealth,
                        (float) (own / 20.0));
            }
            lastHealth = health;
            motionX = motion.deltaX;
            motionZ = motion.deltaZ;
            // a new array only while a push or a lean shows: the frame keeps it. The lean not in a dash (its clip) nor in
            // the air
            boolean pushed = a.impulse.sample((float) (own / 20.0), kickNow);
            float leans = (1F - smooth(f.dashed())) * (1F - smooth(a.air));
            float[] kick = null;
            if (pushed || leans > 0F && (a.tiltX != 0F || a.tiltZ != 0F)) {
                kick = pushed ? kickNow.clone() : new float[6];
                kick[0] += a.tiltX * leans;
                kick[2] += a.tiltZ * leans;
            }
            field(a, "lastHealth", lastHealth);
            field(a, "motionX", motionX);
            field(a, "motionZ", motionZ);
            return new Frame(f.crouch(), f.lean(), f.arms(), f.act(), f.fading(), f.hits(), f.idleSec(), f.entity(),
                    a.speed, a.heading, death, a.walk, a.walkPos, f.alert(), a.air, f.dashed(), Mth.wrapDegrees(a.bodyYaw),
                    Mth.wrapDegrees(a.headYaw), a.feetOut.snapshot(), a.gait, kick, a.moving());
    }
}
