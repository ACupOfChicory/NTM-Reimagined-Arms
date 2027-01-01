package acup.ntmarms.gl54;

// What the corner HUD shows for the GL-54 (Hud draws it in its own layout, the same block as the other guns'), worked out
// from the gun's data, without drawing: the numbers and the colour of the number.
// The number is the grenades in the gun (008), in the colour of their tip, faint while it is reloaded; the reserve is the
// grenades R would load (0021).
public final class Gl54Hud {
    // the grenades the gun holds
    public static final int CAPACITY = 12;

    // reloading takes RELOAD_BEGIN + RELOAD_END ticks; the magazine is swapped where begin ends. An empty gun is cocked at
    // the end: RELOAD_EMPTY_POST more (Gl54Gun's receiver has these)
    public static final int RELOAD_BEGIN = 28, RELOAD_END = 12, RELOAD_EMPTY_POST = 10;

    private Gl54Hud() {
    }

    // whether a reload is on, from NTM's last animation cue, the gun's state and the animation's age in ticks: the cue RELOAD
    // while the gun is RELOADING is its begin, RELOAD_END while it is DRAWING the end and the post; not once it is over
    public static boolean reloading(boolean reloadCue, boolean reloading, boolean endCue, boolean drawing, int ticks, boolean wasEmpty) {
        int end = RELOAD_END + (wasEmpty ? RELOAD_EMPTY_POST : 0);
        return reloadCue && reloading ? ticks < RELOAD_BEGIN + end : endCue && drawing && ticks < end;
    }

    // everything the HUD draws that depends on the gun: big = "009", small = "0021", number colour, whether the number is
    // dimmed (a reload is on)
    public record Model(String big, String small, int color, boolean dim) {
    }

    // count grenades of that kind in the gun, reserve of those R would load (NtmGunHud.INFINITE_ROUNDS: no end)
    public static Model model(int count, String kind, int reserve, boolean reloading) {
        String big = String.format("%03d", Math.min(count, 999));
        String small = reserve == acup.ntmarms.host.NtmGunHud.INFINITE_ROUNDS ? acup.ntmarms.HudBase.INFINITE : String.format("%04d", Math.min(Math.max(reserve, 0), 9999));
        // white with nothing to fire
        return new Model(big, small, count > 0 ? GrenadeKind.argbOf(kind) : 0xFFFFFFFF, reloading);
    }

    // no crosshair while the ammo menu is open: the menu stands round it and, in a low window, its caption right under it.
    // By the gun in the hand now, not the one the menu was opened with: another gun taken has its crosshair at once
    public static boolean hidesCrosshair(boolean menuOpen, boolean inHand) {
        return menuOpen && inHand;
    }
}
