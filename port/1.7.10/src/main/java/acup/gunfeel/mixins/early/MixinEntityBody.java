package acup.gunfeel.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import acup.gunfeel.BodyOwner;
import acup.gunfeel.EntityBody;
import acup.gunfeel.host.Body;
import net.minecraft.entity.Entity;

// An entity's one Body for core (EntityBody), kept on the entity for its whole life (26.2: MixinEntityBody). Made the
// first time it is asked for, one Body whatever thread asks (core compares Bodies by ==).
@Mixin(Entity.class)
public abstract class MixinEntityBody implements BodyOwner {
    @Unique private volatile Body gunfeel$body;

    @Override
    public Body gunfeel$body() {
        Body b = gunfeel$body;
        if (b != null) return b;
        synchronized (EntityBody.class) {
            if ((b = gunfeel$body) == null) gunfeel$body = b = new EntityBody((Entity) (Object) this);
        }
        return b;
    }
}
