package acup.gunfeel.mixin;

import java.util.HashMap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import com.hbm.render.anim.BusAnimation;
import com.hbm.render.anim.BusAnimationSequence;

import acup.gunfeel.PacedAnimation;

@Mixin(value = BusAnimation.class, remap = false)
public abstract class MixinPacedAnimation implements PacedAnimation {
    @Shadow
    private HashMap<String, BusAnimationSequence> animationBuses;
    @Shadow
    private int totalTime;
    @Unique
    private float gunfeel$pace = 1F;

    @Override
    public void gunfeel$pace(float pace) {
        gunfeel$pace = pace;
        // NTM's own setTimeMult keeps the length of the slower animation
        totalTime = 0;
        animationBuses.forEach((name, bus) -> {
            bus.multiplyTime(PacedAnimation.of((BusAnimation) (Object) this, name));
            totalTime = Math.max(totalTime, bus.getTotalTime());
        });
    }

    @Override
    public float gunfeel$pace() {
        return gunfeel$pace;
    }
}
