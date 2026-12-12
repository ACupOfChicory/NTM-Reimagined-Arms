package acup.gunfeel.ai;

import acup.gunfeel.Net;

/**
 * A call-out (AiVoice) to the players near it (26.2: the game's sound event with source VOICE). 1.7.10's
 * playSoundEffect reaches 16 blocks times the volume only and clamps the loudness at 1, so the client plays it itself
 * (AiVoiceClient), at the voice's range and as loud as the player wants call-outs.
 */
public final class AiVoicePacket {
    private AiVoicePacket() {}

    /** where; the voice (0 to AiVoiceBase.VOICES - 1) and the line (AiVoiceBase.Line's ordinal); volume and pitch */
    public record Said(float x, float y, float z, byte voice, byte line, float volume, float pitch) {}

    public static final Net.Kind<Said> KIND = Net.toClient("voice", (s, out) -> {
        out.writeFloat(s.x);
        out.writeFloat(s.y);
        out.writeFloat(s.z);
        out.writeByte(s.voice);
        out.writeByte(s.line);
        out.writeFloat(s.volume);
        out.writeFloat(s.pitch);
    }, in -> new Said(in.readFloat(), in.readFloat(), in.readFloat(), in.readByte(), in.readByte(), in.readFloat(), in.readFloat()),
            s -> Client.took(s));

    // the client's classes, loaded with its first packet
    private static final class Client {
        static void took(Said s) {
            acup.gunfeel.ai.client.AiVoiceClient.play(s);
        }
    }
}
