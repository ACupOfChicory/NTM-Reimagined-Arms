package acup.gunfeel.scope;

import acup.gunfeel.NtmClient;
import acup.gunfeel.tacz.ScopeZoom;
import acup.gunfeel.tacz.SecondOrderDynamics;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * The camera as a scope is raised to the eye and lowered, TaCZ's: the gun comes up, the world is enlarged and shrinks back
 * through its filters, not by the game's ticks, and the mouse turns the slower the more is enlarged.
 */
public final class ScopeCamera {
    // the numbers of TaCZ's AIMING_DYNAMICS and WORLD_FOV_DYNAMICS; each begins where it is first asked
    private static SecondOrderDynamics aiming, world;
    /** the world is still coming back from a scope that is in the hand no more */
    private static boolean leaving;

    private ScopeCamera() {
    }

    public static void init() {
        NtmClient.eased = ScopeCamera::eased;
    }

    private static ItemStack held() {
        var player = Minecraft.getInstance().player;
        return player == null ? ItemStack.EMPTY : player.getMainHandItem();
    }

    private static float raw() {
        return Mth.lerp(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true), ItemGunBaseNT.prevAimingProgress, ItemGunBaseNT.aimingProgress);
    }

    /** how far the gun is raised, by how far NTM has it */
    private static float eased(float raw) {
        boolean scope = ScopeGlass.on(held());
        if (aiming == null) aiming = new SecondOrderDynamics(1.2F, 1.2F, 0.5F, scope ? raw : 0F);
        float now = aiming.update(scope ? raw : 0F);
        if (!scope) return raw;
        // the filter only comes near its ends
        return now > 0.999F ? 1F : now < 0.001F ? 0F : now;
    }

    /** the world's field of view: {@code plain} before NTM's aiming, {@code ntm} after it */
    public static float fov(float plain, float ntm) {
        ItemStack stack = held();
        boolean scope = ScopeGlass.on(stack);
        float to = scope ? (float) ScopeZoom.zoomed(ScopeGlass.zoom(stack), raw(), plain) : ntm;
        if (world == null) world = new SecondOrderDynamics(0.5F, 1.2F, 0.5F, to);
        float now = world.update(to);
        if (scope) {
            leaving = true;
            return now;
        }
        leaving &= Math.abs(now - to) > 0.2F;
        return leaving ? now : ntm;
    }

    /** what is left of the mouse's turn */
    public static double mouse() {
        ItemStack stack = held();
        return ScopeGlass.on(stack) ? ScopeZoom.sensitivity(ScopeGlass.zoom(stack), raw(), Minecraft.getInstance().options.fov().get()) : 1D;
    }
}
