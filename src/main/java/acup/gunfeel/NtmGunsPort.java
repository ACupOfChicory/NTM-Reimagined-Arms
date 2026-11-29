package acup.gunfeel;

import acup.gunfeel.host.Body;

/**
 * 26.2's NtmGuns as Wiring gives it, no call of NTM's of its own: ApiProbe counts a call of NTM's in the system of the
 * class it stands in, so each read is in its system's class, the AI's in AiGunner.Guns (MOB_AI)
 */
final class NtmGunsPort extends acup.gunfeel.ai.AiGunner.Guns {
    @Override
    public int reach(Body holder, int hand) {
        net.minecraft.world.item.ItemStack stack = net.minecraft.world.item.ItemStack.EMPTY;
        if (EntityBody.entity(holder) instanceof net.minecraft.world.entity.LivingEntity l)
            stack = hand == Body.MAIN_HAND ? l.getMainHandItem() : l.getOffhandItem();
        return EuphImmunity.reachOf(stack);
    }

    @Override
    public int maxDelay(Body holder, int hand) {
        net.minecraft.world.item.ItemStack stack = net.minecraft.world.item.ItemStack.EMPTY;
        if (EntityBody.entity(holder) instanceof net.minecraft.world.entity.LivingEntity l)
            stack = hand == Body.MAIN_HAND ? l.getMainHandItem() : l.getOffhandItem();
        return DamageCap.Reads.maxDelay(stack);
    }
}
