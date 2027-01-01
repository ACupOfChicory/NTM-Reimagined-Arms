package acup.ntmarms.gl54;

// What the corner HUD shows for the GL-54 (Hud draws it in its own layout, the same block as the other guns'), worked out
// from the gun's data, without drawing: the numbers, the colour of the number, LOW AMMO, the reload bar
// (how far the reload is: reloadFrac, from the game's animation and gun state).
// The number is the grenades in the gun (008), in the colour of their tip; the reserve is the grenades R would load (0021);
// reloading shows as a bar instead of the durability; at 3 or fewer the number does not go red but LOW AMMO blinks under the
// silhouette (this gun only).
public final class Gl54Hud {
    public static final int BAR_COLOR = 0xFFFFB03E, LOW_COLOR = 0xFFFF5555;
    // LOW AMMO blinks: shown for 400 ms, hidden for 400 ms
    public static final int BLINK_MS = 400;
    // the grenades the gun holds; LOW AMMO from a quarter of them on, as the other guns' red number
    public static final int CAPACITY = 12, LOW = Math.max(1, CAPACITY / 4);

    // reloading takes RELOAD_BEGIN + RELOAD_END ticks; the magazine is swapped where begin ends. An empty gun is cocked at
    // the end: RELOAD_EMPTY_POST more (Gl54Gun's receiver has these)
    public static final int RELOAD_BEGIN = 28, RELOAD_END = 12, RELOAD_EMPTY_POST = 10;
    // reloadFrac's phase: the begin (NTM's cue RELOAD while the gun is RELOADING), the end and the post (cue RELOAD_END
    // while it is DRAWING), none of a reload
    public static final int PHASE_NONE = -1, PHASE_BEGIN = 0, PHASE_END = 1;

    private Gl54Hud() {
    }

    // the phase of NTM's last animation cue and the gun's state: the cue RELOAD while RELOADING, RELOAD_END while DRAWING
    public static int phase(boolean reloadCue, boolean reloading, boolean endCue, boolean drawing) {
        return reloadCue && reloading ? PHASE_BEGIN : endCue && drawing ? PHASE_END : PHASE_NONE;
    }

    // how far a reload is, 0..1, from its phase and the age of the animation in ticks; -1 for none (or for one that is over)
    public static float reloadFrac(int phase, int ticks, boolean wasEmpty) {
        int total = RELOAD_BEGIN + RELOAD_END + (wasEmpty ? RELOAD_EMPTY_POST : 0);
        float t;
        if (phase == PHASE_BEGIN) t = ticks;
        else if (phase == PHASE_END) t = RELOAD_BEGIN + ticks;
        else return -1F;
        return Math.min(Math.max(t / total, 0F), 1F) >= 1F ? -1F : Math.max(t / total, 0F);
    }

    // everything the HUD draws that depends on the gun: big = "009", small = "0021", number colour, whether the number is
    // dimmed (a reload is on), the bar's fill (< 0 for the durability bar), LOW AMMO
    public record Model(String big, String small, int color, boolean dim, float bar, boolean lowAmmo) {
    }

    // count grenades of that kind in the gun, reserve of those R would load (NtmGunHud.INFINITE_ROUNDS: no end)
    public static Model model(int count, String kind, int reserve, float reloadFrac) {
        boolean reloading = reloadFrac >= 0F;
        String big = String.format("%03d", Math.min(count, 999));
        String small = reserve == acup.ntmarms.host.NtmGunHud.INFINITE_ROUNDS ? acup.ntmarms.HudBase.INFINITE : String.format("%04d", Math.min(Math.max(reserve, 0), 9999));
        // white with nothing to fire
        return new Model(big, small, count > 0 ? GrenadeKind.argbOf(kind) : 0xFFFFFFFF, reloading, reloadFrac, !reloading && count <= LOW);
    }

    // no crosshair while the ammo menu is open: the menu stands round it and, in a low window, its caption right under it.
    // By the gun in the hand now, not the one the menu was opened with: another gun taken has its crosshair at once
    public static boolean hidesCrosshair(boolean menuOpen, boolean inHand) {
        return menuOpen && inHand;
    }

    // is the blinking LOW AMMO in its shown half at that time
    public static boolean blinkOn(long millis) {
        return Math.floorDiv(millis, BLINK_MS) % 2 == 0;
    }
}
