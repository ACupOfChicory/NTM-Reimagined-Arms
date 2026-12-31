package acup.ntmarms.mixin.mc;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.player.LocalPlayer;

// what LocalPlayer last sent the server (ClickAim sends the turn between its ticks)
@Mixin(LocalPlayer.class)
public interface LocalPlayerAccess {
    @Accessor("yRotLast")
    float ntmarms$yRotLast();

    @Accessor("yRotLast")
    void ntmarms$setYRotLast(float yRot);

    @Accessor("xRotLast")
    float ntmarms$xRotLast();

    @Accessor("xRotLast")
    void ntmarms$setXRotLast(float xRot);

    @Accessor("lastOnGround")
    boolean ntmarms$lastOnGround();

    //? if >=26 {
    @Accessor("lastHorizontalCollision")
    boolean ntmarms$lastHorizontalCollision();
    //?}
}
