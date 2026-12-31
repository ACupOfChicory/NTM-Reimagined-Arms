package acup.ntmarms.water;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import net.minecraft.world.entity.Entity;

/**
 * The rounds that joined the client's level, held until the next tick for {@link WaterFx#joined}: 1.21.1 sends an
 * entity's movement in a packet of its own after the one that adds it, so at EntityJoinLevelEvent every round stands
 * still, and a grenade shot under water showed no gas bubble. The packets of one bundle are read before the tick.
 */
public final class JoinedRounds {
    private static final Waiting<Entity> WAITING = new Waiting<>();

    private JoinedRounds() {
    }

    public static void joined(Entity e) {
        if (e instanceof EntityBulletBaseMK4) WAITING.add(e);
    }

    /** At the start of a client tick. */
    public static void tick() {
        WAITING.pass(e -> {
            if (!e.isRemoved()) WaterFx.joined(e.level(), e);
        });
    }

    /** Leaving a world: its rounds are let go. */
    public static void leave() {
        WAITING.clear();
    }

    /** Hands out what was added, in order and once; what is added meanwhile waits for the next pass. */
    static final class Waiting<T> {
        private List<T> held = new ArrayList<>();

        void add(T t) {
            held.add(t);
        }

        void pass(Consumer<T> to) {
            if (held.isEmpty()) return;
            List<T> now = held;
            held = new ArrayList<>();
            now.forEach(to);
        }

        void clear() {
            held.clear();
        }
    }
}
