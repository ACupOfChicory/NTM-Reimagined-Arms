package acup.gunfeel.ai;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;

/** Which mobs are drawn, and hit, as the mod's bots: the same answer on the server and the client. */
public final class BotLooks {
    private BotLooks() {
    }

    /**
     * the mobs drawn so whether the mob AI drives them or not: NTM's FBI agent and test dummy, whose model the mod cuts
     * at the elbows and the knees (BotModel)
     */
    public static final TagKey<EntityType<?>> ANIMATED = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("ntmgunfeel", "bot_animated"));

    public static boolean animated(Entity e) {
        return e instanceof LivingEntity living && AiPose.bot(living)
                || BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(e.getType()).is(ANIMATED);
    }
}
