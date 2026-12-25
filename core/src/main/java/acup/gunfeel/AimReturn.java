package acup.gunfeel;

// The aim key held on the way back to a gun, on the server. The slot and the press are two packets, and NTM loses the
// press either way round: before the slot it goes to the block still in the hand; right after it, in the same tick, the
// gun has its key marked down from before (the release went to the block) and takes no second press. So a press that no
// gun in use has taken waits for the gun the hand holds at its next tick; the key let go, it waits no more. A press a
// gun has taken is spent: from gun to gun the held key does not aim the second one, as in NTM.
public final class AimReturn {
    private boolean waits;

    // the aim key went down or up; inUse: the hand holds a gun that has been drawn already
    public void key(boolean down, boolean inUse) {
        waits = down && !inUse;
    }

    // the gun in the hand ticks, drawn by now: whether it is to aim
    public boolean take() {
        boolean aims = waits;
        waits = false;
        return aims;
    }
}
