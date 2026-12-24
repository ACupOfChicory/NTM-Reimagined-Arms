package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * What one mob knows of its targets: only what it saw and heard itself. A target it has seen long enough is known
 * (VISIBLE) and its place follows it while it stays in sight. Out of sight it is LOST: the mob keeps the place where
 * it last saw it and waits for it there (the hold), then SEARCHes outward from that place, then forgets it. The target's
 * real place never comes in here; a target that walks on behind a wall is still where it went out of sight.
 *
 * <p>Looks come in rounds: {@link #look} starts one, {@link #seen} for each target in sight, {@link #endLook} turns the
 * known ones not seen this round into lost ones. Plain data, no Minecraft: the tests drive it by hand.
 */
public final class TargetMemory {
    public enum State {
        /** in sight, not yet noticed */
        GLIMPSED,
        VISIBLE,
        LOST,
        SEARCH
    }

    public static final class Contact {
        public final int id;
        public State state = State.GLIMPSED;
        /** the parts of it the last look saw (Senses.HEAD, CHEST, LEGS; 0: none yet) */
        public int parts;
        /** where it was last seen (feet), and its motion then, blocks per tick */
        public double x, y, z, vx, vz;
        /** where it was in sight last, glimpsed or seen (x z: where it was last seen once noticed) */
        public double glimpseX, glimpseZ;
        public long seenTick = Long.MIN_VALUE;
        /** ticks in sight while being noticed, and the ticks it needed at its last look (the debug view) */
        int sightTicks, notice;
        boolean seenThisLook;
        /** where and when it went out of sight */
        public double lostX, lostY, lostZ;
        public long lostTick;
        /** when that place was put down: lostTick moves on as it is kept in mind (keep), the place is no news for it */
        long placedTick = Long.MIN_VALUE;
        /**
         * when a sound it heard itself came from where this one went out of sight (echo): it is there still, its search
         * does not run out; Long.MIN_VALUE: none. Where it was lost and the clearing made of it stay as they were.
         */
        public long heardTick = Long.MIN_VALUE;
        /**
         * kept in mind till then at least (waitKeep: its side searches for it, it waits its turn); where and when it
         * was lost stay as they were (they name the loss: the clearing made of it, the exits watched); MIN_VALUE: not so
         */
        long keptTick = Long.MIN_VALUE;
        /** no one known there now: where a foe its squad knew of fell in a building (AiBot.fought), its rooms gone through as a lost target's */
        public boolean place;
        /** known by one of its side shot down by it (shotMate): a way in it covers (AiEntry holds by it); MIN_VALUE: not so */
        public long mateDown = Long.MIN_VALUE;

        Contact(int id) {
            this.id = id;
        }

        public boolean known() {
            return state != State.GLIMPSED;
        }
    }

    public static final class Noise {
        public final double x, y, z;
        public final long tick;
        public final boolean loud, hurt;

        Noise(double x, double y, double z, long tick, boolean loud, boolean hurt) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.tick = tick;
            this.loud = loud;
            this.hurt = hurt;
        }
    }

    /** a sound from the same block within this many ticks is the same sound going on: not news */
    static final int HABITUATE = 600;
    static final int MAX_CONTACTS = 8;

    private final AiProfile profile;
    private final List<Contact> contacts = new ArrayList<>();
    private @Nullable Noise noise;
    private final long[] heardBlocks = new long[8];
    private final long[] heardTicks = new long[8];
    private int heardNext;

    public TargetMemory(AiProfile profile) {
        this.profile = profile;
        java.util.Arrays.fill(heardTicks, Long.MIN_VALUE / 2);
    }

    public List<Contact> contacts() {
        return contacts;
    }

    public @Nullable Contact contact(int id) {
        for (Contact c : contacts) if (c.id == id) return c;
        return null;
    }

    /** the noise it last heard is dealt with (looked out at, nothing there): it knows of none now */
    public void quiet() {
        noise = null;
    }

    public @Nullable Noise noise() {
        return noise;
    }

    // ------------------------------------------------------------------ sight

    public void look() {
        for (Contact c : contacts) c.seenThisLook = false;
    }

    /**
     * The target is in sight this round, at x y z (feet). notice: the ticks it must stay in sight to be noticed (by
     * distance and where in the field of view). Its motion comes from where it was seen before: the server does not
     * know a player's own. Returns its contact.
     */
    public Contact seen(int id, double x, double y, double z, long tick, int notice) {
        Contact c = contact(id);
        if (c == null) {
            if (contacts.size() >= MAX_CONTACTS) dropWeakest();
            c = new Contact(id);
            contacts.add(c);
        }
        c.seenThisLook = true;
        c.glimpseX = x;
        c.glimpseZ = z;
        c.notice = c.state == State.GLIMPSED ? notice : notice / 2;
        if (c.state == State.GLIMPSED) {
            c.sightTicks += profile.period();
            if (c.sightTicks >= notice) c.state = State.VISIBLE;
        } else if (c.state != State.VISIBLE) {
            // one it already knows is about: noticed again in half the time
            c.sightTicks += profile.period();
            if (c.sightTicks >= notice / 2) c.state = State.VISIBLE;
        }
        if (c.state == State.VISIBLE) {
            long dt = c.seenTick == Long.MIN_VALUE ? 0 : tick - c.seenTick;
            if (dt > 0 && dt <= 4L * profile.period()) {
                c.vx = (x - c.x) / dt;
                c.vz = (z - c.z) / dt;
            } else {
                c.vx = 0;
                c.vz = 0;
            }
            c.x = x;
            c.y = y;
            c.z = z;
            c.seenTick = tick;
            c.sightTicks = 0;
        }
        return c;
    }

    public void endLook(long tick) {
        for (int i = contacts.size() - 1; i >= 0; i--) {
            Contact c = contacts.get(i);
            if (c.seenThisLook) continue;
            switch (c.state) {
                case GLIMPSED -> {
                    c.sightTicks -= profile.period();
                    if (c.sightTicks <= 0) contacts.remove(i);
                }
                case VISIBLE -> {
                    c.state = State.LOST;
                    c.lostX = c.x;
                    c.lostY = c.y;
                    c.lostZ = c.z;
                    c.lostTick = c.placedTick = tick;
                    c.sightTicks = 0;
                }
                default -> c.sightTicks = Math.max(0, c.sightTicks - profile.period());
            }
        }
    }

    /** the tick of its last hurt that someone did (heard where they stand); every hurt sets it, MIN_VALUE for none */
    private long shotTick = Long.MIN_VALUE;

    public void shot(long tick) {
        shotTick = tick;
    }

    /** the tick of its last hurt that someone did, MIN_VALUE for none */
    public long shotTick() {
        return shotTick;
    }

    /** whether the hurt heard at this tick was someone's doing, heard where they stand (not a blast's place) */
    public boolean wasShot(long tick) {
        return shotTick == tick;
    }

    /**
     * Shot from out of sight with the one target it knows of out of sight too: that one shot, and is last known where
     * the shot came from (lost there now: the wait, the look out and the search start over from there). With more
     * than one out of sight, or one in sight, it cannot tell who, and nothing moves.
     */
    public void shotFrom(double x, double y, double z, long tick) {
        Contact only = null;
        for (Contact c : contacts) {
            if (!c.known()) continue;
            if (c.state == State.VISIBLE || only != null) return;
            only = c;
        }
        if (only == null) return;
        only.state = State.LOST;
        only.x = only.lostX = x;
        only.y = only.lostY = y;
        only.z = only.lostZ = z;
        only.vx = only.vz = 0;
        only.lostTick = only.placedTick = tick;
    }

    /**
     * One of its side shot down by its side's foe that it saw or heard fall (AiBots.mateDown), the shot heard from x y z
     * (the ear's error in it): that foe is known now, out of sight, lost there (the wait, the look out and the search
     * start from there: a room it is in is gone into by the drill, AiEntry). One it sees now is left as it is.
     */
    public Contact shotMate(int id, double x, double y, double z, long tick) {
        Contact c = contact(id);
        if (c == null) {
            if (contacts.size() >= MAX_CONTACTS) dropWeakest();
            c = new Contact(id);
            contacts.add(c);
        } else if (c.state == State.VISIBLE) return c;
        c.state = State.LOST;
        c.place = false;
        c.sightTicks = 0;
        c.x = c.lostX = c.glimpseX = x;
        c.y = c.lostY = y;
        c.z = c.lostZ = c.glimpseZ = z;
        c.vx = c.vz = 0;
        c.lostTick = c.placedTick = tick;
        c.mateDown = tick;
        return c;
    }

    /** a known target's state moves on with time: LOST to SEARCH to forgotten */
    public void update(long tick) {
        for (int i = contacts.size() - 1; i >= 0; i--) {
            Contact c = contacts.get(i);
            long gone = tick - c.lostTick;
            if (c.state == State.LOST && gone > profile.hold()) c.state = State.SEARCH;
            if (c.state == State.SEARCH && tick - fresh(c) > profile.hold() + profile.search()) contacts.remove(i);
        }
        if (noise != null && tick - noise.tick > profile.search()) noise = null;
    }

    /**
     * A target out of sight kept looked for, not forgotten, while its side goes after it a long way (down a shaft,
     * AiHatch): its search goes on, held in the middle of its time
     */
    public void keep(Contact c, long tick) {
        if (c.state == State.VISIBLE || c.state == State.GLIMPSED) return;
        long half = profile.hold() + profile.search() / 2;
        if (tick - c.lostTick > half) c.lostTick = tick - half;
    }

    /** the target is known to be down (seen to fall, or told so): nothing more to wait for or look for */
    public void forget(int id) {
        contacts.removeIf(c -> c.id == id);
        if (focusId == id) focusId = -1;
    }

    private void dropWeakest() {
        Contact worst = null;
        for (Contact c : contacts) {
            if (c.state == State.VISIBLE) continue;
            if (worst == null || c.lostTick < worst.lostTick) worst = c;
        }
        contacts.remove(worst != null ? worst : contacts.get(0));
    }

    // ------------------------------------------------------------------ hearing

    /**
     * A sound reached the mob, at the place it seems to come from (the caller adds the error of the ear). A sound from
     * the same block within half a minute is not news (a machine running, a door left banging). Returns whether it
     * was taken.
     */
    public boolean heard(double x, double y, double z, long tick, boolean loud, boolean hurt) {
        return heard(x, y, z, x, y, z, tick, loud, hurt);
    }

    /**
     * As {@link #heard(double, double, double, long, boolean, boolean)}, the sound made at atX, atY, atZ (its block
     * is what the mob gets used to: the ear's error must not make a machine at one place new each time) and seeming to
     * come from x, y, z.
     */
    public boolean heard(double atX, double atY, double atZ, double x, double y, double z, long tick, boolean loud, boolean hurt) {
        if (!hurt) {
            long block = ((long) Math.floor(atX) & 0x3FFFFFF) << 38 | ((long) Math.floor(atZ) & 0x3FFFFFF) << 12 | ((long) Math.floor(atY) & 0xFFF);
            for (int i = 0; i < heardBlocks.length; i++)
                if (heardBlocks[i] == block && tick - heardTicks[i] < HABITUATE) {
                    heardTicks[i] = tick;
                    return false;
                }
            heardBlocks[heardNext] = block;
            heardTicks[heardNext] = tick;
            heardNext = (heardNext + 1) % heardBlocks.length;
        }
        // a quiet sound does not drown a loud one heard just before
        if (noise != null && !loud && !hurt && noise.loud && tick - noise.tick < profile.hold()) return false;
        noise = new Noise(x, y, z, tick, loud, hurt);
        return true;
    }

    /** a sound from where a known target went out of sight keeps it so long at most once in this many ticks */
    static final int ECHO_EVERY = 100;
    /** that far from where it was lost a sound is from it, blocks at least (else the ear's error, AiBots.hear) */
    static final double ECHO_NEAR = 3;

    /** the last that tells of the contact: its going out of sight, or a sound from there since */
    static long fresh(Contact c) {
        return Math.max(c.lostTick, Math.max(c.heardTick, c.keptTick));
    }

    /**
     * A target out of sight not forgotten while it waits its turn to search for it (others of its side do): its time
     * held in the middle of its search, as keep, but where and when it was lost left as they were
     */
    public void waitKeep(Contact c, long tick) {
        if (c.state == State.VISIBLE || c.state == State.GLIMPSED) return;
        c.keptTick = Math.max(c.keptTick, tick - profile.hold() - profile.search() / 2);
    }

    /**
     * A sound the mob heard itself (AiBots.hear; not what a stand puts in), seeming to come from x y z, within near
     * blocks of where a known target went out of sight: the target is still there, it is not forgotten while it is
     * heard (hearing is knowing, as sight is). It is not seen: it stays LOST or SEARCH, where it was lost; its search
     * goes on widening as before (searchRadius: the way in may be round the far side). Hearing it once in ECHO_EVERY ticks is enough. Not what the noise does
     * (heard, after this; a sound got used to is still from there).
     */
    public void echo(double x, double y, double z, long tick, double near) {
        double r = Math.max(ECHO_NEAR, near);
        for (Contact c : contacts) {
            if (!c.known() || c.state == State.VISIBLE) continue;
            if (c.heardTick != Long.MIN_VALUE && tick - c.heardTick < ECHO_EVERY) continue;
            double dx = x - c.lostX, dz = z - c.lostZ;
            if (dx * dx + dz * dz > r * r || Math.abs(y - c.lostY) > Math.max(ECHO_NEAR, Math.min(r, 4))) continue;
            c.heardTick = tick;
            echoes++;
        }
    }

    /** the stands: sounds that kept a lost target known */
    public static int echoes;

    // ------------------------------------------------------------------ what to act on

    /** the id of the target {@link #focus} gave last (its looks see all its parts), -1 for none */
    public int focusId = -1;

    /** the target to deal with: the nearest in sight, else the one lost last; null when it knows of none */
    public @Nullable Contact focus(double fromX, double fromZ) {
        Contact f = pickFocus(fromX, fromZ);
        focusId = f == null ? -1 : f.id;
        return f;
    }

    private @Nullable Contact pickFocus(double fromX, double fromZ) {
        Contact best = null;
        double bestD = Double.MAX_VALUE;
        for (Contact c : contacts)
            if (c.state == State.VISIBLE) {
                double d = (c.x - fromX) * (c.x - fromX) + (c.z - fromZ) * (c.z - fromZ);
                if (d < bestD) {
                    bestD = d;
                    best = c;
                }
            }
        if (best != null) return best;
        for (Contact c : contacts)
            if (c.known() && (best == null || c.lostTick > best.lostTick)) best = c;
        return best;
    }

    /** how far from where it was lost a target may be by now, blocks (searchSpeed for the time past the hold; a sound
     *  from there since does not draw it in: the way to it may be round the far side) */
    public double searchRadius(Contact c, long tick) {
        double seconds = Math.max(0, tick - c.lostTick - profile.hold()) / 20.0;
        return Math.min(32, 2 + profile.searchSpeed() * seconds);
    }
}
