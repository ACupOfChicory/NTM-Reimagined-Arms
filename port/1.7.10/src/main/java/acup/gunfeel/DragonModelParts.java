package acup.gunfeel;

import net.minecraft.entity.Entity;
import net.minecraft.entity.boss.EntityDragon;

/**
 * Which of the dragon's part entities a box of its model belongs to. 1.7.10's dragonPartArray: head, body, tail 1-3,
 * wing 1-2 (no neck, unlike 26.2's eight): the neck goes with the body, a tail's box by its segment (four to a part).
 */
public final class DragonModelParts {
    private DragonModelParts() {}

    static boolean belongs(EntityDragon dragon, Entity part, ModelBox box, Vec3d center) {
        var parts = dragon.dragonPartArray;
        String name = box.part();
        int index = 1;
        if (name.startsWith("root/head")) index = 0;
        else if (name.startsWith("root/tail")) {
            String number = name.substring(9).split("/", 2)[0];
            try {
                index = 2 + Math.min(2, Integer.parseInt(number) / 4);
            } catch (NumberFormatException ignored) {
            }
        } else if (name.contains("wing")) index = distance(center, parts[5]) <= distance(center, parts[6]) ? 5 : 6;
        return part == parts[index];
    }

    private static double distance(Vec3d p, Entity e) {
        double dx = p.x() - e.posX, dy = p.y() - e.posY, dz = p.z() - e.posZ;
        return dx * dx + dy * dy + dz * dz;
    }
}
