package acup.gunfeel.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.items.weapon.sedna.GunBaseNTItem;

/** A player's camera recoil as NTM keeps it: the kick still to come, how it dies out, and how far the view has gone. */
@Mixin(value = GunBaseNTItem.Recoil.class, remap = false)
public interface GunRecoilAccess {
    @Accessor("vertical")
    float gunfeel$vertical();

    @Accessor("vertical")
    void gunfeel$setVertical(float v);

    @Accessor("horizontal")
    float gunfeel$horizontal();

    @Accessor("horizontal")
    void gunfeel$setHorizontal(float v);

    @Accessor("offsetVertical")
    void gunfeel$setOffsetVertical(float v);

    @Accessor("offsetHorizontal")
    void gunfeel$setOffsetHorizontal(float v);
}
