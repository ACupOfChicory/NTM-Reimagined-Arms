package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.render.item.weapon.sedna.GunAnimationChannels;

/** The name of the animation bus a gun's channel reads. */
@Mixin(value = GunAnimationChannels.Channel.class, remap = false)
public interface GunChannelAccess {
    @Accessor("bus")
    String ntmarms$bus();
}
