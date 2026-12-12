package acup.gunfeel.ai.client;

import acup.gunfeel.Config;
import acup.gunfeel.GunSound;
import acup.gunfeel.ai.AiVoiceBase;
import acup.gunfeel.ai.AiVoicePacket;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.util.ResourceLocation;

/**
 * AI mobs' call-outs (AiVoicePacket) played as this player wants them: none (aiVoice false), or quieter
 * (aiVoiceVolume). A GunSound: it fades over the voice's range whatever its volume (MixinSoundManager), so the
 * setting can make it quieter without making it shorter; the creatures' slider, as GunSound gives the voices.
 */
public final class AiVoiceClient {
    private AiVoiceClient() {}

    private static final AiVoiceBase.Line[] LINES = AiVoiceBase.Line.values();

    public static void play(AiVoicePacket.Said s) {
        if (!Config.aiVoice || Config.aiVoiceVolume <= 0F || s.line() < 0 || s.line() >= LINES.length) return;
        float volume = Math.min(1F, s.volume()) * Config.aiVoiceVolume;
        ResourceLocation id = new ResourceLocation("ntmgunfeel", "ai.voice.v" + (s.voice() + 1) + "." + LINES[s.line()].id);
        GunSound.play(id, SoundCategory.MOBS, AiVoiceBase.RANGE, volume, s.pitch(), s.x(), s.y(), s.z());
    }
}
