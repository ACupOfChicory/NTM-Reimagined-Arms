package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.JumpControl;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.GoalSelector;

// a mob's goals, its legs and its jump, which the mob AI takes over (AiAdapter)
@Mixin(Mob.class)
public interface MobGoalsAccess {
    @Accessor("goalSelector")
    GoalSelector ntmarms$goals();

    @Accessor("targetSelector")
    GoalSelector ntmarms$targets();

    @Accessor("moveControl")
    //? if >=26 {
    void ntmarms$setMoveControl(MoveControl<?> control);
    //?} else {
    /*void ntmarms$setMoveControl(MoveControl control);
    *///?}

    @Accessor("persistenceRequired")
    void ntmarms$setStays(boolean stays);

    @Accessor("jumpControl")
    void ntmarms$setJumpControl(JumpControl control);
}
