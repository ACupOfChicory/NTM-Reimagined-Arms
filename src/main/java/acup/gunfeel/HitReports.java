package acup.gunfeel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * Client: this player's own bullets, as Tracers follows them, against the models it draws; what they hit and how far
 * their path is tested, to the server once a tick (HitReportPayload, ClientHits). Only while the server's clientHits is on.
 */
public final class HitReports {
    private HitReports() {
    }

    /** a shot announced to this player: is it theirs, to follow and report */
    static boolean follow(ShotPayload p) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || p.owner() != mc.player.getId() || p.id() < 0 || !ClientHits.on()) return false;
        HitReportsBase.follow(p.id());
        return true;
    }

    /** this player's shot not followed here (no tracers, NTM draws the round): the server decides its hits */
    public static void untracked(ShotPayload p) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || p.owner() != mc.player.getId() || p.id() < 0 || !ClientHits.on()) return;
        HitReportsBase.untracked(p.id());
    }

    /** a mob the path met: its distance along the path, the point, the part */
    record Met(Entity entity, double distance, Vec3 point, byte zone) {
    }

    /**
     * what the path from {@code a} to {@code b} meets, nearest first: the drawn models of mobs and players; the shooter
     * too once out of the gun's guard ({@code ownerToo}); {@code first}: the path's first step, from the shooter's eyes
     */
    static List<Met> meet(ClientLevel level, int owner, boolean ownerToo, boolean first, Vec3 a, Vec3 b) {
        AABB area = new AABB(a, b).inflate(1.0);
        java.util.function.Predicate<Entity> filter = e -> e.isPickable() && e.isAlive() && (ownerToo || e.getId() != owner)
                && !(e instanceof net.minecraft.world.entity.projectile.Projectile);
        List<Met> out = new ArrayList<>();
        for (Entity e : ModelHits.candidates(level, null, level.getEntities((Entity) null, area, filter), area, filter)) {
            // mobs and players (their boxes are the models'); the rest the server's NTM test decides
            if (!(e.getBoundingBox() instanceof ModelAABB box)) continue;
            AABB wide = box.inflate(0.3);
            // inside from the start: only at the muzzle (later steps begin where the last one ended)
            var hit = first && wide.contains(a) ? java.util.Optional.of(a) : wide.clip(a, b);
            if (hit.isEmpty()) continue;
            Vec3 p = hit.get();
            out.add(new Met(e, p.distanceTo(a), p, zone(e, p)));
        }
        out.sort(Comparator.comparingDouble(Met::distance));
        return out;
    }

    /** the part at {@code p} as the server's HeadDamage would take it from this model */
    static byte zone(Entity e, Vec3 p) {
        return ClientHitRules.zone(ModelHits.head(e, p), () -> ModelHits.limb(e, p));
    }

    static void hit(int bullet, Met m, double age) {
        HitReportsBase.hit(bullet, m.entity().getId(), age, Vecs.of(m.point()), m.zone());
    }

    /** the bullet's path is tested up to {@code age} ticks from its start (+∞: it is done) */
    static void tested(int bullet, double age) {
        HitReportsBase.tested(bullet, age);
    }

    /** once a tick: what changed, to the server; the bullets done are let go */
    public static void tick() {
        List<HitReport.Entry> out = HitReportsBase.tick();
        if (out != null && !out.isEmpty() && Minecraft.getInstance().getConnection() != null) ClientPacketDistributor.sendToServer(new HitReportPayload(out));
    }

    public static void clear() {
        HitReportsBase.clear();
    }
}
