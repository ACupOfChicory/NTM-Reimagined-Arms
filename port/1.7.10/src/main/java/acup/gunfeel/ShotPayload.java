package acup.gunfeel;

/**
 * Server -> client: an NTM bullet has just been fired (26.2: ShotPayload). The client draws its own tracer and bullet
 * hole from it, so a bullet is seen even when the server removes it within its first tick. {@code e*}: where the server
 * tests the path from on the first tick (the shooter's eyes, NaN when not fired from a gun). {@code v*} and gravity are
 * per tick, as the server moves the bullet; {@code owner} the shooter's entity id or -1; {@code id} the bullet's.
 */
public record ShotPayload(int config, int owner, double x, double y, double z, float vx, float vy, float vz, float gravity, int life, float damage,
        double ex, double ey, double ez, int id) {
    public static final Net.Kind<ShotPayload> KIND = Net.toClient("shot", (p, b) -> {
        b.writeVarIntToBuffer(p.config);
        b.writeVarIntToBuffer(p.owner + 1);
        b.writeDouble(p.x);
        b.writeDouble(p.y);
        b.writeDouble(p.z);
        b.writeFloat(p.vx);
        b.writeFloat(p.vy);
        b.writeFloat(p.vz);
        b.writeFloat(p.gravity);
        b.writeVarIntToBuffer(p.life);
        b.writeFloat(p.damage);
        b.writeDouble(p.ex);
        b.writeDouble(p.ey);
        b.writeDouble(p.ez);
        b.writeVarIntToBuffer(p.id + 1);
    }, b -> new ShotPayload(b.readVarIntFromBuffer(), b.readVarIntFromBuffer() - 1, b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat(),
            b.readFloat(), b.readFloat(), b.readFloat(), b.readVarIntFromBuffer(), b.readFloat(), b.readDouble(), b.readDouble(), b.readDouble(),
            b.readVarIntFromBuffer() - 1), p -> {
                // the tracers' (hotel, K3)
                // till they are here: the server decides this player's hits, its bullets do not wait for a report
                HitReports.untracked(p);
            });
}
