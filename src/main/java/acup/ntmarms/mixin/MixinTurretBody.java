package acup.ntmarms.mixin;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.interfaces.LookOverlay;
import com.hbm.interfaces.LookOverlayProvider;
import com.hbm.interfaces.RepairHandler;
import com.hbm.interfaces.ToolInteractionHandler;
import com.hbm.interfaces.ToolType;
import com.hbm.inventory.recipes.ingredient.CountIngredient;

import acup.ntmarms.TurretHulls;
import acup.ntmarms.TurretMending;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

// A turret with health (TurretHits): it tells where its housing stands, is mended as NTM's damaged machines are and says
// so on NTM's card at the crosshair. Without health (the artillery, the door shut) each of these answers nothing
@Mixin(value = TurretBaseNTBlockEntity.class, remap = false)
public abstract class MixinTurretBody implements RepairHandler, ToolInteractionHandler, LookOverlayProvider {
    @Unique
    private boolean ntmarms$stands;

    @Unique
    private void ntmarms$stand() {
        if (ntmarms$stands) return;
        ntmarms$stands = true;
        TurretBaseNTBlockEntity self = (TurretBaseNTBlockEntity) (Object) this;
        Vec3 at = self.getTurretPos();
        TurretHulls.stands(self.getLevel(), self, at.x, at.z);
    }

    @Inject(method = "tickServer", at = @At("HEAD"), require = 1)
    private void ntmarms$server(CallbackInfo ci) {
        ntmarms$stand();
    }

    @Inject(method = "tickClient", at = @At("HEAD"), require = 1)
    private void ntmarms$client(CallbackInfo ci) {
        ntmarms$stand();
        TurretMending.look((TurretBaseNTBlockEntity) (Object) this);
    }

    @Override
    public boolean isDamaged() {
        return TurretMending.mendable((TurretBaseNTBlockEntity) (Object) this);
    }

    @Override
    public List<CountIngredient> getRepairMaterials() {
        return TurretMending.cost();
    }

    @Override
    public void repair(Player player) {
        TurretMending.mend((TurretBaseNTBlockEntity) (Object) this);
    }

    @Override
    //? if >=26 {
    public boolean onToolUse(Level level, @Nullable Player player, BlockPos pos, @Nullable Direction face, Vec3 hit, ToolType tool) {
    //?} else {
    /*public boolean onScrew(Level level, @Nullable Player player, BlockPos pos, @Nullable Direction face, Vec3 hit, ToolType tool) {
    *///?}
        return TurretMending.tool(level, player, pos, tool);
    }

    //? if <26 {
    /*@Override
    public void tryExtinguish(Level level, BlockPos pos, RepairHandler.EnumExtinguishType type) {
    }

    *///?}
    @Override
    public void buildLookOverlay(Level level, BlockPos pos, LookOverlay card) {
        TurretMending.card((TurretBaseNTBlockEntity) (Object) this, card);
    }
}
