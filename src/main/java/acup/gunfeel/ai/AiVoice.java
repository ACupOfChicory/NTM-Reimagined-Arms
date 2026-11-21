package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.EntityBody;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.BotVoice;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * What AI mobs call out (AiVoiceBase, core): 26.2's callers with a ServerLevel, the lines' sounds, and the voice as
 * the game's sound (Play, core's BotVoice): SoundSource.VOICE, the player's Voice/Speech slider.
 */
public final class AiVoice {
    public static final String KEY = AiVoiceBase.KEY;
    public static final int VOICES = AiVoiceBase.VOICES;
    public static final float VOLUME = AiVoiceBase.VOLUME, RANGE = AiVoiceBase.RANGE;

    /** the stands: core's answers against the former code's (AiCheck), else null */
    static @Nullable AiN03Alike alike;

    private AiVoice() {
    }

    /** the level gone: its lines said go */
    public static void forget(ServerLevel level) {
        AiVoiceBase.forget(level);
    }

    /** its voice, the same each time for a mob (by its UUID's hash: kept over a reload) */
    public static int voice(int id) {
        return AiVoiceBase.voice(id);
    }

    /** the sound of a line in a voice */
    public static Identifier sound(int voice, AiVoiceBase.Line line) {
        return Identifier.fromNamespaceAndPath("ntmgunfeel", "ai.voice.v" + (voice + 1) + "." + line.id);
    }

    /** a mob calls out a line, if it may now (AiVoiceBase.say); whether it did */
    static boolean say(ServerLevel level, AiBot bot, AiVoiceBase.Line line, long tick) {
        if (alike == null) return AiVoiceBase.say(level, bot, line, tick);
        boolean enabled = AiVoiceBase.enabled();
        long saidAt = bot.saidAt;
        boolean answer = AiVoiceBase.say(level, bot, line, tick, enabled);
        alike.say(level, bot, line, tick, enabled, saidAt, answer);
        return answer;
    }

    /** the line as the game's sound where the mob's eyes are (BotVoice) */
    public static final class Play implements BotVoice {
        @Override
        public void play(Object level, Body by, int voice, AiVoiceBase.Line line, float range, float volume, float pitch) {
            Entity m = EntityBody.entity(by);
            Holder<SoundEvent> s = Holder.direct(SoundEvent.createFixedRangeEvent(sound(voice, line), range));
            ((ServerLevel) level).playSound(null, m.getX(), m.getEyeY(), m.getZ(), s, SoundSource.VOICE, volume, pitch);
            if (alike != null) alike.played(by, voice, line, range, volume, pitch);
        }
    }
}
