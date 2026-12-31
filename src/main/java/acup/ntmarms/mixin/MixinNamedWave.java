package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;

import com.hbm.entity.logic.NukeExplosionMK3Entity;
import com.hbm.entity.logic.NukeExplosionMK5Entity;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.world.entity.Entity;

// Server: the wave of a Schrabidium grenade or of a charged Nuclear Creeper hurts every tick it eats the ground; it is the
// grenade's, the creeper's, the Fat Man's, the Folly's or the B92's, and a person is hurt by it once (HurtDoor).
// A bomb's stays nobody's
@Mixin({NukeExplosionMK3Entity.class, NukeExplosionMK5Entity.class})
public abstract class MixinNamedWave {
    @WrapMethod(method = "tick", require = 1)
    private void ntmarms$named(Operation<Void> original) {
        HurtDoor.ofLetOut((Entity) (Object) this, original::call);
    }
}
