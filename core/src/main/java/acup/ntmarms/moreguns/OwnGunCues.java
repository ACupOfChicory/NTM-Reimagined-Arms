package acup.ntmarms.moreguns;

/** What the server does on a tick of an animation of one of the mod's own guns: the sounds, the flash, the case, the blow. */
public final class OwnGunCues {
    /** what makes the sound */
    public enum Sound { LATCH, DRY, DRUM_OUT, DRUM_IN, BOLT, BIOMASS, CLEAR, SWING }

    public enum Act { FLASH, CASE, BLOW }

    /** a sound in the holder's place, or an act; the other is null */
    public record Cue(Sound sound, float volume, float pitch, Act act) {
        private static Cue of(Sound sound, float volume, float pitch) {
            return new Cue(sound, volume, pitch, null);
        }

        private static Cue of(Act act) {
            return new Cue(null, 0F, 0F, act);
        }
    }

    private OwnGunCues() {
    }

    /** {@code animation}: NTM's name of it; null: nothing on this tick */
    public static Cue at(String gun, String animation, int tick) {
        boolean mandrake = gun.equals(GunMoves.MANDRAKE);
        switch (animation) {
            case "EQUIP":
                return tick == 6 ? Cue.of(Sound.LATCH, 1F, 1F) : null;
            case "CYCLE":
                return !mandrake ? null : tick == 0 ? Cue.of(Act.FLASH) : tick == 1 ? Cue.of(Act.CASE) : null;
            case "CYCLE_DRY":
                return tick == 0 ? Cue.of(Sound.DRY, 1F, 1F) : null;
            case "RELOAD":
                if (mandrake) return tick == GunMoves.DRUM_OUT ? Cue.of(Sound.DRUM_OUT, 1F, 0.85F) : tick == GunMoves.DRUM_IN - 4 ? Cue.of(Sound.DRUM_IN, 1F, 0.85F)
                        : tick == GunMoves.BOLT_BACK ? Cue.of(Sound.BOLT, 1F, 0.95F) : null;
                return gun.equals(GunMoves.NAUSEATOR) && tick == GunMoves.BIOMASS_IN ? Cue.of(Sound.BIOMASS, 1.5F, 0.7F) : null;
            case "JAMMED":
                return tick == 11 || tick == 18 ? Cue.of(Sound.CLEAR, 1F, 0.9F) : null;
            case "ALT_CYCLE":
                return tick == 3 ? Cue.of(Sound.SWING, 0.6F, mandrake ? 0.8F : 1.2F) : tick == (mandrake ? GunMoves.BUTT_HIT : GunMoves.STAB_HIT) ? Cue.of(Act.BLOW) : null;
            default:
                return null;
        }
    }

    /** how long the gun is busy with its blow */
    public static int blow(String gun) {
        return gun.equals(GunMoves.MANDRAKE) ? GunMoves.BUTT : GunMoves.STAB;
    }
}
