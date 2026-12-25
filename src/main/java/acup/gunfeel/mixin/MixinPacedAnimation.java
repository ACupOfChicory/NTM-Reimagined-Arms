package acup.gunfeel.mixin;

//? if <26 {
/*import java.util.HashMap;
*///?}

import org.spongepowered.asm.mixin.Mixin;
//? if <26 {
/*import org.spongepowered.asm.mixin.Shadow;
*///?}
import org.spongepowered.asm.mixin.Unique;

import com.hbm.render.anim.BusAnimation;
//? if <26 {
/*import com.hbm.render.anim.AnimationSequence;
*///?}

import acup.gunfeel.PacedAnimation;

@Mixin(value = BusAnimation.class, remap = false)
public abstract class MixinPacedAnimation implements PacedAnimation {
    //? if <26 {
    /*@Shadow
    private HashMap<String, AnimationSequence> animationBuses;
    @Shadow
    private int totalTime;
    *///?}
    @Unique
    private float gunfeel$pace = 1F;

    @Override
    public void gunfeel$pace(float pace) {
        gunfeel$pace = pace;
        // (NTM NEXT's animation comes here made of shorter keys already: PacedAnimation.at)
        //? if <26 {
        /*// NTM's own setTimeMult keeps the length of the slower animation
        totalTime = 0;
        animationBuses.forEach((name, bus) -> {
            bus.multiplyTime(PacedAnimation.of((BusAnimation) (Object) this, name));
            totalTime = Math.max(totalTime, bus.getTotalTime());
        });
        *///?}
    }

    @Override
    public float gunfeel$pace() {
        return gunfeel$pace;
    }
}
