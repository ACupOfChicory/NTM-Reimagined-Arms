package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;

/** a world of plain objects for the client hits' Same tests: what ClientHits and HitReports read of the game */
final class HitFakes {
    private HitFakes() {
    }

    /** Vec3's arithmetic (distanceTo as 26.2 has it) */
    record V3(double x, double y, double z) {
        double distanceTo(V3 v) {
            double dx = v.x - x, dy = v.y - y, dz = v.z - z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    static final class Level {
        final Map<Integer, Object> entities = new HashMap<>();

        Object getEntity(int id) {
            return entities.get(id);
        }
    }

    static class Ent {
        final int id;
        boolean alive = true;
        Level level;
        double minX, minY, minZ, maxX, maxY, maxZ, radius;
        double x, y, z;

        Ent(int id, Level level) {
            this.id = id;
            this.level = level;
        }

        int getId() {
            return id;
        }

        boolean isAlive() {
            return alive;
        }

        Level level() {
            return level;
        }

        V3 position() {
            return new V3(x, y, z);
        }

        /** new AABB(box).inflate(radius + 8).contains(x, y, z), as Minecraft's AABB */
        boolean within(double px, double py, double pz) {
            double d = radius + 8;
            double ax = minX - d, ay = minY - d, az = minZ - d, bx = maxX + d, by = maxY + d, bz = maxZ + d;
            return px >= ax && px < bx && py >= ay && py < by && pz >= az && pz < bz;
        }
    }

    static final class Player extends Ent {
        boolean removed;
        int latency;

        Player(int id, Level level) {
            super(id, level);
        }

        boolean isRemoved() {
            return removed;
        }
    }

    static final class Bullet {
        final int id;
        Player owner;
        boolean holder = true;
        int ticksInAir, expires, selfDamageDelay;
        Level level;
        boolean near;
        double x, y, z;
        final OldClientHits.State oldState = new OldClientHits.State();
        final ClientHitsBase.State state = new ClientHitsBase.State();

        Bullet(int id, Level level) {
            this.id = id;
            this.level = level;
        }

        int getId() {
            return id;
        }

        Level level() {
            return level;
        }

        Player getOwner() {
            return owner;
        }

        V3 position() {
            return new V3(x, y, z);
        }
    }
}
