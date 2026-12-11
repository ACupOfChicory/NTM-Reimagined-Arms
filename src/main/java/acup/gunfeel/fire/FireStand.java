package acup.gunfeel.fire;

/**
 * What the fire tells the particle stand (src/checks: FireStreamProbe, FireDripProbe), through the client's port of
 * checks ({@link acup.gunfeel.ClientChecks#fire()}): the game calls it only under ParticleStandHooks.ON, and the jar's
 * port hears nothing.
 */
public interface FireStand {
    /** No stand: the jar's. */
    FireStand NONE = new FireStand() {
    };

    /** A lump's drip ({@link #drip}): in flight, on a wall, on the ground. */
    int FLIGHT = 0, WALL = 1, GROUND = 2;

    /** New flame cubes of a lump this frame (VoxelFire). */
    default void drip(int state, int emitted) {
    }

    /** The stream's frame begins: its step and clock (FireStreamClient). */
    default void streamBegin(double dt, float clock) {
    }

    /** The stand takes the stream's frames now: it wants the blocks the tongues meet. */
    default boolean streamTaken() {
        return false;
    }

    /** The blocks the stream's tongues meet this frame. */
    default void streamWalls(FireCubes.Walls walls) {
    }

    /** A stream bullet seen. */
    default void streamBullet(long id) {
    }

    /** A drop of the stream this frame. */
    default void streamDrop(FireStreamDrops.Drop d) {
    }

    /** A drop of the stream ended. */
    default void streamEnded(FireStreamDrops.Drop d) {
    }

    /** A tongue born by the nozzle. */
    default void streamTongue(double x, double y, double z, float vx, float vy, float vz, float life, double floor, int ramp,
            float seed, float timeScale) {
    }

    /** The drops and tongues born this frame. */
    default void streamRates(long drops, long tongues) {
    }

    /** A bullet against the stream's line: how far along, aside and up. */
    default void streamFollow(double along, double side, double up) {
    }

    /** The stream's frame ended. */
    default void streamEnd() {
    }
}
