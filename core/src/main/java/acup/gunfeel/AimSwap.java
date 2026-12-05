package acup.gunfeel;

public final class AimSwap {
    // by button: 0 = the second key's (right), 1 = the third key's (middle)
    private final boolean[] DOWN = new boolean[2], SWAPPED = new boolean[2];

    // a button went down or up; returns NTM's second and third keys as they now stand
    public boolean[] update(int button, boolean down, java.util.function.BooleanSupplier swapFor) {
        if (down && !DOWN[button]) SWAPPED[button] = swapFor.getAsBoolean();
        DOWN[button] = down;
        return keys();
    }

    boolean[] keys() {
        return new boolean[] {DOWN[0] && !SWAPPED[0] || DOWN[1] && SWAPPED[1], DOWN[1] && !SWAPPED[1] || DOWN[0] && SWAPPED[0]};
    }

}
