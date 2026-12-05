package acup.gunfeel;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.sheep.Sheep;

// Серверная стрижка выключает уже принятую шерсть сразу, не ожидая
// следующего пакета позы клиента. Тело остаётся точным.
public final class ModelWool {
    public static final String SUFFIX=HitFilters.WOOL;
    private ModelWool() {}
    public static boolean isWool(ModelBox box) { return HitFilters.isWool(box); }
    public static boolean visible(Entity entity,ModelBox box) {
        return !isWool(box) || !(entity instanceof Sheep sheep) || !sheep.isSheared();
    }
}
