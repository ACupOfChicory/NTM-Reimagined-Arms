package acup.gunfeel;

import org.jspecify.annotations.Nullable;

/** The animation playing, held at its first moment. */
record AnimBeginning(GunAnimState anim) implements GunAnimState {
    @Override
    public boolean playing() {
        return anim.playing();
    }

    @Override
    public @Nullable String type() {
        return anim.type();
    }

    @Override
    public float millis() {
        return 0F;
    }

    @Override
    public long startMillis() {
        return anim.startMillis();
    }

    @Override
    public long now() {
        return anim.startMillis();
    }

    @Override
    public boolean previewing() {
        return anim.previewing();
    }

    @Override
    public boolean hasBus(String bus) {
        return anim.hasBus(bus);
    }

    @Override
    public int busTime(String bus) {
        return anim.busTime(bus);
    }

    @Override
    public double @Nullable [] busAt(String bus, int ms) {
        return anim.busAt(bus, ms);
    }

    @Override
    public double @Nullable [] busNow(String bus) {
        return anim.busAt(bus, 0);
    }
}
