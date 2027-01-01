package acup.ntmarms.gl54.frag;

import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.weapon.sedna.DamageSourceSedna;
import com.hbm.lib.ModDamageTypes;
//? if <26 {
/*import com.hbm.util.DamageClass;
*///?}

import acup.ntmarms.BulletServer;
import acup.ntmarms.PassableClip;
import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.gl54.GrenadeType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

// The server's side of a fragment burst: the rays, whom they hurt, the blocks they wear and the incendiary's fire are
// core's (FragBursts); here the stand's watch and the game's side of it (World, one game call a method). The client
// gets one packet (point, direction, seed, kind) and draws the tracers from it (FragFx).
public final class FragBurst {
    private FragBurst() {
    }

    // dev (the stand): told of each burst: {kind, point, nanos, creatures (LivingEntity[]), hits (int[] per creature), rays}
    public static volatile Consumer<Object[]> watch;

    public static void burst(FragSpec spec, ServerLevel level, @Nullable Entity owner, @Nullable Entity projectile, Vec3 point, Vec3 dir, long seed) {
        FragBursts.burst(spec, level, owner, projectile, point.x, point.y, point.z, dir.x, dir.y, dir.z, seed);
    }

    // does the ray (origin, unit direction) cross the box (6 numbers at `o`) within `max`: the slab test
    static boolean crosses(double ox, double oy, double oz, double dx, double dy, double dz, double[] box, int o, double max) {
        return FragBursts.crosses(ox, oy, oz, dx, dy, dz, box, o, max);
    }

    private static final Consumer<BlockHitResult> FLY = h -> {
    };

    /** FragBursts' game: each method the one call FragBurst and Frag made in its place (main 1a8289c). */
    public static final class World implements acup.ntmarms.host.FragWorld {
        @Override
        public List<?> near(Object level, double x0, double y0, double z0, double x1, double y1, double z1) {
            return ((ServerLevel) level).getEntitiesOfClass(LivingEntity.class, new AABB(x0, y0, z0, x1, y1, z1), e -> e.isAlive() && !e.isSpectator());
        }

        @Override
        public void box(Object entity, double[] out, int o) {
            AABB b = ((LivingEntity) entity).getBoundingBox();
            out[o] = b.minX;
            out[o + 1] = b.minY;
            out[o + 2] = b.minZ;
            out[o + 3] = b.maxX;
            out[o + 4] = b.maxY;
            out[o + 5] = b.maxZ;
        }

        @Override
        public Object source(Object level, @Nullable Object projectile, @Nullable Object owner) {
            //? if >=26 {
            var physical = ModDamageTypes.PHYSICAL;
            //?} else {
            /*var physical = ModDamageTypes.forClass(DamageClass.PHYSICAL);
            *///?}
            return new DamageSourceSedna(((ServerLevel) level).registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(physical),
                    (Entity) projectile, (Entity) owner);
        }

        @Override
        public int id(Object projectile) {
            return ((Entity) projectile).getId();
        }

        @Override
        public Object clip(Object level, double fx, double fy, double fz, double tx, double ty, double tz) {
            return acup.ntmarms.TurretHulls.clip((ServerLevel) level, new Vec3(fx, fy, fz), new Vec3(tx, ty, tz), (a, b) -> PassableClip.clip((ServerLevel) level, a, b, FLY));
        }

        @Override
        public boolean miss(Object hit) {
            return ((HitResult) hit).getType() == HitResult.Type.MISS;
        }

        @Override
        public void location(Object hit, double[] out) {
            Vec3 at = ((HitResult) hit).getLocation();
            out[0] = at.x;
            out[1] = at.y;
            out[2] = at.z;
        }

        @Override
        public int blockHit(Object level, int id, @Nullable Object owner, float damage, Object hit) {
            return BulletServer.blockHit((ServerLevel) level, id, (Entity) owner, damage, (BlockHitResult) hit);
        }

        @Override
        public void ignite(Object entity, float seconds) {
            ((LivingEntity) entity).igniteForSeconds(seconds);
        }

        @Override
        public void sound(Object level, double x, double y, double z) {
            ((ServerLevel) level).playSound(null, x, y, z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 1.6F, 1.5F);
        }

        @Override
        public void send(Object level, GrenadeKind kind, double x, double y, double z, double dx, double dy, double dz, long seed, boolean forward) {
            PacketDistributor.sendToPlayersNear((ServerLevel) level, null, x, y, z, 128, new FragPayload(kind, new Vec3(x, y, z), new Vec3(dx, dy, dz), seed, forward));
        }

        @Override
        public void watch(GrenadeKind kind, double x, double y, double z, long t0, List<?> near, int[] hits, int rays) {
            var watching = watch;
            if (watching != null) watching.accept(new Object[] {kind, new Vec3(x, y, z), System.nanoTime() - t0, near.toArray(new LivingEntity[0]), hits, rays});
        }

        @Override
        public void lingering(Object level, double x, double y, double z, float width, float height, int ticks) {
            FireLingeringEntity fire = new FireLingeringEntity((ServerLevel) level).setArea(width, height).setDuration(ticks).setType(0);
            fire.setPos(x, y, z);
            ((ServerLevel) level).addFreshEntity(fire);
        }

        @Override
        public boolean serverPlayer(@Nullable Object owner) {
            return owner instanceof ServerPlayer;
        }

        @Override
        public boolean mobGriefing(Object level) {
            //? if >=26 {
            return ((ServerLevel) level).getGameRules().get(GameRules.MOB_GRIEFING);
            //?} else {
            /*return ((ServerLevel) level).getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
            *///?}
        }

        @Override
        public boolean flammable(Object level, int x, int y, int z, int face) {
            BlockPos pos = new BlockPos(x, y, z);
            return ((ServerLevel) level).getBlockState(pos).isFlammable((ServerLevel) level, pos, Direction.values()[face]);
        }

        @Override
        public void fire(Object level, int x, int y, int z) {
            ((ServerLevel) level).setBlockAndUpdate(new BlockPos(x, y, z), Blocks.FIRE.defaultBlockState());
        }

        @Override
        public @Nullable GrenadeKind kind(Object bullet) {
            return ((BulletBaseMK4Entity) bullet).config instanceof GrenadeType t ? t.grenade() : null;
        }

        @Override
        public @Nullable Object serverLevel(Object entity) {
            return ((Entity) entity).level() instanceof ServerLevel level ? level : null;
        }

        @Override
        public void motion(Object entity, double[] out) {
            Vec3 v = entity instanceof BulletBaseMK4Entity b ? acup.ntmarms.BulletWay.heading(b) : ((Entity) entity).getDeltaMovement();
            out[0] = v.x;
            out[1] = v.y;
            out[2] = v.z;
        }

        @Override
        public void look(Object entity, double[] out) {
            Vec3 v = ((Entity) entity).getLookAngle();
            out[0] = v.x;
            out[1] = v.y;
            out[2] = v.z;
        }

        @Override
        public boolean entityHit(Object hit) {
            return hit instanceof EntityHitResult;
        }

        @Override
        public @Nullable Object owner(Object entity) {
            return entity instanceof BulletBaseMK4Entity b ? b.getOwner() : null;
        }

        @Override
        public void discard(Object entity) {
            ((Entity) entity).discard();
        }
    }
}
