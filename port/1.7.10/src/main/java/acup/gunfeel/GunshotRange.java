package acup.gunfeel;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How far a gunshot carries, blocks, by the gun's fire sound (26.2: GunshotRange). NTM plays every shot at volume 1: 16
 * blocks for a player and for an AI mob alike. A sound over volume 1 is no louder close by, only heard further (16 blocks
 * a unit), and the server sends it to the players that far, as on 26.2: the shot's volume made range / 16
 * (Receiver.getFireVolume, MixinGunshotRange) is heard that far. The server's gunshotRange times every range over 16 (0:
 * NTM's 16 for all).
 */
public final class GunshotRange extends GunshotRangeBase {
    private GunshotRange() {
    }

    private static final Map<String, Float> BY_SOUND = new ConcurrentHashMap<>();

    /** the range of this fire sound ("hbm:weapon.fire.shotgunAuto"), blocks, cached (a shot asks every time) */
    public static float ofSound(String sound) {
        return BY_SOUND.computeIfAbsent(sound, s -> of(path(s)));
    }

    /**
     * 1.7.10's name of a sound as 26.2 has it: weapon.fire.shotgunAuto is weapon.fire.shotgun_auto, and the launchers'
     * three, which have new names there (the Congo Lake's, the flare gun's, the charge thrower's).
     */
    static String path(String sound) {
        String p = sound.substring(sound.indexOf(':') + 1);
        switch (p) {
            case "weapon.glShoot", "weapon.hkShoot":
                return "weapon.fire.gl";
            case "weapon.fire.grenade":
                return "weapon.fire.gl_charge";
            default:
        }
        StringBuilder out = new StringBuilder(p.length() + 4);
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c >= 'A' && c <= 'Z') out.append('_').append((char) (c - 'A' + 'a'));
            else out.append(c);
        }
        return out.toString();
    }

    /**
     * A shot's volume for its range: NTM's volume times range / 16, the part over 16 times the server's gunshotRange.
     * A volume over 1 from NTM itself (its joke shot at 100) is left as it is; so is a sound not listed.
     */
    public static float volume(String sound, float volume, float scale) {
        float range = ofSound(sound);
        if (volume > 1F || range <= BASE) return volume;
        float r = BASE + (range - BASE) * Math.max(0F, scale);
        return volume * r / BASE;
    }

    /** the server's gunshotRange: 1 the table, 0 NTM's 16 for all */
    public static float scale() {
        return Math.max(0F, ReaimTimes.number("gunshotRange", 1F));
    }
}
