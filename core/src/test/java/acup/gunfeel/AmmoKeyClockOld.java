package acup.gunfeel;

// HEAD's tick body; only game operations are supplied by the test menu.
final class AmmoKeyClockOld {
    private static final long HOLD_MS = 250;
    private boolean wasDown, held;
    private long downAt;

    void tick(boolean down, boolean gun, long now, AmmoKeyClockTest.Menu menu) {
        if (menu.isOpen() && (!gun || !menu.sameGun() || menu.screenOpen())) menu.close();

        if (down && !wasDown) {
            downAt = now;
            held = false;
        }
        if (down && !held && now - downAt >= HOLD_MS) {
            held = true;
            if (gun) menu.open();
        }
        if (!down && wasDown) {
            if (menu.isOpen()) {
                menu.close(); // let go without a click: nothing changes
            } else if (!held && gun) {
                menu.lock();
            }
        }
        wasDown = down;
    }
}
