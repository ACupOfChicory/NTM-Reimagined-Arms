package acup.gunfeel.ai;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.host.Body;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/**
 * The stands' check of N03: core's AiHoldBase, AiPoseGeometryBase and AiVoiceBase against the former code (AiHoldOld,
 * AiPoseGeometryOld, AiVoiceOld), answer by answer after the working call, on the same inputs and state: a hold's
 * fields, holds, moving; the blind fire's hand by its bits; a call-out's answer, the mob's last call, the counters,
 * the lines kept, the sign and the sound it plays (played once, by core, through BotVoice). The model's lean and the
 * voices are pure: asked on drawn inputs at the start ({@link #cases}). Each difference a log line, fifty at most.
 */
final class AiN03Alike {
    enum Input { HELD, HOLDS, MOVING, MUZZLE, MODEL, VOICE, SAY }

    enum Branch {
        HELD_NEW, HELD_ON, SETTLING, MOVING, STILL, MUZZLE_RIGHT, MUZZLE_LEFT, MUZZLE_RIGHT_CROUCH, MUZZLE_LEFT_CROUCH,
        OFF, KEPT, LET_GO, URGENT, BOT_GAP, SQUAD_SECOND, SAME_LINE, CHATTER, ALLOWED, SIGN_POINT, SIGN_COME, SIGN_HALT, SIGN_NONE
    }

    /** the one counting the former code's branches now (AiCheck), else null */
    static @Nullable AiN03Alike on;

    final long[] compared = new long[Input.values().length];
    final long[] branches = new long[Branch.values().length];
    long differ;
    private int logged;
    private final Consumer<String> log;

    // what the former say would give and play, and what core played
    private static byte oldSign = -1;
    private static @Nullable Identifier oldSound;
    private static float oldRange, oldVolume, oldPitch;
    // core's plays so far, and as many as the last say saw (core plays inside its say, before this sees it)
    private int plays, playsSeen;
    private @Nullable Identifier playedSound;
    private float playedRange, playedVolume, playedPitch;

    AiN03Alike() {
        this(line -> acup.gunfeel.DebugLog.LOGGER.info(line));
    }

    AiN03Alike(Consumer<String> log) {
        this.log = log;
    }

    static boolean needsEveryInput(java.util.List<String> stages) {
        return stages.isEmpty();
    }

    static void hit(Branch b, int after) {
        AiN03Alike a = on;
        if (a != null) a.branches[b.ordinal() + after]++;
    }

    static void hit(Branch b) {
        hit(b, 0);
    }

    static void oldSign(byte sign) {
        oldSign = sign;
    }

    static void oldVoice(Identifier sound, float range, float volume, float pitch) {
        oldSound = sound;
        oldRange = range;
        oldVolume = volume;
        oldPitch = pitch;
    }

    private void compared(Input input, boolean same, String what) {
        compared[input.ordinal()]++;
        if (same) return;
        differ++;
        if (logged >= 50) return;
        logged++;
        log.accept("[hold/pose/voice alike] differ: " + input + " " + what);
    }

    private static boolean same(Vec3 a, Vec3 b) {
        return Double.doubleToRawLongBits(a.x) == Double.doubleToRawLongBits(b.x) && Double.doubleToRawLongBits(a.y) == Double.doubleToRawLongBits(b.y)
                && Double.doubleToRawLongBits(a.z) == Double.doubleToRawLongBits(b.z);
    }

    private static boolean same(float a, float b) {
        return Float.floatToRawIntBits(a) == Float.floatToRawIntBits(b);
    }

    /** the pure ones on drawn inputs, once: the blind hand, the model's lean, the voices */
    void cases() {
        java.util.Random r = new java.util.Random(20261122L);
        for (int k = 0; k < 4000; k++) {
            byte stance = (byte) (k % 3);
            float frac = k % 7 == 0 ? 0F : r.nextFloat() * 2 - 1, yaw = r.nextFloat() * 720 - 360;
            boolean left = (k & 8) != 0;
            Vec3 now = AiPoseGeometryBase.blindMuzzle(stance, frac, yaw, left, Vec3::new), old = AiPoseGeometryOld.blindMuzzle(stance, frac, yaw, left);
            compared(Input.MUZZLE, same(now, old), String.format(Locale.ROOT, "stance %d frac %s yaw %s left %b: core %s, former %s", stance,
                    Float.toHexString(frac), Float.toHexString(yaw), left, now, old));
            boolean model = same(AiPoseGeometryBase.modelRollRad(frac), AiPoseGeometryOld.modelRollRad(frac))
                    && same(AiPoseGeometryBase.modelShiftPx(frac), AiPoseGeometryOld.modelShiftPx(frac))
                    && same(AiPoseGeometryBase.modelHipY(stance), AiPoseGeometryOld.modelHipY(stance));
            compared(Input.MODEL, model, String.format(Locale.ROOT, "stance %d frac %s", stance, Float.toHexString(frac)));
            int id = r.nextInt();
            compared(Input.VOICE, AiVoiceBase.voice(id) == AiVoiceOld.voice(id), "id " + id);
        }
    }

    void held(AiBot bot, long tick, long at, long since) {
        long nowAt = bot.holdAt, nowSince = bot.holdSince;
        bot.holdAt = at;
        bot.holdSince = since;
        AiHoldOld.held(bot, tick);
        compared(Input.HELD, bot.holdAt == nowAt && bot.holdSince == nowSince,
                String.format(Locale.ROOT, "tick %d at %d since %d: core %d %d, former %d %d", tick, at, since, nowAt, nowSince, bot.holdAt, bot.holdSince));
        bot.holdAt = nowAt;
        bot.holdSince = nowSince;
    }

    void holds(AiBot bot, long tick, boolean answer) {
        boolean old = AiHoldOld.holds(bot, tick);
        compared(Input.HOLDS, answer == old, String.format(Locale.ROOT, "tick %d at %d: core %b, former %b", tick, bot.holdAt, answer, old));
    }

    void moving(AiBot bot, long tick, boolean answer) {
        boolean old = AiHoldOld.moving(bot);
        compared(Input.MOVING, answer == old, String.format(Locale.ROOT, "mob %d tick %d motion %s: core %b, former %b", bot.mob.getId(), tick,
                bot.mob.getDeltaMovement(), answer, old));
    }

    void blindMuzzle(byte stance, float frac, float yBodyRot, boolean leftHanded, Vec3 answer) {
        Vec3 old = AiPoseGeometryOld.blindMuzzle(stance, frac, yBodyRot, leftHanded);
        compared(Input.MUZZLE, same(answer, old), String.format(Locale.ROOT, "stance %d frac %s yaw %s left %b: core %s, former %s", stance,
                Float.toHexString(frac), Float.toHexString(yBodyRot), leftHanded, answer, old));
    }

    /** core played a line (BotVoice), in the working say */
    void played(Body by, int voice, AiVoiceBase.Line line, float range, float volume, float pitch) {
        plays++;
        playedSound = AiVoice.sound(voice, line);
        playedRange = range;
        playedVolume = volume;
        playedPitch = pitch;
    }

    void say(ServerLevel level, AiBot bot, AiVoiceBase.Line line, long tick, boolean enabled, long saidAt, boolean answer) {
        int played = plays - playsSeen;
        playsSeen = plays;
        long nowSaidAt = bot.saidAt;
        byte gesture = bot.gesture;
        long gestureAt = bot.gestureAt;
        short gestureTicks = bot.gestureTicks;
        int oldKept = AiVoiceOld.kept, oldSaid = AiVoiceOld.total(), oldHeard = AiVoiceOld.heard.size();
        oldSign = -1;
        oldSound = null;
        AiVoiceOld.counting = AiVoiceBase.counting;
        bot.saidAt = saidAt;
        // core's played sound comes before this; the former's would come now (its line marked alike)
        boolean old = AiVoiceOld.say(level, bot, AiVoiceOld.Line.values()[line.ordinal()], tick, enabled);
        ArrayDeque<?> nowQueue = AiVoiceBase.SAID.get(level), oldQueue = AiVoiceOld.SAID.get(level);
        boolean same = answer == old && bot.saidAt == nowSaidAt
                && AiVoiceOld.kept - oldKept == (enabled && !answer ? 1 : 0) && AiVoiceOld.total() - oldSaid == (answer ? 1 : 0)
                && AiVoiceOld.heard.size() - oldHeard == (answer && AiVoiceBase.counting ? 1 : 0)
                && (nowQueue == null ? 0 : nowQueue.size()) == (oldQueue == null ? 0 : oldQueue.size())
                && played == (answer ? 1 : 0);
        if (answer) {
            same &= oldSound != null && oldSound.equals(playedSound) && same(oldRange, playedRange) && same(oldVolume, playedVolume)
                    && same(oldPitch, playedPitch);
            branches[(oldSign == AiPose.SIGNAL_POINT ? Branch.SIGN_POINT : oldSign == AiPose.SIGNAL_COME ? Branch.SIGN_COME
                    : oldSign == AiPose.SIGNAL_HALT ? Branch.SIGN_HALT : Branch.SIGN_NONE).ordinal()]++;
            // the sign core gave: as the former would, when the server lets them sign
            if (oldSign != AiPose.NONE && AiBotBase.gestures())
                same &= gesture == oldSign && gestureAt == tick && gestureTicks == AiVoiceOld.SIGN_TICKS;
        }
        compared(Input.SAY, same, String.format(Locale.ROOT, "mob %d %s tick %d enabled %b said at %d: core %b (said at %d, plays %d, %s %s), former %b (said at %d, %s %s, sign %d)",
                bot.mob.getId(), line, tick, enabled, saidAt, answer, nowSaidAt, played, playedSound, Float.toHexString(playedPitch), old,
                bot.saidAt, oldSound, Float.toHexString(oldPitch), oldSign));
        bot.saidAt = nowSaidAt;
    }

    boolean agrees() {
        long n = 0;
        for (long c : compared) n += c;
        return differ == 0 && n > 0;
    }

    boolean complete() {
        for (long c : compared) if (c == 0) return false;
        for (long c : branches) if (c == 0) return false;
        return true;
    }

    String info() {
        StringBuilder b = new StringBuilder();
        for (Input i : Input.values()) b.append(i.name().toLowerCase(Locale.ROOT)).append(' ').append(compared[i.ordinal()]).append(", ");
        b.append(differ).append(" differ; branches");
        for (Branch r : Branch.values()) b.append(' ').append(r.name().toLowerCase(Locale.ROOT)).append(' ').append(branches[r.ordinal()]);
        return b.toString();
    }
}
