package acup.gunfeel.mixin;

//? if >=26 {
import java.util.ArrayList;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.hbm.render.anim.AnimationSequence;
import com.hbm.render.anim.BusAnimationKeyframe;

// The keys of a bus, for the same bus at another pace (PacedAnimation).
@Mixin(value = AnimationSequence.class, remap = false)
public interface AnimationSequenceAccess {
    @Accessor("keys")
    ArrayList<BusAnimationKeyframe>[] gunfeel$keys();

    @Accessor("pivotX")
    double gunfeel$pivotX();

    @Accessor("pivotY")
    double gunfeel$pivotY();

    @Accessor("pivotZ")
    double gunfeel$pivotZ();
}
//?}
