package acup.ntmarms.mixins.early;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.particle.EntityFX;
import net.minecraft.util.IIcon;

/** What a particle is drawn with (BulletFx.crumb). */
@Mixin(EntityFX.class)
public interface EntityFXAccess {
    @Accessor("particleIcon")
    IIcon ntmarms$icon();

    @Accessor("particleScale")
    float ntmarms$scale();

    @Accessor("particleScale")
    void ntmarms$scale(float scale);
}
