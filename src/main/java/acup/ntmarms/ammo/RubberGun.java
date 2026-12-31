package acup.ntmarms.ammo;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.render.anim.AnimationEnums.GunAnimation;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * A rubber slug's hit breaks off what its target does with the NTM gun in hand. The aim is let go, and the key held for
 * it counts as let go too (MixinHoldAim would aim again at once): it takes another press. A reload ends as if the gun
 * had been put away and drawn again, by the very steps of NTM's own tick of a gun not in hand: the rounds move only at
 * the end of a reload's step, so none is lost or made. A jam stays a jam.
 */
public final class RubberGun {
    private RubberGun() {
    }

    static void interrupt(LivingEntity e) {
        ItemStack stack = e.getMainHandItem();
        if (!(stack.getItem() instanceof GunBaseNTItem gun)) return;
        int configs = gun.getConfigCount();
        if (GunBaseNTItem.getIsAiming(stack)) GunBaseNTItem.setIsAiming(stack, false);
        boolean reloading = false;
        for (int i = 0; i < configs; i++) {
            if (GunBaseNTItem.getTertiary(stack, i)) GunBaseNTItem.setTertiary(stack, i, false);
            if (GunBaseNTItem.getState(stack, i) != GunBaseNTItem.GunState.RELOADING) continue;
            reloading = true;
            GunBaseNTItem.setState(stack, i, GunBaseNTItem.GunState.DRAWING);
            GunBaseNTItem.setTimer(stack, i, gun.getConfig(stack, i).getDrawDuration(stack));
            GunBaseNTItem.setLastAnim(stack, i, GunAnimation.CYCLE);
            if (GunBaseNTItem.getReloadKey(stack, i)) GunBaseNTItem.setReloadKey(stack, i, false);
        }
        if (!reloading) return;
        if (GunBaseNTItem.getReloadCancel(stack)) GunBaseNTItem.setReloadCancel(stack, false);
        // the drawing's animation and the keys up, as for a gun just taken in hand
        if (e instanceof Player p) gun.onEquip(p, stack);
    }
}
