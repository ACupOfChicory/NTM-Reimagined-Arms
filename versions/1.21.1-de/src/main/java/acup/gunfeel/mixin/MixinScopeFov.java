package acup.gunfeel.mixin;

import acup.gunfeel.scope.ScopeGlass;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// NTM enlarges the world by the game's own modifier of the field of view, asked for once a tick. ScopeCamera does it for
// the scopes one looks through, in each frame.
@Mixin(value = ItemRenderWeaponBase.class, remap = false)
public abstract class MixinScopeFov {
    @ModifyReturnValue(method = "adjustViewFov", at = @At("RETURN"))
    private static float gunfeel$scope(float ntm, float plain) {
        var player = Minecraft.getInstance().player;
        return player != null && ScopeGlass.on(player.getMainHandItem()) ? plain : ntm;
    }
}
