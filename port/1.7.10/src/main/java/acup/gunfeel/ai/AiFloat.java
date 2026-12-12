package acup.gunfeel.ai;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.util.MathHelper;
import net.minecraft.world.World;

/**
 * An AI mob's float (26.2: FloatGoal): jumps up in lava, or in water deeper at its feet than 26.2's jump threshold. 1.7.10's
 * EntityAISwimming hops in any puddle the shrunk box touches, a bot lying in a shallow one too.
 */
public final class AiFloat extends EntityAIBase {
    private final EntityLiving mob;

    public AiFloat(EntityLiving mob) {
        this.mob = mob;
        setMutexBits(4);
        mob.getNavigator().setCanSwim(true);
    }

    @Override
    public boolean shouldExecute() {
        return mob.isInWater() && waterOver(mob) > threshold(mob) || mob.handleLavaMovement();
    }

    @Override
    public void updateTask() {
        if (mob.getRNG().nextFloat() < 0.8F) mob.getJumpHelper().setJumping();
    }

    /** 26.2's getFluidJumpThreshold: 0.4, nothing for eyes under it */
    private static double threshold(EntityLiving mob) {
        return mob.getEyeHeight() < 0.4F ? 0.0D : 0.4D;
    }

    /**
     * 26.2's fluid height: how far the water's top is over the box's floor, the highest of the cells the box is in. A water
     * cell under water is full; else its top is short by its level, as 1.7.10 draws it
     */
    static double waterOver(EntityLiving mob) {
        World w = mob.worldObj;
        double floor = mob.boundingBox.minY;
        int x1 = MathHelper.floor_double(mob.boundingBox.minX + 0.001D), x2 = MathHelper.floor_double(mob.boundingBox.maxX - 0.001D);
        int y1 = MathHelper.floor_double(floor + 0.001D), y2 = MathHelper.floor_double(mob.boundingBox.maxY - 0.001D);
        int z1 = MathHelper.floor_double(mob.boundingBox.minZ + 0.001D), z2 = MathHelper.floor_double(mob.boundingBox.maxZ - 0.001D);
        double over = 0.0D;
        for (int x = x1; x <= x2; x++)
            for (int z = z1; z <= z2; z++)
                for (int y = y1; y <= y2; y++) {
                    Block b = w.getBlock(x, y, z);
                    if (b.getMaterial() != Material.water) continue;
                    double top = w.getBlock(x, y + 1, z).getMaterial() == Material.water ? y + 1.0D
                            : y + 1.0D - BlockLiquid.getLiquidHeightPercent(w.getBlockMetadata(x, y, z));
                    over = Math.max(over, top - floor);
                }
        return over;
    }
}
