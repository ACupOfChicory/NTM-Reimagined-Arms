package acup.ntmarms.gl54;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.Lego;
import com.hbm.particle.casing.Casing;
import com.hbm.particle.casing.CasingShape;

import acup.ntmarms.BlockStates;
import acup.ntmarms.BulletRules;
import acup.ntmarms.BulletServer;
import acup.ntmarms.EntityBody;
import acup.ntmarms.ExplosiveDamage;
import acup.ntmarms.NtmApi;
import acup.ntmarms.host.Body;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

// The GL-54's 20 mm high-explosive grenade (design.md, 2026-11-06): a blast of 3 blocks that takes NTM's straight fall-off
// and does not break blocks, but hits the glass in its radius by the mod's glass rules. The owner's numbers are the damage by
// area to a creature near the blast: 18 in the middle, 12 at a block, 6 at two. The mod counts a bullet's explosion at 0.4 of
// the bullet's damage for the area (and 0.6 for a direct hit, ExplosiveDamage), so the bullet's damage is 45; the glass takes
// the fall-off of the whole 45, so it breaks out to 2.3 blocks (hp 10); armed after 3 blocks of flight: nearer it is a dud that hits for 4 and goes out. Leaves are no business of
// its own: the bullet rules (ntmarms-bullets.txt) fly every bullet through them. The speed is the owner's (4.7 blocks a tick), the drop Earth's.
public final class Gl54Grenade {
    // the blast's reach in blocks; NTM's ComposableExplosion size is half of it (the entity processor doubles it)
    public static final float RADIUS = Gl54Flight.RADIUS;
    // the bullet's damage; a direct armed hit does about 31
    public static final float BASE_DAMAGE = Gl54Flight.BASE_DAMAGE;
    // the mod's share of it that the blast does by area (ExplosiveDamage.BLAST)
    public static final float AREA_SHARE = Gl54Flight.AREA_SHARE;
    // flight before the fuze is armed, blocks
    public static final double ARM_DISTANCE = Gl54Flight.ARM_DISTANCE;
    public static final float DUD_DAMAGE = Gl54Flight.DUD_DAMAGE;
    // the flight's numbers are the ballistics' (Gl54Ballistics, in core: the HUD's range counts on them without the game)
    public static final float SPEED = Gl54Ballistics.SPEED;
    public static final double GRAVITY = Gl54Ballistics.GRAVITY;
    public static final int LIFE = Gl54Ballistics.TICKS;
    public static final String CASING = "gl54";
    // the case's size, in NTM's: its 40 mm one is as wide and longer; its colour where its own model (Gl54CaseModel) is not drawn
    public static final float CASE_SCALE = 2F;
    public static final int CASE_COLOR = 0x4A525E;

    // dev (Gl54Stand): told where a grenade went off or fell as a dud (where, blocks flown, went off, where it was fired from)
    public static volatile java.util.function.Consumer<Object[]> watch;

    private Gl54Grenade() {
    }

    // NTM's blast: the straight fall-off from the middle to the edge (WeaponExplosionEntityProcessor.calculateDamage) of the bullet's
    // damage: what the glass takes
    public static float damageAt(double distance) {
        return Gl54Flight.damageAt(distance);
    }

    // the damage by area to a creature at this distance from the blast: 18 in the middle, 12 at a block, 6 at two
    public static float areaDamageAt(double distance) {
        return Gl54Flight.areaDamageAt(distance);
    }

    public static boolean armed(double flown) {
        return Gl54Flight.armed(flown);
    }

    private static Casing casing;

    // one case for every kind of grenade (registered once under its name)
    private static synchronized Casing casing() {
        if (casing == null) casing = NtmApi.casing(CASING, CasingShape.STRAIGHT, CASE_SCALE, CASE_COLOR);
        return casing;
    }

    // the flight and the blast of the HE grenade put on a config; the other kinds fly as HE until stage 3 gives them their own
    public static <T extends BulletConfig> T apply(T config) {
        config.setLife(LIFE)
                .setVel(SPEED)
                .setGrav(GRAVITY)
                .setOnUpdate(Gl54Grenade::update)
                .setOnImpact(Gl54Grenade::impact)
                .setCasing(casing());
        return config;
    }

    // every tick of the flight (server): where it began, from the first tick's old position; the range fuse (Gl54Fuse)
    static void update(Entity entity) {
        Gl54Grenades.update(entity);
    }

    static void impact(BulletBaseMK4Entity bullet, HitResult hit) {
        Gl54Grenades.impact(bullet, hit);
    }

    // before NTM's impact of any bullet (MixinWaterImpact): a grenade whose range fuse or an enemy it goes past lies nearer than
    // what it hit bursts there instead, as from its update: nothing was struck. True: no impact
    public static boolean burstBefore(BulletBaseMK4Entity bullet, HitResult hit) {
        if (!(bullet.config instanceof GrenadeType)) return false;
        boolean[] burst = new boolean[1];
        ExplosiveDamage.update(b -> burst[0] = Gl54Grenades.burstBefore(b, hit), bullet);
        return burst[0];
    }

    // Each method is the game read or effect named by Gl54World; flight and ray decisions are core's.
    public static final class World implements acup.ntmarms.host.Gl54World {
        @Override public boolean clientSide(Object entity) { return ((Entity) entity).level().isClientSide(); }
        @Override public Object oldPos(Object entity) {
            Entity e = (Entity) entity;
            return new Vec3(e.xo, e.yo, e.zo);
        }
        @Override public boolean bullet(Object entity) { return entity instanceof BulletBaseMK4Entity; }
        @Override public double px(Object point) { return ((Vec3) point).x; }
        @Override public double py(Object point) { return ((Vec3) point).y; }
        @Override public double pz(Object point) { return ((Vec3) point).z; }
        @Override public double xo(Object entity) { return ((Entity) entity).xo; }
        @Override public double yo(Object entity) { return ((Entity) entity).yo; }
        @Override public double zo(Object entity) { return ((Entity) entity).zo; }
        @Override public double x(Object entity) { return ((Entity) entity).getX(); }
        @Override public double y(Object entity) { return ((Entity) entity).getY(); }
        @Override public double z(Object entity) { return ((Entity) entity).getZ(); }
        @Override public boolean removed(Object entity) { return ((Entity) entity).isRemoved(); }
        @Override public @Nullable Object hand(Object bullet) {
            return ((BulletBaseMK4Entity) bullet).getThrower() instanceof LivingEntity s ? s.getMainHandItem() : null;
        }
        @Override public @Nullable GrenadeKind kind(Object bullet) {
            return ((BulletBaseMK4Entity) bullet).config instanceof GrenadeType t ? t.grenade() : null;
        }
        @Override public List<double[]> foes(Object bullet, double x0, double y0, double z0, double x1, double y1, double z1) {
            var grenade = (BulletBaseMK4Entity) bullet;
            if (!(grenade.getThrower() instanceof LivingEntity by)) return List.of();
            return grenade.level().getEntitiesOfClass(LivingEntity.class, new AABB(x0, y0, z0, x1, y1, z1), e -> foe(by, e)).stream().map(e -> {
                AABB b = e.getBoundingBox();
                return new double[] {b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ};
            }).toList();
        }
        // an enemy of the shooter's: a player they may harm, a monster or who is after them; a mob's own are its side's
        private static boolean foe(LivingEntity by, LivingEntity e) {
            if (e == by || !e.isAlive() || e.isSpectator() || e.isInvulnerable() || e.isPassengerOfSameVehicle(by) || by.isAlliedTo(e)) return false;
            if (by instanceof Mob shooter) return shooter.getTarget() == e || acup.ntmarms.ai.AiTeams.enemy(shooter, e);
            if (e instanceof Player p) return !p.getAbilities().invulnerable && (!(by instanceof Player shooter) || shooter.canHarmPlayer(p));
            if (e instanceof OwnableEntity pet && pet.getOwner() != null && (pet.getOwner() == by || by.isAlliedTo(pet.getOwner()))) return false;
            return e instanceof Enemy || e instanceof Mob m && m.getTarget() == by;
        }
        @Override public @Nullable Object target(Object stack) { return Gl54Range.target((ItemStack) stack); }
        @Override public float range(Object stack) { return Gl54Range.get((ItemStack) stack); }
        @Override public int offset(Object stack) { return Gl54Range.offset((ItemStack) stack); }
        @Override public Object fuseHit(double x, double y, double z) {
            Vec3 at = new Vec3(x, y, z);
            return new BlockHitResult(at, Direction.UP, BlockPos.containing(at), false);
        }
        @Override public @Nullable Object serverLevel(Object entity) {
            return ((Entity) entity).level() instanceof ServerLevel level ? level : null;
        }
        @Override public void location(Object hit, double[] out) {
            Vec3 at = ((HitResult) hit).getLocation();
            out[0] = at.x;
            out[1] = at.y;
            out[2] = at.z;
        }
        @Override public boolean watching() { return watch != null; }
        @Override public void watch(Object hit, double flown, boolean armed, @Nullable Object start) {
            var watching = Gl54Grenade.watch;
            if (watching != null) watching.accept(new Object[] {((HitResult) hit).getLocation(), flown, armed, start});
        }
        @Override public boolean entityHit(Object hit) { return hit instanceof EntityHitResult; }
        @Override public void dud(Object bullet, float damage) { ((BulletBaseMK4Entity) bullet).damage = damage; }
        @Override public void discard(Object entity) { ((Entity) entity).discard(); }
        @Override public boolean gas(Object level, Object bullet, Object hit) {
            return acup.ntmarms.gas.GasGrenades.burst((ServerLevel) level, (BulletBaseMK4Entity) bullet, (HitResult) hit);
        }
        @Override public void strike(Object bullet, Object hit, float damage) {
            var b = (BulletBaseMK4Entity) bullet;
            if (hit instanceof EntityHitResult e && e.getEntity() instanceof LivingEntity struck)
                ExplosiveDamage.attack(struck, NtmApi.source(b, b.getThrower(), b.config), damage, true, true, 0, b.config.armorThresholdNegation, b.config.armorPiercingPercent);
        }
        @Override public void explode(Object bullet, Object hit, float size) {
            Lego.standardExplode((BulletBaseMK4Entity) bullet, (HitResult) hit, size);
        }
        @Override public boolean glassNamed(int state) {
            BlockState s = BlockStates.state(state);
            return s.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                    net.minecraft.resources.Identifier.fromNamespaceAndPath("c", "glass_blocks")))
                    || s.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
                            net.minecraft.resources.Identifier.fromNamespaceAndPath("c", "glass_panes")))
                    || net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains("glass");
        }
        @Override public void glassHit(Object bullet, int x, int y, int z, float damage) {
            BulletBaseMK4Entity b = (BulletBaseMK4Entity) bullet;
            BlockPos pos = new BlockPos(x, y, z);
            BulletServer.blockHit(b, b.getOwner(), damage, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        }
        @Override public void eye(Object shooter, double[] out) {
            Vec3 at = ((LivingEntity) shooter).getEyePosition();
            out[0] = at.x;
            out[1] = at.y;
            out[2] = at.z;
        }
        @Override public void look(Object shooter, double[] out) {
            Vec3 at = ((LivingEntity) shooter).getLookAngle();
            out[0] = at.x;
            out[1] = at.y;
            out[2] = at.z;
        }
        @Override public Body body(Object shooter) { return EntityBody.of((Entity) shooter); }
        @Override public boolean through(int state) { return BulletRules.through(BlockStates.state(state)); }
        @Override public List<?> pickable(Object level, Object shooter, double x0, double y0, double z0, double x1, double y1, double z1) {
            return ((Level) level).getEntities((Entity) shooter, new AABB(x0, y0, z0, x1, y1, z1), x -> x.isPickable() && x.isAlive() && !x.isSpectator());
        }
        @Override public boolean pick(Object entity, double ex, double ey, double ez, double sx, double sy, double sz, double[] out) {
            Entity e = (Entity) entity;
            var hit = e.getBoundingBox().inflate(e.getPickRadius()).clip(new Vec3(ex, ey, ez), new Vec3(sx, sy, sz));
            if (hit.isEmpty()) return false;
            Vec3 at = hit.get();
            out[0] = at.x;
            out[1] = at.y;
            out[2] = at.z;
            return true;
        }
    }
}
