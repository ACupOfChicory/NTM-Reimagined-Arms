package acup.gunfeel;

import acup.gunfeel.compat.Feature;

/** Server -> client: this bullet stopped in a creature there, {@code age} ticks after it was fired (26.2: BulletStopPayload). */
public record BulletStopPayload(int shot, double age, double x, double y, double z) {
    public static final Net.Kind<BulletStopPayload> KIND = Net.toClient("bullet_stop", (p, b) -> {
        b.writeVarIntToBuffer(p.shot);
        b.writeDouble(p.age);
        b.writeDouble(p.x);
        b.writeDouble(p.y);
        b.writeDouble(p.z);
    }, b -> new BulletStopPayload(b.readVarIntFromBuffer(), b.readDouble(), b.readDouble(), b.readDouble(), b.readDouble()), p -> {
        if (Feature.TRACERS.on()) Tracers.stop(p);
    });
}
