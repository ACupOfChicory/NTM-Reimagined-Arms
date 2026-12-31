package acup.ntmarms.ai;

import org.jspecify.annotations.Nullable;

import acup.ntmarms.McApi;
import acup.ntmarms.ai.pack.BotRaid;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Where a raid comes in: a floor so far from its player, where the chunks tick, out of every player's sight. Best with
 * something between; in the open, where nobody looks. On the ground outside, or on the player's own level where that is
 * far below or above it (a mine, the Nether).
 */
final class AiRaidPlace {
    private static final int TRIES = 40;
    /** the ground this far above or below the player is another storey: a floor nearer the player's height is looked for */
    private static final int STOREY = 24, FLOORS = 16;
    /** how far a player is taken to make out a mob, blocks; how far round the place none of it may be in sight */
    private static final double SEEN = 160, ROUND = 7;
    /** a player's view with a little to spare: a mob this many degrees off the look is not on the screen */
    private static final double VIEW = 75;

    private AiRaidPlace() {
    }

    /** round: how far from the place any of its mobs is put, blocks */
    static @Nullable Vec3 find(ServerLevel level, ServerPlayer p, BotRaid.Spawn spawn, double round, RandomSource rng) {
        Vec3 behind = null;
        for (int i = 0; i < TRIES; i++) {
            double a = rng.nextDouble() * Math.PI * 2, d = spawn.min() + rng.nextDouble() * (spawn.max() - spawn.min());
            Vec3 at = floor(level, p, (int) Math.floor(p.getX() + Math.cos(a) * d), (int) Math.floor(p.getZ() + Math.sin(a) * d), round);
            // (another player may stand right there)
            if (at == null || near(level, at, Math.min(spawn.min(), STOREY))) continue;
            if (!spawn.hidden() || hidden(level, at, false)) return at;
            if (behind == null && hidden(level, at, true)) behind = at;
        }
        return behind;
    }

    private static boolean near(ServerLevel level, Vec3 at, double r) {
        for (ServerPlayer q : level.players()) if (!q.isSpectator() && q.distanceToSqr(at) < r * r) return true;
        return false;
    }

    /**
     * Whether every chunk within round blocks of the place ticks its mobs: a chunk may be loaded and tick none (past the
     * simulation distance), and one put there would stand where it is, thinking nothing, till a player came nearer.
     */
    static boolean ticks(ServerLevel level, double x, double z, double round) {
        for (int cx = Mth.floor(x - round) >> 4; cx <= Mth.floor(x + round) >> 4; cx++)
            for (int cz = Mth.floor(z - round) >> 4; cz <= Mth.floor(z + round) >> 4; cz++)
                if (!level.isPositionEntityTicking(new BlockPos(cx << 4, 0, cz << 4))) return false;
        return true;
    }

    private static @Nullable Vec3 floor(ServerLevel level, ServerPlayer p, int x, int z, double round) {
        if (!ticks(level, x + 0.5, z + 0.5, round) || !level.getWorldBorder().isWithinBounds(new BlockPos(x, p.getBlockY(), z))) return null;
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), y = p.getBlockY();
        if (Math.abs(top - y) <= STOREY && top <= McApi.maxY(level) - 2 && stands(level, x, top, z)) return new Vec3(x + 0.5, top, z + 0.5);
        for (int d = 0; d <= FLOORS; d++) {
            if (stands(level, x, y - d, z)) return new Vec3(x + 0.5, y - d, z + 0.5);
            if (stands(level, x, y + d, z)) return new Vec3(x + 0.5, y + d, z + 0.5);
        }
        return null;
    }

    private static boolean stands(ServerLevel level, int x, int y, int z) {
        BlockPos feet = new BlockPos(x, y, z);
        return !open(level, feet.below()) && open(level, feet) && open(level, feet.above()) && level.getFluidState(feet).isEmpty() && level.getFluidState(feet.below()).isEmpty();
    }

    private static boolean open(ServerLevel level, BlockPos at) {
        BlockState s = level.getBlockState(at);
        return s.getCollisionShape(level, at).isEmpty();
    }

    /** nobody sees anything of a group standing there; looks: one who looks away does not */
    private static boolean hidden(ServerLevel level, Vec3 at, boolean looks) {
        for (ServerPlayer q : level.players()) {
            if (q.isSpectator() || q.distanceToSqr(at) > SEEN * SEEN) continue;
            for (int i = 0; i < 5; i++) {
                Vec3 to = at.add(i == 1 ? ROUND : i == 2 ? -ROUND : 0, 1.8, i == 3 ? ROUND : i == 4 ? -ROUND : 0);
                if (sees(level, q, to, looks)) return false;
            }
        }
        return true;
    }

    /** whether nothing is between the player's eyes and this place; looks: and it is within the player's view */
    static boolean sees(ServerLevel level, ServerPlayer q, Vec3 to, boolean looks) {
        Vec3 eye = q.getEyePosition();
        if (looks) {
            Vec3 d = to.subtract(eye).normalize();
            if (d.dot(q.getLookAngle()) < Math.cos(Math.toRadians(VIEW))) return false;
        }
        return level.clip(new ClipContext(eye, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, q)).getType() == HitResult.Type.MISS;
    }
}
