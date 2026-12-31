package acup.ntmarms.fire;

import java.util.ArrayList;
import java.util.List;

import com.hbm.entity.effect.FireLingeringEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

// What a dedicated server does with a flamethrower's fuel, tick by tick, over a floor at y 0 and against the north side of
// a wall at z 0: a drop falls and lands, a lump on the wall drips, all lie and burn out. ServerLoadTest runs it in a loader
// with none of the client's classes, so nothing of the client's may be named here.
public final class FireDropOnServer {
    private FireDropOnServer() {
    }

    // {a drop shed in flight landed, drops the wall's lump let go, lumps left at the end}
    public static int[] run(int kind) {
        FireLumps.World world = new FireLumps.World() {
            @Override public long time() { return 0; }
            @Override public BlockHitResult clip(Vec3 from, Vec3 to) {
                if (from.y > 0 && to.y <= 0) {
                    Vec3 at = from.lerp(to, from.y / (from.y - to.y));
                    return new BlockHitResult(at, Direction.UP, BlockPos.containing(at.x, -1, at.z), false);
                }
                if (from.z < 0 && to.z >= 0) {
                    Vec3 at = from.lerp(to, from.z / (from.z - to.z));
                    return new BlockHitResult(at, Direction.NORTH, BlockPos.containing(at.x, at.y, 0), false);
                }
                return BlockHitResult.miss(to, Direction.UP, BlockPos.containing(to));
            }
            @Override public boolean wet(Vec3 at, boolean rain) { return false; }
            @Override public List<LivingEntity> mobs(AABB box, int owner) { return List.of(); }
            @Override public FireLingeringEntity fire(FireLumps.Lump l) { return null; }
            @Override public void burn(AABB box, int fire, int balefire) { }
        };
        FireLumps.State state = new FireLumps.State();
        FireLumps.Lump shed = new FireLumps.Lump();
        shed.id = Integer.MAX_VALUE;
        shed.kind = (byte) kind;
        shed.x = 5.5;
        shed.y = 3;
        shed.z = -5.5;
        shed.falling = true;
        state.lumps.put(shed.id, shed);
        FireLumps.Lump wall = FireLumps.lie(world, state, null, kind, 0.5, 1.8, -0.03, new BlockPos(0, 1, 0), Direction.NORTH);
        int landed = 0;
        for (int t = 0; t < 4 * StickyFuel.LIFE[kind]; t++) {
            for (FireLumps.Lump l : new ArrayList<>(state.lumps.values())) {
                if (!state.lumps.containsKey(l.id)) continue;
                if (l.falling) FireLumps.fall(world, state, l);
                else FireLumps.lying(world, state, l);
            }
            if (!shed.falling && shed.face == Direction.UP.ordinal()) landed = 1;
        }
        return new int[] {landed, wall.drips, state.lumps.size()};
    }
}
