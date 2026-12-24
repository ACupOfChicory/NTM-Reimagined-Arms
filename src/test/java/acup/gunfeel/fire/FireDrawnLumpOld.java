package acup.gunfeel.fire;

/**
 * VoxelFire's lump of thick fuel as the client drew it on 26.2 (Lump, lumpEvent, lumpAdvance, lumpGlow, lumpFlames),
 * its cubes' pool, random and clock the test's: FireDrawnLumpCoreTest's reference.
 */
final class FireDrawnLumpOld {
    static FireSpawn SIM;
    static FireRng RNG;
    static float clock;
    static final float LUMP_HELD = 0.22F;
    static final float LUMP_FIRE = 40F;

    static final class Lump {
        double x, y, z;
        float vx, vy, vz;
        int face = -1;
        boolean sliding, standWallDrop;
        long on, in;
        int ramp;
        float day, born, seed, carry;
        final FireLumpsMotion.Body motion = new FireLumpsMotion.Body(), next = new FireLumpsMotion.Body();
        double phase, errorX, errorY, errorZ;
        float correcting;
        boolean nextReady;
    }

    // A state event replaces prediction; its old drawn place is kept as an offset, then eased to the new path.
    static void lumpEvent(Lump l, FireLumpsPayload.Event e, boolean fresh) {
        l.errorX = fresh ? 0 : l.x - e.x();
        l.errorY = fresh ? 0 : l.y - e.y();
        l.errorZ = fresh ? 0 : l.z - e.z();
        l.correcting = fresh ? 0 : FireLumpsMotion.CORRECT_SECONDS;
        l.motion.x = e.x(); l.motion.y = e.y(); l.motion.z = e.z();
        l.motion.vx = e.vx(); l.motion.vy = e.vy(); l.motion.vz = e.vz();
        l.motion.face = e.face();
        l.motion.sliding = e.type() == FireLumpsPayload.SLIDING;
        l.face = l.motion.face;
        l.sliding = l.motion.sliding;
        l.phase = 0;
        l.nextReady = false;
        if (fresh) { l.x = e.x(); l.y = e.y(); l.z = e.z(); }
    }

    // Fixed server ticks, with the next tick interpolated for any frame rate; collision queries are the same sweeps.
    static void lumpAdvance(Lump l, float dt, FireWalls.Clip world) {
        l.phase += dt * FireLumpsMotion.TICKS;
        for (;;) {
            if (!l.nextReady) {
                l.next.set(l.motion);
                if (l.next.face < 0 || l.next.sliding) FireLumpsMotion.step(l.next, FireWalls.walls(world), new FireCubes.Hit());
                l.nextReady = true;
            }
            if (l.phase < 1) break;
            l.motion.set(l.next);
            l.phase -= 1;
            l.nextReady = false;
        }
        double length = Math.sqrt(l.errorX * l.errorX + l.errorY * l.errorY + l.errorZ * l.errorZ);
        if (length > 0) {
            double share = l.correcting > 0 ? Math.min(1, dt / l.correcting) : 1;
            // A large discrepancy takes longer rather than moving the correction more than a tenth in one frame.
            share = Math.min(share, FireLumpsMotion.CORRECT_STEP / length);
            l.errorX *= 1 - share; l.errorY *= 1 - share; l.errorZ *= 1 - share;
        }
        l.correcting = Math.max(0, l.correcting - dt);
        l.x = l.motion.x + (l.next.x - l.motion.x) * l.phase + l.errorX;
        l.y = l.motion.y + (l.next.y - l.motion.y) * l.phase + l.errorY;
        l.z = l.motion.z + (l.next.z - l.motion.z) * l.phase + l.errorZ;
        l.vx = (float) (l.motion.vx * FireLumpsMotion.TICKS);
        l.vy = (float) (l.motion.vy * FireLumpsMotion.TICKS);
        l.vz = (float) (l.motion.vz * FireLumpsMotion.TICKS);
        l.face = l.motion.face;
        l.sliding = l.motion.sliding;
    }

    // a lump's colour flickering about {@code held} (yellow to orange, its own beat), as burning fuel's glow does (the
    // owner 11-19: they did not change colour as the fire round them does)
    static float lumpGlow(float seed, float held) {
        float beat = 3F + seed * 4F, phase = (seed * 7.31F) % 1F * 6.2832F;
        return held + 0.05F * net.minecraft.util.Mth.sin(clock * beat + phase);
    }

    // The shared emitter, used both in a frame and by the probe with no game world.
    static int lumpFlames(Lump l, float dt, float density) {
        return lumpFlames(l, dt, density, false);
    }

    // (lod: its flames far off bigger and fewer, FireLod; the probe's without)
    static int lumpFlames(Lump l, float dt, float density, boolean lod) {
        float size = lod ? FireLod.size(FireLod.LUMP, l.x, l.y, l.z) : 1F;
        boolean moving = l.face < 0 || l.sliding;
        boolean up = l.face == 1;
        var d = net.minecraft.core.Direction.from3DDataValue(Math.max(0, l.face));
        float nx = up ? 0 : d.getStepX(), nz = up ? 0 : d.getStepZ();
        double ly = up ? l.y + FireCubes.LIFT : l.y, floor = up ? l.y : l.y - 2;
        l.carry += (moving ? LUMP_FIRE * 0.5F : LUMP_FIRE) * dt * density / (size * size);
        int k = (int) l.carry;
        l.carry -= k;
        int emitted = 0;
        for (int i = 0; i < k; i++)
            if (SIM.spawn(l.x + nx * 0.04 + RNG.range(-0.06F, 0.06F), ly + RNG.range(0F, 0.05F), l.z + nz * 0.04 + RNG.range(-0.06F, 0.06F),
                    (moving ? -l.vx * 0.08F : nx * 0.25F) + RNG.range(-0.1F, 0.1F),
                    RNG.range(0.5F, 1.0F) + (moving ? Math.min(0.4F, -l.vy * 0.04F) : 0F),
                    (moving ? -l.vz * 0.08F : nz * 0.25F) + RNG.range(-0.1F, 0.1F),
                    moving ? RNG.range(0.2F, 0.4F) : RNG.range(0.35F, 0.8F), floor, l.ramp,
                    RNG.next() * 100F, 1F, l.day)) {
                emitted++;
                SIM.sized(true, size);
            }
        return emitted;
    }
}
