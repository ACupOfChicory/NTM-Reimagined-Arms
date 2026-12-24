package acup.gunfeel;

import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * A Flywheel entity visual that gives its entity (VanillateEntityAccess). Asked through here, never through the mixin:
 * where Flywheel has changed the mixin is not applied, and naming its class then ends the game.
 */
public interface VisualEntity {
    Entity gunfeel$entity();

    /** the visual's entity, or null: the hitbox is then the game's own */
    static @Nullable Entity of(Object visual) {
        return visual instanceof VisualEntity v ? v.gunfeel$entity() : null;
    }
}
