package acup.gunfeel.fire;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.hbm.entity.effect.EntityFireLingering;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.extprop.HbmLivingProps;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;

import acup.gunfeel.FireModelHits;
import acup.gunfeel.Vec3d;
import acup.gunfeel.compat.Feature;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * Burning fuel that sticks (the server's; 26.2's StickyFuel): a flamethrower's napalm or balefire hitting a living
 * thing sticks to it in lumps (core's StickyLumps), on the model's part it hit when the body's pose is known; they keep
 * NTM's burning of their kind going while they burn, pass to what the body strikes by hand, and lie down as NTM's
 * lingering fire where it dies. The players who see it are told of them ({@link StickyFuelPayload}). Nothing is saved.
 */
public final class StickyFuel {
    public static final int NAPALM = StickyLumps.NAPALM, BALEFIRE = StickyLumps.BALEFIRE;
    static final int[] LIFE = StickyLumps.LIFE;
    static final int KEEP = StickyLumps.KEEP;

    private static final Map<EntityLivingBase, List<StickyLumps.Lump>> STUCK = new WeakHashMap<>();

    private StickyFuel() {
    }

    public static void register() {
        Events e = new Events();
        MinecraftForge.EVENT_BUS.register(e);
        FMLCommonHandler.instance().bus().register(e);
    }

    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.ServerTickEvent e) {
            if (e.phase == TickEvent.Phase.END) StickyFuel.tick();
        }

        @SubscribeEvent
        public void hurt(LivingHurtEvent e) {
            // melee: the one who hit is what dealt the blow (no arrow, no bullet between)
            Entity a = e.source.getEntity();
            if (a instanceof EntityLivingBase attacker && e.source.getSourceOfDamage() == a && !e.entityLiving.worldObj.isRemote) melee(attacker, e.entityLiving);
        }

        @SubscribeEvent
        public void tracking(PlayerEvent.StartTracking e) {
            StickyFuel.tracking(e.target, e.entityPlayer);
        }

        @SubscribeEvent
        public void died(LivingDeathEvent e) {
            StickyFuel.died(e.entityLiving);
        }
    }

    static void died(EntityLivingBase e) {
        if (!(e.worldObj instanceof WorldServer level)) return;
        List<StickyLumps.Lump> lumps = STUCK.remove(e);
        if (lumps == null || lumps.isEmpty() || !Feature.STICKY_FUEL.on()) return;
        Vec3 at = ground(level, Vec3.createVectorHelper(e.posX, e.posY, e.posZ));
        for (int kind = NAPALM; kind <= BALEFIRE; kind++) {
            int n = 0, left = 0;
            for (StickyLumps.Lump l : lumps) if (l.kind == kind) {
                n++;
                left = Math.max(left, l.left);
            }
            if (n == 0 || left <= 0) continue;
            // a lump half a block wide, a body's worth (a zombie's five) some two and a half
            float width = Math.max(1F, Math.min(3.5F, 1F + 0.3F * n));
            linger(level, at, width, 1F, left, kind == BALEFIRE ? EntityFireLingering.TYPE_BALEFIRE : EntityFireLingering.TYPE_DIESEL);
        }
        send(e, Collections.emptyList());
    }

    /**
     * NTM's lingering fire of a bullet put for a hit on a living thing too (NTM's spawnFire only does blocks): the
     * Daybreaker's, at the body's feet. True when it is laid here (NTM's own then not).
     */
    public static boolean entityFire(EntityBulletBaseMK4 bullet, MovingObjectPosition hit, float width, float height, int duration, int type) {
        // the Daybreaker's only: NTM's lingering fuels' fires (their ricochets) are for blocks and stay so
        if (!Feature.STICKY_FUEL.on() || hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.ENTITY || hit.entityHit == null
                || !(bullet.worldObj instanceof WorldServer level) || !daybreaker(bullet.config)) return false;
        Entity t = hit.entityHit;
        linger(level, ground(level, Vec3.createVectorHelper(t.posX, t.posY, t.posZ)), width, height, duration, type);
        return true;
    }

    // the ground under a place (8 blocks down at most; on a liquid's top), else the place
    private static Vec3 ground(World level, Vec3 p) {
        MovingObjectPosition hit = level.func_147447_a(Vec3.createVectorHelper(p.xCoord, p.yCoord + 0.2, p.zCoord), Vec3.createVectorHelper(p.xCoord, p.yCoord - 8, p.zCoord),
                true, true, false);
        return hit != null && hit.typeOfHit == MovingObjectPosition.MovingObjectType.BLOCK ? hit.hitVec : p;
    }

    // a lingering fire as NTM's spawnFire puts one (a shell's: laid over burning ones as FireOver has it)
    private static void linger(WorldServer level, Vec3 at, float width, float height, int duration, int type) {
        AxisAlignedBB near = AxisAlignedBB.getBoundingBox(at.xCoord, at.yCoord, at.zCoord, at.xCoord, at.yCoord, at.zCoord)
                .expand(width / 2 + 0.5, height / 2 + 0.5, width / 2 + 0.5);
        if (!FireOver.blocking(level.getEntitiesWithinAABB(EntityFireLingering.class, near), true, at, duration, type, width).isEmpty()) return;
        EntityFireLingering fire = new EntityFireLingering(level).setArea(width, height).setDuration(duration).setType(type);
        fire.setPosition(at.xCoord, at.yCoord, at.zCoord);
        level.spawnEntityInWorld(fire);
    }

    /**
     * A flamethrower's stream bullet (diesel, gas, napalm, balefire; the Topaz's too), not the Daybreaker's shell: a
     * flame, not a projectile. It wears no block and shatters no glass.
     */
    public static boolean stream(BulletConfig c) {
        return c != null && !daybreaker(c) && (c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_FIRE || c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_BALEFIRE);
    }

    static int kind(BulletConfig c) {
        if (c == null) return -1;
        if (c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_BALEFIRE) return BALEFIRE;
        if (c.onImpact == XFactoryFlamer.LAMBDA_IGNITE_FIRE && c.onRicochet == XFactoryFlamer.LAMBDA_LINGER_NAPALM) return NAPALM;
        return -1;
    }

    /** the Daybreaker's shell */
    public static boolean daybreaker(BulletConfig c) {
        return c == XFactoryFlamer.flame_daybreaker_diesel || c == XFactoryFlamer.flame_daybreaker_gas || c == XFactoryFlamer.flame_daybreaker_napalm
                || c == XFactoryFlamer.flame_daybreaker_balefire;
    }

    static int most(Entity e) {
        return StickyLumps.most(e.width, e.height);
    }

    /** NTM's bullet hit a living thing (MixinStickyFuelHit): its napalm or balefire sticks there. */
    public static void hit(EntityBulletBaseMK4 bullet, Entity target) {
        if (!Feature.STICKY_FUEL.on() || !(target instanceof EntityLivingBase living) || !(living.worldObj instanceof WorldServer)) return;
        int kind = kind(bullet.config);
        if (kind < 0 || !takes(living, kind)) return;
        stick(living, where(bullet, living), kind);
    }

    // a living thing a lump of this kind sticks to: alive, napalm not on the fire-proof nor in water or rain
    static boolean takes(EntityLivingBase living, int kind) {
        return living.isEntityAlive() && !(living.isImmuneToFire() && kind == NAPALM) && !(kind == NAPALM && living.isWet());
    }

    public static void stick(EntityLivingBase living, Vec3 at, int kind) {
        StickyLumps.Lump n = local(living, at);
        attach(living, at, n);
        List<StickyLumps.Lump> lumps = STUCK.computeIfAbsent(living, k -> new ArrayList<>());
        boolean added = StickyLumps.stick(lumps, n, kind, living.width, living.height, most(living));
        keep(living, lumps);
        if (added) send(living, lumps);
    }

    // where on the body the bullet hit: its path through the model (the box without a pose), else the box's nearest
    // point to it
    private static Vec3 where(EntityBulletBaseMK4 bullet, EntityLivingBase living) {
        AxisAlignedBB box = living.boundingBox;
        double vx = bullet.motionX * 2, vy = bullet.motionY * 2, vz = bullet.motionZ * 2;
        Vec3 hit = FireModelHits.clip(living, Vec3.createVectorHelper(bullet.posX - vx, bullet.posY - vy, bullet.posZ - vz),
                Vec3.createVectorHelper(bullet.posX + vx, bullet.posY + vy, bullet.posZ + vz), box);
        if (hit != null) return hit;
        return Vec3.createVectorHelper(clamp(bullet.posX, box.minX, box.maxX), clamp(bullet.posY, box.minY, box.maxY), clamp(bullet.posZ, box.minZ, box.maxZ));
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // a point on the body to a lump: turned into the body's frame
    private static StickyLumps.Lump local(EntityLivingBase e, Vec3 at) {
        return StickyLumps.local(at.xCoord, at.yCoord, at.zCoord, e.posX, e.boundingBox.minY, e.posZ, e.renderYawOffset, e.width, e.height);
    }

    // the lump on the model's part nearest the point, when the body's pose is known
    private static void attach(EntityLivingBase e, Vec3 at, StickyLumps.Lump l) {
        FireBody body = FireBody.of(FireModelHits.worldBoxes(e));
        double[] r = body == null ? null : body.nearest(at.xCoord, at.yCoord, at.zCoord);
        if (r == null) return;
        l.part = body.part[(int) r[0]];
        l.nth = (int) r[1];
        l.a = (float) r[2];
        l.b = (float) r[3];
        l.c = (float) r[4];
    }

    static Vec3 world(float lx, float ly, float lz, double px, double py, double pz, float bodyYaw, float w, float h) {
        Vec3d v = StickyLumps.world(lx, ly, lz, px, py, pz, bodyYaw, w, h);
        return Vec3.createVectorHelper(v.x(), v.y(), v.z());
    }

    // NTM's burning kept going while lumps of its kind are on
    private static void keep(EntityLivingBase e, List<StickyLumps.Lump> lumps) {
        int b = StickyLumps.burning(lumps);
        boolean napalm = (b & 1) != 0, bale = (b & 2) != 0;
        HbmLivingProps props = HbmLivingProps.getData(e);
        if (napalm && props.fire < KEEP) props.fire = KEEP;
        if (bale && props.balefire < KEEP) props.balefire = KEEP;
    }

    public static void tick() {
        if (STUCK.isEmpty()) return;
        for (Iterator<Map.Entry<EntityLivingBase, List<StickyLumps.Lump>>> it = STUCK.entrySet().iterator(); it.hasNext();) {
            Map.Entry<EntityLivingBase, List<StickyLumps.Lump>> en = it.next();
            EntityLivingBase e = en.getKey();
            List<StickyLumps.Lump> lumps = en.getValue();
            if (e == null || !e.isEntityAlive()) {
                it.remove();
                continue;
            }
            boolean changed = StickyLumps.burn(lumps, e.isWet());
            if (!lumps.isEmpty()) keep(e, lumps);
            if (changed) send(e, lumps);
            if (lumps.isEmpty()) it.remove();
        }
    }

    public static void melee(EntityLivingBase attacker, EntityLivingBase target) {
        if (!Feature.STICKY_FUEL.on() || attacker == target || !target.isEntityAlive()) return;
        List<StickyLumps.Lump> from = STUCK.get(attacker);
        if (from == null || from.isEmpty()) return;
        StickyLumps.Lump best = StickyLumps.newest(from);
        if (best.kind == NAPALM && (target.isImmuneToFire() || target.isWet())) return;
        List<StickyLumps.Lump> to = STUCK.computeIfAbsent(target, k -> new ArrayList<>());
        if (to.size() >= most(target)) return;
        // on the side of it facing the attacker, at its middle
        Vec3 at = Vec3.createVectorHelper(attacker.posX, target.boundingBox.minY + target.height * 0.5, attacker.posZ);
        StickyLumps.Lump n = local(target, at);
        attach(target, at, n);
        n.kind = best.kind;
        n.left = best.left;
        from.remove(best);
        to.add(n);
        keep(target, to);
        send(attacker, from);
        send(target, to);
    }

    public static void tracking(Entity e, net.minecraft.entity.player.EntityPlayer player) {
        if (!(e instanceof EntityLivingBase living) || !(player instanceof EntityPlayerMP sp)) return;
        List<StickyLumps.Lump> lumps = STUCK.get(living);
        if (lumps != null && !lumps.isEmpty()) StickyFuelPayload.KIND.to(sp, payload(living, lumps));
    }

    private static void send(EntityLivingBase e, List<StickyLumps.Lump> lumps) {
        StickyFuelPayload.KIND.trackingAndSelf(e, payload(e, lumps));
    }

    private static StickyFuelPayload payload(EntityLivingBase e, List<StickyLumps.Lump> lumps) {
        List<String> parts = new ArrayList<>();
        byte[] b = StickyLumps.encode(lumps, StickyFuelPayload.BYTES, StickyFuelPayload.PART_NAME, parts);
        return new StickyFuelPayload(e.getEntityId(), b, parts);
    }

    public static int count(EntityLivingBase e) {
        List<StickyLumps.Lump> l = STUCK.get(e);
        return l == null ? 0 : l.size();
    }

    /** Every lump off every body (the checks, between runs). */
    public static void clear() {
        STUCK.clear();
    }
}
