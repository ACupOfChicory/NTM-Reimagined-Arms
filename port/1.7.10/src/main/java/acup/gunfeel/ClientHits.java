package acup.gunfeel;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.hbm.entity.projectile.EntityBulletBaseMK4;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;
import net.minecraftforge.common.util.FakePlayer;

/**
 * Server: a player's bullet hits the mobs and players its shooter's client saw it hit (26.2's ClientHits; clientHits
 * in the server's settings, on by default). The client tests its bullet's path against the models it draws and reports
 * each hit (HitReportPayload); the server takes the hit there, on that part, and no other mob on the way. Its checks
 * are against mistakes, not cheats (core's ClientHitsBase). A bullet near mobs waits for the report up to the ping and
 * five ticks; one whose report has not come by then goes by the server's poses, as every bullet does with clientHits
 * off and every bullet not a player's.
 * <p>
 * The bullet's tick calls in from MixinBulletServer (announced, hold, impact, impactEnd, tickEnd, standBlock; the
 * bullet keeps its State as a Holder), the hit's query from MixinProjectileModelQuery (decides, candidates, clip).
 */
public final class ClientHits {
    private ClientHits() {}

    /** the switch; read on both sides (the client follows the server's settings) */
    public static boolean on() {
        return ReaimTimes.flag("clientHits", true);
    }

    /** what a player's bullet has from its client, kept on the bullet (MixinBulletServer) */
    public interface Holder {
        ClientHitsBase.State gunfeel$hits();

        /** NTM's motionMult with the mod's speed */
        double gunfeel$motionMult();
    }

    /** the stand: the blocks each player's bullet stopped in or went through */
    static final java.util.Map<Integer, Set<String>> STAND_BLOCKS = new ConcurrentHashMap<>();

    /** the stand: a block this tick's path went through, kept if it lies before what the bullet hit this tick */
    public static void standPierced(EntityBulletBaseMK4 b, int x, int y, int z, Vec3 from) {
        if (b instanceof Holder && state(b).client)
            state(b).standPierced.put(x + "," + y + "," + z, from.distanceTo(Vec3.createVectorHelper(x + 0.5, y + 0.5, z + 0.5)));
    }

    public static void standBlock(EntityBulletBaseMK4 b, int x, int y, int z) {
        if (b instanceof Holder && state(b).client) STAND_BLOCKS.computeIfAbsent(b.getEntityId(), k -> ConcurrentHashMap.newKeySet()).add(x + "," + y + "," + z);
    }

    static ClientHitsBase.State state(EntityBulletBaseMK4 b) {
        return ((Holder) b).gunfeel$hits();
    }

    /** the bullet was just announced (not a collision probe's): a player's fast bullet is the client's to decide */
    public static void announced(EntityBulletBaseMK4 b) {
        if (!(b instanceof Holder) || !(b.getThrower() instanceof EntityPlayerMP p) || p instanceof FakePlayer || !on()) return;
        ClientHitsBase.State s = state(b);
        s.client = true;
        s.shooter = p;
        s.start = new Vec3d(b.posX, b.posY, b.posZ);
        double speed = Math.sqrt(b.motionX * b.motionX + b.motionY * b.motionY + b.motionZ * b.motionZ);
        s.reach = ClientHitRules.reach(speed, motionOf(b), b.config.expires);
    }

    public static void receive(EntityPlayerMP player, HitReportPayload report) {
        ClientHitsBase.receive(GAME, player, report.entries());
    }

    /** a mob, a player or a part of one (the dragon's: not in the world's list of ids) by its id */
    private static Entity entity(EntityBulletBaseMK4 b, int id) {
        Entity e = b.worldObj.getEntityByID(id);
        if (e != null) return e;
        for (Object o : b.worldObj.loadedEntityList) {
            Entity[] parts = ((Entity) o).getParts();
            if (parts != null) for (Entity part : parts) if (part.getEntityId() == id) return part;
        }
        return null;
    }

    /** at the start of the bullet's tick: true holds it there this tick, its report to come */
    public static boolean hold(EntityBulletBaseMK4 b) {
        return b instanceof Holder && ClientHitsBase.hold(GAME, b);
    }

    /** a mob near this tick's path (NTM's area and a lag's margin) */
    private static boolean near(EntityBulletBaseMK4 b) {
        double m = motionOf(b);
        AxisAlignedBB area = b.boundingBox.addCoord(b.motionX * m, b.motionY * m, b.motionZ * m).expand(4, 4, 4);
        EntityLivingBase thrower = b.getThrower();
        for (Object o : b.worldObj.getEntitiesWithinAABBExcludingEntity(b, area)) {
            Entity e = (Entity) o;
            if (e.canBeCollidedWith() && e.isEntityAlive() && e != thrower) return true;
        }
        return false;
    }

    private static double motionOf(EntityBulletBaseMK4 b) {
        return ((Holder) b).gunfeel$motionMult();
    }

    /** this tick goes by the client's hits */
    public static boolean decides(Object bullet) {
        return bullet instanceof EntityBulletBaseMK4 b && bullet instanceof Holder && state(b).decides;
    }

    /** the mobs the client hit by this tick and not taken yet, added to NTM's list (a mob a ping on from where it was seen) */
    public static List<Entity> candidates(EntityBulletBaseMK4 b, List<Entity> list) {
        return ClientHitsBase.candidates(GAME, b, list);
    }

    /** where the client saw this tick's path meet {@code target}: its reported point; none: no hit */
    public static Optional<Vec3> clip(EntityBulletBaseMK4 b, Entity target) {
        HitReport.Claim c = ClientHitsBase.claim(state(b), target.getEntityId(), b.ticksInAir);
        return c == null ? Optional.empty() : Optional.of(ModelHits.mc(c.point()));
    }

    /** the impact on {@code target} begins: the hit it is (its part), and the mob is hit */
    public static void impact(EntityBulletBaseMK4 b, Entity target) {
        if (b instanceof Holder) ClientHitsBase.impact(GAME, b, target);
    }

    /** the tick is over: an impact from outside it is not the client's */
    public static void tickEnd(EntityBulletBaseMK4 b) {
        if (b instanceof Holder) ClientHitsBase.tickEnd(GAME, b);
    }

    public static void impactEnd(EntityBulletBaseMK4 b) {
        if (b instanceof Holder) state(b).current = null;
    }

    /** the part the client saw the bullet under way hit on {@code target}, or null: the server's poses decide (HeadDamage) */
    public static ModelHeads.Hit part(Object bullet, Entity target) {
        if (!(bullet instanceof EntityBulletBaseMK4 b) || !(bullet instanceof Holder) || !ModelHits.enabled()) return null;
        return ClientHitsBase.part(state(b), target.getEntityId());
    }

    /** the game for ClientHitsBase */
    static final ClientHitsBase.Game<EntityBulletBaseMK4, Entity, EntityPlayerMP> GAME = new ClientHitsBase.Game<EntityBulletBaseMK4, Entity, EntityPlayerMP>() {
        @Override
        public EntityBulletBaseMK4 bullet(EntityPlayerMP player, int id) {
            Entity found = player.worldObj.getEntityByID(id);
            return found instanceof EntityBulletBaseMK4 b && b.getThrower() == player && b instanceof Holder ? b : null;
        }

        @Override
        public ClientHitsBase.State state(EntityBulletBaseMK4 b) {
            return ClientHits.state(b);
        }

        @Override
        public Entity entity(EntityBulletBaseMK4 b, int id) {
            return ClientHits.entity(b, id);
        }

        @Override
        public int id(Entity e) {
            return e.getEntityId();
        }

        @Override
        public int bulletId(EntityBulletBaseMK4 b) {
            return b.getEntityId();
        }

        @Override
        public boolean alive(Entity e) {
            return e.isEntityAlive();
        }

        @Override
        public boolean sameLevel(Entity e, EntityBulletBaseMK4 b) {
            return e.worldObj == b.worldObj;
        }

        @Override
        public int expires(EntityBulletBaseMK4 b) {
            return b.config.expires;
        }

        @Override
        public int selfDamageDelay(EntityBulletBaseMK4 b) {
            return b.config.selfDamageDelay;
        }

        @Override
        public int ticksInAir(EntityBulletBaseMK4 b) {
            return b.ticksInAir;
        }

        @Override
        public boolean within(Entity e, Vec3d p) {
            AxisAlignedBB box = e.boundingBox;
            if (box == null) return false;
            double r = ModelHits.radius(e) + 8;
            return p.x() >= box.minX - r && p.x() <= box.maxX + r && p.y() >= box.minY - r && p.y() <= box.maxY + r
                    && p.z() >= box.minZ - r && p.z() <= box.maxZ + r;
        }

        @Override
        public boolean shooterGone(EntityBulletBaseMK4 b, Object shooter) {
            EntityPlayerMP p = (EntityPlayerMP) shooter;
            return p.isDead || p.worldObj != b.worldObj;
        }

        @Override
        public int patience(Object shooter) {
            return ClientHitRules.patience(((EntityPlayerMP) shooter).ping);
        }

        @Override
        public boolean near(EntityBulletBaseMK4 b) {
            return ClientHits.near(b);
        }

        @Override
        public Vec3d position(EntityBulletBaseMK4 b) {
            return new Vec3d(b.posX, b.posY, b.posZ);
        }

        @Override
        public Vec3d entityPosition(Entity e) {
            return new Vec3d(e.posX, e.posY, e.posZ);
        }

        @Override
        public void standBlock(EntityBulletBaseMK4 b, Object pos) {
            // a key of standPierced: "x,y,z"
            STAND_BLOCKS.computeIfAbsent(b.getEntityId(), k -> ConcurrentHashMap.newKeySet()).add((String) pos);
        }

        @Override
        public void refusedTarget(EntityBulletBaseMK4 b, HitReport.Claim c, Entity e) {
            GunFeel.LOGGER.info("[client-hits] refused target {} on {}: {}", c, b.getEntityId(), e == null ? "none" : e + " alive " + e.isEntityAlive());
        }

        @Override
        public void timedOutLog(EntityBulletBaseMK4 b, ClientHitsBase.State s) {
            GunFeel.LOGGER.info("[client-hits] timeout bullet {} tick {} tested {} game {}", b.getEntityId(), b.ticksInAir, s.tested, b.worldObj.getTotalWorldTime());
        }
    };
}
