package acup.ntmarms.compat;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ModelEvent;

/**
 * 1.21.1's only: how the stand-ins of the systems that are off are drawn (StandIns). 26.2's item says which model it
 * takes; here it is always the one of the item's name, and the GL-54's own needs DE's renderer and the magazine's its
 * tints. So the baked model under such a name is changed for the plain one.
 */
public final class StandInLooks {
    private StandInLooks() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(ModelEvent.RegisterAdditional.class, e -> {
            for (OwnItems.Own own : OwnItems.ALL) if (changed(own)) e.register(model(own));
        });
        modBus.addListener(ModelEvent.ModifyBakingResult.class, e -> {
            for (OwnItems.Own own : OwnItems.ALL) {
                BakedModel plain = changed(own) ? e.getModels().get(model(own)) : null;
                if (plain != null) e.getModels().put(ModelResourceLocation.inventory(ResourceLocation.parse(own.id())), plain);
            }
        });
    }

    private static boolean changed(OwnItems.Own own) {
        return !own.feature().on() && !StandIns.look(own).toString().equals(own.id());
    }

    private static ModelResourceLocation model(OwnItems.Own own) {
        return ModelResourceLocation.standalone(StandIns.look(own).withPrefix("item/"));
    }
}
