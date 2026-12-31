package acup.ntmarms.mixins.early;

// port: 26.2's mixin/mc/LocalPlayerAccess (e809204): what EntityClientPlayerMP last sent the server (ClickAim sends the
// turn between its ticks).

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.entity.EntityClientPlayerMP;

@Mixin(EntityClientPlayerMP.class)
public interface PlayerSPAccess {
    @Accessor("oldRotationYaw")
    float ntmarms$lastYaw();

    @Accessor("oldRotationYaw")
    void ntmarms$setLastYaw(float yaw);

    @Accessor("oldRotationPitch")
    float ntmarms$lastPitch();

    @Accessor("oldRotationPitch")
    void ntmarms$setLastPitch(float pitch);

    @Accessor("wasOnGround")
    boolean ntmarms$lastOnGround();
}
