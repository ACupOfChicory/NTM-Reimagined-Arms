package acup.ntmarms.ai;

import java.util.ArrayList;
import java.util.List;

import acup.ntmarms.McApi;
import acup.ntmarms.ai.pack.RaidPlace;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A level for the search of the place a raid comes in at (core's RaidPlace). */
record AiRaidPlace(ServerLevel level) implements RaidPlace.Ground<ServerPlayer> {
    /** whether nothing is between the player's eyes and this place; looks: and it is within the player's view */
    static boolean sees(ServerLevel level, ServerPlayer q, Vec3 to, boolean looks) {
        return RaidPlace.sees(new AiRaidPlace(level), q, to.x, to.y, to.z, looks);
    }

    @Override
    public boolean ticks(int cx, int cz) {
        return level.isPositionEntityTicking(new BlockPos(cx << 4, 0, cz << 4));
    }

    @Override
    public boolean within(int x, int z) {
        return level.getWorldBorder().isWithinBounds(new BlockPos(x, 0, z));
    }

    @Override
    public int top(int x, int z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    }

    @Override
    public int highest() {
        return McApi.maxY(level);
    }

    @Override
    public boolean open(int x, int y, int z) {
        BlockPos at = new BlockPos(x, y, z);
        return level.getBlockState(at).getCollisionShape(level, at).isEmpty();
    }

    @Override
    public boolean wet(int x, int y, int z) {
        return !level.getFluidState(new BlockPos(x, y, z)).isEmpty();
    }

    @Override
    public List<ServerPlayer> players() {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : level.players()) if (!p.isSpectator()) out.add(p);
        return out;
    }

    @Override
    public double[] feet(ServerPlayer p) {
        return new double[] {p.getX(), p.getY(), p.getZ()};
    }

    @Override
    public double[] eyes(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        return new double[] {eye.x, eye.y, eye.z, look.x, look.y, look.z};
    }

    @Override
    public boolean clear(ServerPlayer p, double x, double y, double z) {
        return level.clip(new ClipContext(p.getEyePosition(), new Vec3(x, y, z), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
    }
}
