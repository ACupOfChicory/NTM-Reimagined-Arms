package acup.gunfeel;

import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;
import net.minecraft.world.phys.Vec3;

// Сохраняем ванильного получателя урона: голова, шея, тело, три участка
// хвоста и два крыла. Меняется поверхность пересечения, а не правила босса. Индекс по имени — core DragonPartIndex.
public final class DragonModelParts {
    private DragonModelParts() {}
    static boolean belongs(EnderDragon dragon,EnderDragonPart part,ModelBox box,Vec3 center) {
        var parts=dragon.getSubEntities();
        int index=DragonPartIndex.index(box.part());
        if(index==DragonPartIndex.WING) index=center.distanceToSqr(parts[6].position())<=center.distanceToSqr(parts[7].position())?6:7;
        return part==parts[index];
    }
}
