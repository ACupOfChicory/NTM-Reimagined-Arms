package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Client -> server: the drawn pose of one nearby entity (26.2's ModelPosePayload). Never a client's claim that a bullet
 * hit something: the server crosses its own bullet's segment with these boxes. x, y, z: the model's drawn origin, the
 * feet (posX, posY - yOffset, posZ) as interpolated. uuid: ModelHits.uuid's, from the entity's number (1.7.10 does not
 * tell a client a mob's UUID). 128 boxes of a part name up to 64 characters stay under the 32 767 bytes a client's
 * packet may have.
 */
public record ModelPosePayload(int entity, UUID uuid, double x, double y, double z, float yaw, List<ModelBox> boxes) {
    public static final int MAX_BOXES = 128;

    public static final Net.Kind<ModelPosePayload> KIND = Net.toServer("model_pose", (p, out) -> {
        out.writeVarIntToBuffer(p.entity);
        out.writeLong(p.uuid.getMostSignificantBits());
        out.writeLong(p.uuid.getLeastSignificantBits());
        out.writeDouble(p.x);
        out.writeDouble(p.y);
        out.writeDouble(p.z);
        out.writeFloat(p.yaw);
        out.writeVarIntToBuffer(p.boxes.size());
        for (ModelBox box : p.boxes) {
            out.writeStringToBuffer(box.part());
            for (double n : box.numbers()) out.writeFloat((float) n);
            out.writeLong(box.mesh());
        }
    }, in -> {
        int entity = in.readVarIntFromBuffer();
        UUID uuid = new UUID(in.readLong(), in.readLong());
        double x = in.readDouble(), y = in.readDouble(), z = in.readDouble();
        float yaw = in.readFloat();
        int count = in.readVarIntFromBuffer();
        if (count < 1 || count > MAX_BOXES) throw new IllegalArgumentException("model pose cube count " + count);
        List<ModelBox> boxes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) boxes.add(new ModelBox(in.readStringFromBuffer(ModelBox.MAX_PART_NAME), in.readFloat(), in.readFloat(),
                in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(),
                in.readFloat(), in.readFloat(), in.readFloat(), in.readLong()));
        return new ModelPosePayload(entity, uuid, x, y, z, yaw, boxes);
    }, ModelHits::receive);

    public ModelPosePayload {
        boxes = List.copyOf(boxes);
    }
}
