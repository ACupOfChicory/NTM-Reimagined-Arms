package acup.ntmarms.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.items.weapon.sedna.GunBaseNTItem;

/** A player's camera recoil as NTM keeps it: the kick still to come, how it dies out, and how far the view has gone. */
@Mixin(value = GunBaseNTItem.Recoil.class, remap = false)
public interface GunRecoilAccess {
    @Accessor("vertical")
    float ntmarms$vertical();

    @Accessor("vertical")
    void ntmarms$setVertical(float v);

    @Accessor("horizontal")
    float ntmarms$horizontal();

    @Accessor("horizontal")
    void ntmarms$setHorizontal(float v);

    @Accessor("offsetVertical")
    void ntmarms$setOffsetVertical(float v);

    @Accessor("offsetHorizontal")
    void ntmarms$setOffsetHorizontal(float v);
}
