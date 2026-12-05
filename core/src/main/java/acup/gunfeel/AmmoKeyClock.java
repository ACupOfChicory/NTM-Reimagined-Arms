package acup.gunfeel;

// The ammo key's tap and hold clock; the caller applies each decision before asking for the next one.
public final class AmmoKeyClock {
    public static final long HOLD_MS = 250;
    public static final int NOTHING = 0, OPEN = 1, CLOSE = 2, LOCK = 3;
    private boolean wasDown, held;
    private long downAt;

    public interface Menu {
        boolean isOpen();
        boolean sameGun();
        boolean screenOpen();
    }

    public int close(boolean gun, Menu menu) {
        return menu.isOpen() && (!gun || !menu.sameGun() || menu.screenOpen()) ? CLOSE : NOTHING;
    }

    public int press(boolean down, boolean gun, long now) {
        if (down && !wasDown) {
            downAt = now;
            held = false;
        }
        if (down && !held && now - downAt >= HOLD_MS) {
            held = true;
            if (gun) return OPEN;
        }
        return NOTHING;
    }

    public int release(boolean down, boolean gun, Menu menu) {
        int action = NOTHING;
        if (!down && wasDown) {
            if (menu.isOpen()) {
                action = CLOSE; // let go without a click: nothing changes
            } else if (!held && gun) {
                action = LOCK;
            }
        }
        return action;
    }

    public void finish(boolean down) {
        wasDown = down;
    }
}
