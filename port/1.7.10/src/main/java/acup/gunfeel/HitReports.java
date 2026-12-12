package acup.gunfeel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/**
 * Client: this player's own bullets, as Tracers follows them, against the models it draws; what they hit and how far
 * their path is tested, to the server once a tick (HitReportPayload, ClientHits). Only while the server's clientHits is
 * on.
 */
public final class HitReports {
    // a report of every bullet with every hit is over the bytes a client's packet may have: half of them a packet
    private static final int PACKET = HitReport.MAX_ENTRIES / 2;

    private HitReports() {
    }

    /** a shot announced to this player: is it theirs, to follow and report */
    static boolean follow(ShotPayload p) {
        if (!ours(p)) return false;
        HitReportsBase.follow(p.id());
        return true;
    }

    /** this player's shot not followed here (no tracers, NTM draws the round): the server decides its hits */
    public static void untracked(ShotPayload p) {
        if (ours(p)) HitReportsBase.untracked(p.id());
    }

    private static boolean ours(ShotPayload p) {
        EntityPlayer player = Minecraft.getMinecraft().thePlayer;
        return player != null && p.owner() == player.getEntityId() && p.id() >= 0 && ClientHits.on();
    }

    /** a mob the path met: its distance along the path, the point, the part */
    record Met(Entity entity, double distance, Vec3 point, byte zone) {
    }

    /**
     * what the path from {@code a} to {@code b} meets, nearest first: the drawn models of mobs and players; the shooter
     * too once out of the gun's guard ({@code ownerToo}); {@code first}: the path's first step, from the shooter's eyes
     */
    static List<Met> meet(World level, int owner, boolean ownerToo, boolean first, Vec3 a, Vec3 b) {
        AxisAlignedBB area = AxisAlignedBB.getBoundingBox(Math.min(a.xCoord, b.xCoord), Math.min(a.yCoord, b.yCoord), Math.min(a.zCoord, b.zCoord),
                Math.max(a.xCoord, b.xCoord), Math.max(a.yCoord, b.yCoord), Math.max(a.zCoord, b.zCoord)).expand(1, 1, 1);
        // mobs and players, whose models are the boxes, and a mob's parts; the rest the server's NTM test decides
        java.util.function.Predicate<Entity> filter = e -> e.canBeCollidedWith() && e.isEntityAlive() && (ownerToo || e.getEntityId() != owner)
                && (e instanceof EntityLivingBase || ModelPartEntities.parent(e) instanceof EntityLivingBase);
        List<Entity> near = new ArrayList<>();
        for (Object o : level.getEntitiesWithinAABBExcludingEntity(null, area)) if (filter.test((Entity) o)) near.add((Entity) o);
        List<Met> out = new ArrayList<>();
        for (Entity e : ModelHits.candidates(level, null, near, area, filter)) {
            AxisAlignedBB wide = e.boundingBox.expand(0.3, 0.3, 0.3);
            // inside from the start: only at the muzzle (later steps begin where the last one ended)
            var hit = first && ModelHits.clip(e, a, a, wide).isPresent() ? java.util.Optional.of(a) : ModelHits.clip(e, a, b, wide);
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
        HitReportsBase.hit(bullet, m.entity().getEntityId(), age, ModelHits.of(m.point()), m.zone());
    }

    /** the bullet's path is tested up to {@code age} ticks from its start (infinite: it is done) */
    static void tested(int bullet, double age) {
        HitReportsBase.tested(bullet, age);
    }

    /** once a tick: what changed, to the server; the bullets done are let go */
    static void tick() {
        List<HitReport.Entry> out = HitReportsBase.tick();
        if (out == null || Minecraft.getMinecraft().getNetHandler() == null) return;
        for (int i = 0; i < out.size(); i += PACKET)
            HitReportPayload.KIND.toServer(new HitReportPayload(out.subList(i, Math.min(out.size(), i + PACKET))));
    }

    public static void clear() {
        HitReportsBase.clear();
    }
}
