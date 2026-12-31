package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import acup.ntmarms.BodyOwner;
import acup.ntmarms.EntityBody;
import acup.ntmarms.host.Body;
import net.minecraft.world.entity.Entity;

// An entity's one Body for core (EntityBody), kept on the entity for its whole life: holding the Body is holding the
// entity, as a reference to it was. Made the first time it is asked for, one Body whatever thread asks (core compares
// Bodies by ==): once made, one plain read; our own lock (not the entity's monitor) only to make it.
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
