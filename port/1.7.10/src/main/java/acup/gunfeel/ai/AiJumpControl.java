package acup.gunfeel.ai;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityJumpHelper;

/** An AI mob's jump (26.2: AiJumpControl): the game's, and a jump asked this tick can be taken back. */
final class AiJumpControl extends EntityJumpHelper {
    private final EntityLiving mob;
    private boolean jump;

    AiJumpControl(EntityLiving mob) {
        super(mob);
        this.mob = mob;
    }

    @Override
    public void setJumping() {
        jump = true;
    }

    @Override
    public void doJump() {
        mob.setJumping(jump);
        jump = false;
    }

    /** the jump asked for this tick not made */
    void cancel() {
        jump = false;
    }
}
