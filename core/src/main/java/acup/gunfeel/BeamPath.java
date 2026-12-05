package acup.gunfeel;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

// The beam's blocks, damage and water, with game reads left behind the access interface.
final class BeamPath<L,P,V,H,C,E,B,W,X extends BeamPath.Path<L,E,V,H,W>> {
    interface Path<L,E,V,H,W> {
        V from();
        float damage();
        W water();
        List<double[]> steps();
        void setGone(H hit);
        boolean isGlass(L level, H hit);
        float damageAtHit(H hit);
        void wearBlock(L level, int id, E owner, float damage, H hit);
    }
    interface Access<L,P,V,H,C,E,B,W,X> {
        double distance(V from, V to);
        double distanceSqr(V from, V to);
        V subtract(V to, V from);
        V normalize(V v);
        V scale(V v, double k);
        V add(V a, V b);
        double length(V v);
        V location(H hit);
        P pos(H hit);
        P immutable(P pos);
        boolean miss(H hit);
        boolean block(H hit);
        H miss(V to, H hit);
        H stop(V end, H hit);
        H clip(L level, V from, V to, Consumer<H> through);
        H clip(L level, V from, V to);
        H laserClip(L level, C config, V from, V to, Consumer<H> through);
        H exit(L level, H hit, V dir);
        boolean paidOnce(H hit);
        boolean glass(L level, H hit);
        boolean laser(C config);
        boolean lasersOn();
        boolean plain(C config);
        Materials.Penetration penetration();
        float pierced(L level, H hit, H out, float damage, C config, Materials.Penetration penetration);
        void wear(L level, int id, E owner, float damage, H hit);
        int blockHit(L level, int id, E owner, float damage, H hit);
        void blockHit(B beam, E owner, float damage, H hit);
        void log(L level, int id, boolean apply, H hit, float damage, float left, int result);
        W water(L level, V from, V to);
        double k(W water, double distance);
        double gone(W water);
        X path(V from, float damage, W water);
        void path(B beam, X path);
        float damage(B beam);
        C config(B beam);
        int id(B beam);
        E owner(B beam);
        boolean impactEntities(B beam);
        boolean penetrate(B beam);
        Object area(B beam, V from, V to);
        Iterable<E> candidates(B beam, L level, Object area);
        boolean alive(E entity);
        boolean coin(E entity);
        boolean pickable(E entity);
        boolean thrower(B beam, E entity);
        V entityClip(E entity, V from, V to);
    }
    private final Access<L,P,V,H,C,E,B,W,X> a;
    BeamPath(Access<L,P,V,H,C,E,B,W,X> access) { a = access; }

    // the damage the beam has `d` blocks on its way: what it had less what the blocks before took, times what the
    // water before leaves
    float at(Path<L,E,V,H,W> path, double d) {
        float out = path.damage();
        for (double[] s : path.steps())
            if (s[0] < d) out = (float) s[1];
        return (float) (out * a.k(path.water(), d));
    }
    float at(Path<L,E,V,H,W> path, V point) { return at(path, a.distance(point, path.from())); }

    // the first block that stops the beam on its way from `from` to `to`, else a miss at `to` (NTM's level.clip in
    // performHitscan). Blocks pierced on the way are paid for at once and worn; their places are kept in the beam's Path.
    // The way ends at the first creature or coin NTM will give the beam to (its own search after this one, the same
    // boxes): what lies behind it is not worn, broken or paid for. Gone in water before anything: a stop there (NTM
    // ends the beam and looks for creatures no further), with no impact (Path.gone)
    H clip(B beam, L level, V from, V to) {
        double length = a.distance(from, to), met = met(beam, level, from, to);
        // the water up to the creature or coin that takes it: none past it counts
        W water = a.water(level, from, met < length ? a.add(from, a.scale(a.normalize(a.subtract(to, from)), met)) : to);
        X path = a.path(from, a.damage(beam), water);
        a.path(beam, path);
        double gone = a.gone(water);
        double cut = Math.min(length, Math.min(met, gone));
        V end = cut < length ? a.add(from, a.scale(a.normalize(a.subtract(to, from)), cut)) : to;
        H hit = blocks(beam, level, from, end, path);
        if (!a.miss(hit)) return hit;
        if (gone < length && gone <= met) {
            H stop = a.stop(end, hit);
            path.setGone(stop);
            return stop;
        }
        return a.miss(to, hit);
    }

    // how far the beam goes to the first creature or coin that takes it (NTM's search in performHitscan: the coin
    // always, a creature when the beam does not go through creatures), else infinity
    double met(B beam, L level, V from, V to) {
        if (!a.impactEntities(beam)) return Double.POSITIVE_INFINITY;
        // Candidate boxes are read before doesPenetrate, just as in NTM's search.
        return candidatesMet(beam, level, from, to);
    }

    private double candidatesMet(B beam, L level, V from, V to) {
        // The area is prepared before penetrate; enumerating its entities stays after it.
        Object area = a.area(beam, from, to);
        boolean through = a.penetrate(beam);
        double best = Double.POSITIVE_INFINITY;
        for (E e : a.candidates(beam, level, area)) {
            if (!a.alive(e)) continue;
            if (!a.coin(e) && (through || !a.pickable(e) || a.thrower(beam, e))) continue;
            V at = a.entityClip(e, from, to);
            if (at != null) best = Math.min(best, a.distance(from, at));
        }
        return best;
    }

    H blocks(B beam, L level, V from, V to, X path) {
        boolean laser = a.laser(a.config(beam));
        if (!a.plain(a.config(beam))) {
            // it wears and breaks the block as a bullet would, and still goes off there (an explosive bullet); a laser
            // goes on through glass first
            H hit = a.laserClip(level, a.config(beam), from, to, through(level, a.id(beam), a.owner(beam), path, laser));
            if (a.block(hit)) a.blockHit(beam, a.owner(beam), at(path, a.location(hit)), hit);
            return hit;
        }
        return walk(level, a.id(beam), a.owner(beam), from, to, a.config(beam), path, true, null, laser);
    }

    // what it wears of the blocks it flies through (bullet rules "through"), with the damage it has there; a laser
    // leaves glass alone
    Consumer<H> through(L level, int id, E owner, Path<L,E,V,H,W> path, boolean laser) {
        return hit -> {
            if (laser && path.isGlass(level, hit)) return;
            path.wearBlock(level, id, owner, path.damageAtHit(hit), hit);
        };
    }

    // a beam's way through blocks from `from` to `to` by the bullet rules, with the damage the path starts with: the
    // block that stops it, else a miss. The blocks it pierces go into the path with the damage left after each.
    // apply: blocks are worn and broken (the shot), else only looked at (who is in sight: a block that would break
    // under it stops it). own: blocks of the shooter itself (a turret's), gone through as air. laser: glass is gone
    // through as air too (BeamLasers). The damage it meets a block with is less what the water before took (BeamWater)
    H walk(L level, int id, E owner, V from, V to, C config, Path<L,E,V,H,W> path,
            boolean apply, Predicate<P> own, boolean laser) {
        Consumer<H> through = apply ? through(level, id, owner, path, laser) : hit -> {
        };
        Materials.Penetration penetration = a.penetration();
        // blocks it already pierced (a fence's post and then its rail): paid for once, as a bullet's
        java.util.Set<P> paid = new java.util.HashSet<>();
        // as if there were no water on the way (Path's steps)
        float damage = path.damage();
        V at = from;
        H last = null;
        // a bullet goes on next tick, a beam has one go: more blocks on its way than a bullet's tick
        for (int i = 0; i < STEPS; i++) {
            H hit = a.clip(level, at, to, through);
            if (a.miss(hit)) return hit;
            last = hit;
            V d = a.subtract(to, at);
            double len = a.length(d);
            if (len < 1e-6) return hit;
            V dir = a.scale(d, 1.0 / len);
            H out = a.exit(level, hit, dir);
            P pos = a.immutable(a.pos(hit));
            boolean once = a.paidOnce(hit);
            if (own != null && own.test(pos) || out != null && once && paid.contains(pos) || laser && a.glass(level, hit)) {
                V past = out != null ? a.location(out) : a.add(a.location(hit), a.scale(dir, 0.05));
                if (a.distanceSqr(past, at) >= len * len) return a.miss(to, hit);
                at = a.add(past, a.scale(dir, 1e-3));
                continue;
            }
            double t = a.distance(a.location(hit), path.from()), k = a.k(path.water(), t);
            // what it has here, the water's share on it
            float has = (float) (damage * k);
            float left = out == null ? -1F : a.pierced(level, hit, out, has, config, penetration);
            if (left >= 0F) {
                if (once) paid.add(pos);
                if (apply) a.wear(level, id, owner, has, hit);
                a.log(level, id, apply, hit, has, left, -1);
                damage = (float) (left / k);
                path.steps().add(new double[] {t, damage});
                if (a.distanceSqr(a.location(out), at) >= len * len) return a.miss(to, hit);
                at = a.add(a.location(out), a.scale(dir, 1e-3));
                continue;
            }
            if (!apply) return hit;
            // it does not pierce it: a block whose break rule lets the shot on ("pass") breaks and the beam goes on
            int got = a.blockHit(level, id, owner, has, hit);
            a.log(level, id, true, hit, has, 0F, got);
            if (got != 2) return hit;
            at = a.add(a.location(hit), a.scale(dir, 1e-3));
        }
        // more on its way: it stops where it met the last, not flies on through the rest unlooked at (a look only: what it
        // would fly through past the last is not worn); the way clear after them: a miss, through what it flies through
        if (last != null && !a.miss(a.clip(level, at, to))) return last;
        return a.clip(level, at, to, through);
    }

    // the most times a beam meets a block on its way (pierced, its shooter's own, broken and gone through; a fence's
    // post and rail are two)
    static final int STEPS = 64;

    // laser: the beam goes through glass (a Maxwell's maser, BeamLasers)
    float reach(L level, E owner, V from, V to, float damage, C round, boolean apply, Predicate<P> own, boolean laser) {
        W water = a.water(level, from, to);
        double length = a.distance(from, to), gone = a.gone(water);
        X path = a.path(from, damage, water);
        // gone in the water: the blocks up to there are still met (worn, with apply), the target is not reached
        V end = gone < length ? a.add(from, a.scale(a.normalize(a.subtract(to, from)), gone)) : to;
        H hit = walk(level, -1, owner, from, end, round, path, apply, own, laser && a.lasersOn());
        return a.miss(hit) && !(gone < length) ? at(path, to) : -1F;
    }
}
