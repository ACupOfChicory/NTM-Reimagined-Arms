package acup.ntmarms.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;

import com.hbm.blocks.bomb.ChargeC4Block;
import com.hbm.blocks.bomb.ChargeDynamiteBlock;
//? if >=26 {
import com.hbm.interfaces.TriggerResult;
//?} else {
/*import com.hbm.interfaces.IBomb.BombReturnCode;
*///?}
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import acup.ntmarms.HurtDoor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

// Server: a charge's blast names nobody; what it hurts is hurt by the charge (HurtDoor). NTM's other two hurt nobody
@Mixin(value = {ChargeC4Block.class, ChargeDynamiteBlock.class}, remap = false)
public abstract class MixinNamedCharge {
    //? if >=26 {
    @WrapMethod(method = "trigger", require = 1)
    private TriggerResult ntmarms$named(Level level, BlockPos pos, @Nullable Entity detonator, Operation<TriggerResult> original) {
        var result = new TriggerResult[1];
        HurtDoor.goesOff(BuiltInRegistries.BLOCK.getKey((Block) (Object) this).getPath(), () -> result[0] = original.call(level, pos, detonator));
        return result[0];
    }
    //?} else {
    /*@WrapMethod(method = "explode", require = 1)
    private BombReturnCode ntmarms$named(Level level, BlockPos pos, @Nullable Entity detonator, Operation<BombReturnCode> original) {
        var result = new BombReturnCode[1];
        HurtDoor.goesOff(BuiltInRegistries.BLOCK.getKey((Block) (Object) this).getPath(), () -> result[0] = original.call(level, pos, detonator));
        return result[0];
    }
    *///?}
}
