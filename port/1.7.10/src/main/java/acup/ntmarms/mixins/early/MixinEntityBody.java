package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import acup.ntmarms.BodyOwner;
import acup.ntmarms.EntityBody;
import acup.ntmarms.host.Body;
import net.minecraft.entity.Entity;

// An entity's one Body for core (EntityBody), kept on the entity for its whole life (26.2: MixinEntityBody). Made the
// first time it is asked for, one Body whatever thread asks (core compares Bodies by ==).
@Mixin(Entity.class)
public abstract class MixinEntityBody implements BodyOwner {
    @Unique private volatile Body ntmarms$body;

    @Override
    public Body ntmarms$body() {
        Body b = ntmarms$body;
        if (b != null) return b;
        synchronized (EntityBody.class) {
            if ((b = ntmarms$body) == null) ntmarms$body = b = new EntityBody((Entity) (Object) this);
        }
        return b;
    }
}
