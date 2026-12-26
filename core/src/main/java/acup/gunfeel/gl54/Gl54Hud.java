package acup.gunfeel.gl54;

// What the corner HUD shows for the GL-54 (Hud draws it in its own layout, the same block as the other guns'), worked out
// from the gun's data, without drawing: the numbers, the colour of the number, the order dots, LOW AMMO, the reload bar
// (how far the reload is: reloadFrac, from the game's animation and gun state).
// Decided by the owner (2026-11-07, hud-live): the number is the barrel's grenade plus the magazine (009), in the colour of
// the tip of the grenade that fires next; the icon is the magazine in the gun; the reserve is the grenades of the kind R
// would load (0021); a mixed magazine has a strip of coloured dots of its order; reloading shows as a bar instead of the
// durability; at 2 or fewer the number does not go red but LOW AMMO blinks under the silhouette (this gun only).
public final class Gl54Hud {
    public static final int BAR_COLOR = 0xFFFFB03E, LOW_COLOR = 0xFFFF5555;
    // LOW AMMO blinks: shown for 400 ms, hidden for 400 ms
    public static final int BLINK_MS = 400;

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
    // dimmed (a reload is on), the bar's fill (< 0 for the durability bar), the dots' colours (empty = none), LOW AMMO
    public record Model(String big, String small, int color, boolean dim, float bar, int[] dots, boolean lowAmmo) {
    }

    public static Model model(GunMag gun, int reserve, float reloadFrac) {
        boolean reloading = reloadFrac >= 0F;
        int count = gun.count();
        String big = String.format("%03d", Math.min(count, 999));
        String small = reserve == MagLogic.INFINITE ? acup.gunfeel.HudBase.INFINITE : String.format("%04d", Math.min(Math.max(reserve, 0), 9999));
        return new Model(big, small, MagLogic.numberColor(gun), reloading, reloadFrac, dots(gun), MagLogic.low(count, reloading));
    }

    // the order of the grenades behind the barrel's, when the gun holds more than one colour (a mixed magazine, or a
    // barrel left from another kind after a change); none for a single kind
    public static int[] dots(GunMag gun) {
        boolean differs = false;
        String first = gun.hasChamber() ? gun.chamber() : gun.mag().isEmpty() ? "" : gun.mag().get(0);
        for (String r : gun.mag()) if (!r.equals(first)) differs = true;
        if (!differs) return new int[0];
        int[] out = new int[gun.mag().size()];
        for (int i = 0; i < out.length; i++) out[i] = GrenadeKind.argbOf(gun.mag().get(i));
        return out;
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
