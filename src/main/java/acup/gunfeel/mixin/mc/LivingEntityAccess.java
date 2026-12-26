package acup.gunfeel.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.LivingEntity;

// whether a creature jumps (Prone); where its head is turning to (the AI mobs' animator, BotAnimator); the hurt its
// cooldown is of (FlamerHits, GasServer)
@Mixin(LivingEntity.class)
public interface LivingEntityAccess {
    // the jump key held (a player) or a jump asked for (a mob); lying down is not allowed then (Prone, as TaCZ)
    @Accessor("jumping")
    boolean gunfeel$jumping();

    // the head's yaw the server sent last, while the client still turns the head to it
    @Accessor("lerpYHeadRot")
    double gunfeel$lerpYHeadRot();

    @Accessor("lerpHeadSteps")
    int gunfeel$lerpHeadSteps();

    // the damage of the hurt the cooldown (invulnerableTime) is of: in it only what is above this goes in
    @Accessor("lastHurt")
    float gunfeel$lastHurt();

    @Accessor("lastHurt")
    void gunfeel$lastHurt(float damage);

    // the hurts under way on it, the innermost on top (HurtDoor)
    @Accessor("damageContainers")
    java.util.Stack<net.neoforged.neoforge.common.damagesource.DamageContainer> gunfeel$hurts();
}
