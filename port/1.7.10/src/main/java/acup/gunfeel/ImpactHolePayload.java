package acup.gunfeel;

import acup.gunfeel.compat.Feature;
import net.minecraft.util.Vec3;

/**
 * Server -> client: where a slow or steered round hit a block (26.2: ImpactHolePayload), for its hole; its flight is
 * NTM's, no tracer takes its place. {@code face}: the side (BlockHit's).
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
            Vec3.createVectorHelper(b.readDouble(), b.readDouble(), b.readDouble()),
            Vec3.createVectorHelper(b.readFloat(), b.readFloat(), b.readFloat()), b.readVarIntFromBuffer()), p -> {
                if (Feature.TRACERS.on()) Tracers.impact(p);
            });
}
