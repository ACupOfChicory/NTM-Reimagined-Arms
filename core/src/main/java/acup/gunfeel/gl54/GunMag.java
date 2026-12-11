package acup.gunfeel.gl54;

import java.util.ArrayList;
import java.util.List;

// What the GL-54 holds, on the gun itself (a data component of its own, without the swap animation so that a shot does not
// draw the gun again): the grenades of the magazine in it, the one in the barrel, the contents the next reload takes, whether
// a magazine is physically in (a new gun has none: an empty one is not given back out of nothing) and a mark that a swap
// has just been made (the decider asks canReload once more right after it: false then, see GrenadeMagazine). Saved and sent by
// GunMagCodecs (26.2).
public record GunMag(List<String> mag, String chamber, List<String> want, boolean inserted, boolean fresh) {
    public static final GunMag NONE = new GunMag(List.of(), "", List.of(), false, false);

    public GunMag {
        mag = List.copyOf(mag);
        chamber = chamber == null ? "" : chamber;
        want = want == null ? List.of() : List.copyOf(want);
    }

    public boolean hasChamber() {
        return !chamber.isEmpty();
    }

    // the barrel's grenade counts in: 8 + 1 = 9
    public int count() {
        return mag.size() + (hasChamber() ? 1 : 0);
    }

    // the kind of the magazine in the gun by what is left in it
    public String kind() {
        return MagLogic.kind(mag);
    }

    // the key of the grenade that fires next: the barrel's, with the barrel empty the magazine's first; "" with nothing
    public String next() {
        return hasChamber() ? chamber : mag.isEmpty() ? "" : mag.get(0);
    }

    // NTM's HUD line of the gun's grenades: "8+1 / 8", the barrel's as +1
    public String hudText(int capacity) {
        return mag.size() + (hasChamber() ? "+1" : "") + " / " + capacity;
    }

    // whether the wheel's choice of these contents means another magazine than the one in the gun (a reload follows)
    public boolean swapsFor(List<String> contents) {
        return !mag.equals(contents);
    }

    public GunMag withWant(List<String> w) {
        return new GunMag(mag, chamber, w, inserted, fresh);
    }

    public GunMag withFresh(boolean f) {
        return new GunMag(mag, chamber, want, inserted, f);
    }

    // a shot: the barrel's grenade has gone, the next one is fed in from the magazine (semi-automatic)
    public GunMag afterShot() {
        List<String> rest = new ArrayList<>(mag);
        String next = rest.isEmpty() ? "" : rest.remove(0);
        return new GunMag(rest, next, want, inserted, fresh);
    }

    // a magazine put in: the barrel's grenade stays (the +1); with the barrel empty the first is fed in
    public GunMag withMagazine(List<String> rounds, List<String> newWant) {
        List<String> rest = new ArrayList<>(rounds);
        String c = chamber;
        if (c.isEmpty() && !rest.isEmpty()) c = rest.remove(0);
        return new GunMag(rest, c, newWant, true, true);
    }
}
