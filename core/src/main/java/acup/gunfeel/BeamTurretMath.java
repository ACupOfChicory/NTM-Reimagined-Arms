package acup.gunfeel;

import java.util.Optional;

// NTM's beams with no beam entity: turret shots and Tesla arcs.
final class BeamTurretMath<L,T,E,V,H> {
    interface Access<L,T,E,V,H> {
        boolean maxwell(T turret);
        L level(T turret);
        V pivot(T turret);
        V middle(T turret, E target);
        V subtract(V a, V b);
        V normalize(V v);
        V scale(V v, double k);
        V add(V a, V b);
        float width(E target);
        float height(E target);
        Optional<V> met(E target, V pivot, V far);
        float reach(T turret, L level, V pivot, V at, float damage);
        boolean living(E target);
        float multiplier(E target, V at);
        boolean attack(E target, float left, float multiplier, H hurt);
        boolean hurt(H hurt, float left);
    }
    private final Access<L,T,E,V,H> a;
    BeamTurretMath(Access<L,T,E,V,H> access) { a = access; }

    // NTM's damage of a Tauon's shot is 30 to 40; whether a target is in sight is judged by the least
    static final float TAUON_LEAST = 30F;

    // the damage the turret's beam has: a Maxwell's by its upgrades (NTM's updateFiringTick)
    float damage(T turret, int red, int black) {
        return a.maxwell(turret) ? (black * 10 + red + 1) * 0.25F : TAUON_LEAST;
    }

    // the zone's multiplier of the place the last shot met on the model (1: none), for HeadDamage.attack: after the armour
    private float lastMultiplier = 1F;

    // the turret's shot at its target: the damage that gets there, or -1 when blocks stop it; then hurt
    float hit(T turret, E target, float damage) {
        L level = a.level(turret);
        if (level == null) return damage;
        V pivot = a.pivot(turret);
        V middle = a.middle(turret, target);
        V far = a.add(middle, a.scale(a.normalize(a.subtract(middle, pivot)), a.width(target) + a.height(target)));
        Optional<V> met = a.met(target, pivot, far);
        V at = met.orElse(middle);
        float left = a.reach(turret, level, pivot, at, damage);
        lastMultiplier = 1F;
        if (left < 0F) return -1F;
        if (met.isPresent() && a.living(target)) lastMultiplier = a.multiplier(target, at);
        return left;
    }

    // NTM's hurt of the shot hit worked out, its zone's multiplier after the armour
    boolean hurt(E target, float left, H hurt) {
        float multiplier = lastMultiplier;
        lastMultiplier = 1F;
        return a.living(target) ? a.attack(target, left, multiplier, hurt) : a.hurt(hurt, left);
    }

    // NTM's damage of an arc to e when count creatures are in reach (BlockEntityTesla.zap)
    static float arc(float maxHealth, int count) {
        float value = maxHealth * 0.5F;
        float clamped = value < 3.0F ? 3.0F : Math.min(value, 20.0F);
        return clamped / Math.max(1, count);
    }
}
