package acup.ntmarms.mixin;

import acup.ntmarms.scope.ScopeGlass;
import com.hbm.render.item.weapon.sedna.ItemRenderAmat;
import com.hbm.render.item.weapon.sedna.ItemRenderCarbine;
import com.hbm.render.item.weapon.sedna.ItemRenderChargeThrower;
import com.hbm.render.item.weapon.sedna.ItemRenderG3;
import com.hbm.render.item.weapon.sedna.ItemRenderHeavyRevolver;
import com.hbm.render.item.weapon.sedna.ItemRenderLasrifle;
import com.hbm.render.item.weapon.sedna.ItemRenderMAS36;
import com.hbm.render.item.weapon.sedna.ItemRenderStg77;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// NTM draws no gun once it is aimed through a scope (its picture is over the screen then): ScopeGlass's guns are drawn on.
@Mixin(value = {ItemRenderAmat.class, ItemRenderCarbine.class, ItemRenderChargeThrower.class, ItemRenderG3.class,
        ItemRenderHeavyRevolver.class, ItemRenderLasrifle.class, ItemRenderMAS36.class, ItemRenderStg77.class}, remap = false)
public abstract class MixinScopedGuns {
    @ModifyExpressionValue(method = "renderFirstPerson", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
            target = "Lcom/hbm/items/weapon/sedna/ItemGunBaseNT;prevAimingProgress:F"))
    private float ntmarms$drawn(float aimed, @Local(argsOnly = true) ItemStack stack) {
        return ScopeGlass.on(stack) ? 0F : aimed;
    }
}
