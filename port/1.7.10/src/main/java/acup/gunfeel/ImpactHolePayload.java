package acup.gunfeel;

import acup.gunfeel.compat.Feature;
import net.minecraft.util.Vec3;

/**
 * Server -> client: where a slow or guided projectile hit a block (26.2: ImpactHolePayload); its flight stays NTM's, with
 * no tracer in its place. {@code face}: BlockHit's sides.
 */
public record ImpactHolePayload(int config, BlockAt block, int face, Vec3 point, Vec3 direction, int shot) {
    public static final Net.Kind<ImpactHolePayload> KIND = Net.toClient("impact_hole", (p, b) -> {
        b.writeVarIntToBuffer(p.config);
        b.writeInt(p.block.x());
        b.writeInt(p.block.y());
        b.writeInt(p.block.z());
        b.writeByte(p.face);
        b.writeDouble(p.point.xCoord);
        b.writeDouble(p.point.yCoord);
        b.writeDouble(p.point.zCoord);
        b.writeFloat((float) p.direction.xCoord);
        b.writeFloat((float) p.direction.yCoord);
        b.writeFloat((float) p.direction.zCoord);
        b.writeVarIntToBuffer(p.shot);
    }, b -> new ImpactHolePayload(b.readVarIntFromBuffer(), new BlockAt(b.readInt(), b.readInt(), b.readInt()), b.readByte(),
            Vec3.createVectorHelper(b.readDouble(), b.readDouble(), b.readDouble()), Vec3.createVectorHelper(b.readFloat(), b.readFloat(), b.readFloat()),
            b.readVarIntFromBuffer()), p -> {
                if (Feature.TRACERS.on()) Tracers.impact(p);
            });

    /** to the players around; a projectile that does not move points into the face */
    static void send(net.minecraft.world.World level, int config, BlockHit hit, double vx, double vy, double vz, int shot) {
        Vec3 way = vx * vx + vy * vy + vz * vz < 1e-12
                ? Vec3.createVectorHelper(-BlockHit.stepX(hit.sideHit), -BlockHit.stepY(hit.sideHit), -BlockHit.stepZ(hit.sideHit))
                : Vec3.createVectorHelper(vx, vy, vz);
        Vec3 at = hit.hitVec;
        KIND.near(level, at.xCoord, at.yCoord, at.zCoord, 256, new ImpactHolePayload(config, hit.pos, hit.sideHit, at, way.normalize(), shot));
    }
}
