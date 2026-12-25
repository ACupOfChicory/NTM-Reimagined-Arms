package acup.gunfeel;

import java.util.function.BiConsumer;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory10ga;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactoryAccelerator;
import com.hbm.items.weapon.sedna.factory.XFactoryPA;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;

import net.minecraft.world.item.ItemStack;

/**
 * The key actions of NTM that fire a gun by themselves, not through its common click (Lego.clickReceiver): the second
 * trigger of the double barrels, the SPAS and the Fliegerfaust, the Tau's charged shot and power armour's rockets. Each
 * one is asked about here before it is done, for the crawl (ProneFire) and the sprint (SprintFire) alike.
 * KeyShotsTest fails when NTM has an action that fires a receiver and is not here.
 */
public final class KeyShots {
    private KeyShots() {
    }

    /** The second trigger of a gun that has a shot of its own on it. */
    static boolean secondTrigger(BiConsumer<?, ?> action) {
        return action != null && (action == XFactory10ga.LAMBDA_DOUBLE_SECONDARY || action == XFactory12ga.LAMBDA_SPAS_SECONDARY
                || action == XFactoryRocket.LAMBDA_FLIEGERFAUST_SECONDARY);
    }

    private static boolean rocket(BiConsumer<?, ?> action) {
        return action != null && (action == XFactoryPA.LAMBDA_CLICK_RANGED_PRIMARY || action == XFactoryPA.LAMBDA_CLICK_RANGED_SENONDARY);
    }

    private static boolean tau(BiConsumer<?, ?> action) {
        return action != null && (action == XFactoryAccelerator.LAMBDA_TAU_SECONDARY_PRESS || action == XFactoryAccelerator.LAMBDA_TAU_SECONDARY_RELEASE);
    }

    /** A key's action about to be done: false = it would fire and may not now. */
    public static boolean allows(BiConsumer<?, ?> action, ItemStack stack, GunBaseNTItem.LambdaContext ctx) {
        if (ctx == null) return true;
        // the Tau is not held back after a sprint: its charge takes longer than the delay
        if (tau(action)) return !ProneFire.blocksAction(action, stack, ctx);
        // these fire only on an idle gun; while reloading the second trigger cancels the reload, which is left alone
        if (!secondTrigger(action) && !rocket(action)) return true;
        if (GunBaseNTItem.getState(stack, ctx.configIndex()) != GunBaseNTItem.GunState.IDLE) return true;
        // the crawl first: a shot it stops is not kept for later
        return !ProneFire.blocksAction(action, stack, ctx) && SprintFire.allowAction(stack, ctx);
    }
}
