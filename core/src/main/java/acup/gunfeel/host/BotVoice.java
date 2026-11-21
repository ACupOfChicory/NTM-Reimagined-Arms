package acup.gunfeel.host;

import acup.gunfeel.ai.AiVoiceBase;

/**
 * An AI mob's call-out as a sound where it stands (AiVoiceBase.say, once at its end): the version plays its line in
 * this voice, heard this far, from the mob's eyes, on the players' voice volume.
 */
public interface BotVoice {
    /** no sound: a version without call-outs */
    BotVoice SILENT = (level, by, voice, line, range, volume, pitch) -> {};

    void play(Object level, Body by, int voice, AiVoiceBase.Line line, float range, float volume, float pitch);
}
