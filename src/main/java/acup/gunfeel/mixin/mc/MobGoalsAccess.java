package acup.gunfeel.mixin.mc;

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
    GoalSelector gunfeel$goals();

    @Accessor("targetSelector")
    GoalSelector gunfeel$targets();

    @Accessor("moveControl")
    //? if >=26 {
    void gunfeel$setMoveControl(MoveControl<?> control);
    //?} else {
    /*void gunfeel$setMoveControl(MoveControl control);
    *///?}

    @Accessor("persistenceRequired")
    void gunfeel$setStays(boolean stays);

    @Accessor("jumpControl")
    void gunfeel$setJumpControl(JumpControl control);
}
