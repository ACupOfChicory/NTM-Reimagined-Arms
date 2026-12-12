package acup.gunfeel;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSound;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.util.ResourceLocation;

/**
 * Client: a sound with a category and a distance of its own (26.2: SimpleSoundInstance; {@link GunSounds}). The mod's
 * sounds need no such object to be heard right: one played any other way has the file's distance and the category here.
 */
public final class GunSound extends PositionedSound {
    public final SoundCategory category;
    /** blocks over which it fades to nothing at a volume of 1 or less */
    public final float distance;

    public GunSound(ResourceLocation sound, SoundCategory category, float distance, float volume, float pitch, double x, double y, double z) {
        super(sound);
        this.category = category;
        this.distance = distance;
        this.volume = volume;
        this.field_147663_c = pitch;
        this.xPosF = (float) x;
        this.yPosF = (float) y;
        this.zPosF = (float) z;
    }

    /** played at a place */
    public static void play(ResourceLocation sound, SoundCategory category, float distance, float volume, float pitch, double x, double y, double z) {
        Minecraft.getMinecraft().getSoundHandler().playSound(new GunSound(sound, category, distance, volume, pitch, x, y, z));
    }

    /** the same everywhere, by the master slider alone (26.2: SimpleSoundInstance.forUI) */
    public static void ui(ResourceLocation sound, float pitch, float volume) {
        GunSound s = new GunSound(sound, SoundCategory.MASTER, GunSounds.DISTANCE, volume, pitch, 0, 0, 0);
        s.field_147666_i = ISound.AttenuationType.NONE;
        Minecraft.getMinecraft().getSoundHandler().playSound(s);
    }

    // 26.2's: the bullets' sounds are the players'; the bots' voices have no slider of their own here, the creatures' it is
    static SoundCategory category(String name) {
        return name.startsWith("ai.voice.") ? SoundCategory.MOBS : SoundCategory.PLAYERS;
    }

    private static boolean ours(ISound s) {
        return GunSounds.DOMAIN.equals(s.getPositionedSoundLocation().getResourceDomain());
    }

    /** the category {@code s} is heard by; {@code file}: what sounds.json gives it, the master without one (MixinSoundManager) */
    public static SoundCategory heardBy(ISound s, SoundCategory file) {
        if (s instanceof GunSound g) return g.category;
        return file == SoundCategory.MASTER && ours(s) ? category(s.getPositionedSoundLocation().getResourcePath()) : file;
    }

    /** the blocks {@code s} fades over; {@code game}: the game's own for its volume (MixinSoundManager) */
    public static float fadesOver(ISound s, float game) {
        if (s instanceof GunSound g) return GunSounds.reach(g.distance, g.getVolume());
        return ours(s) ? GunSounds.reach(GunSounds.distance(s.getPositionedSoundLocation().getResourcePath()), s.getVolume()) : game;
    }
}
