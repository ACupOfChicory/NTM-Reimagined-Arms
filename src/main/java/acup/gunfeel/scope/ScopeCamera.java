package acup.gunfeel.scope;

import acup.gunfeel.NtmClient;
import acup.gunfeel.tacz.ScopeZoom;
import acup.gunfeel.tacz.SecondOrderDynamics;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
//? if <26 {
/*import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
*///?}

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

    public static void init(net.neoforged.bus.api.IEventBus modBus) {
        ScopeLens.init(modBus);
        NtmClient.eased = new NtmClient.Eased() {
            @Override
            public float at(float raw) {
                return eased(raw);
            }

            @Override
            public boolean place(ItemStack stack, org.joml.Vector3f aimed) {
                return ScopeGlass.place(stack, aimed);
            }

            @Override
            public float push() {
                return ScopeGlass.push(held());
            }

            @Override
            public void pushed(float back) {
                ScopeGlass.pushed(back);
            }

            @Override
            public float looking() {
                return ScopeGlass.on(held()) ? ScopeGlass.open() : 0F;
            }

            @Override
            public float zoom() {
                return ScopeGlass.on(held()) ? ScopeGlass.zoom(held()) : 1F;
            }
        };
        //? if <26 {
        /*NeoForge.EVENT_BUS.addListener(ViewportEvent.ComputeFov.class, e -> {
            var mc = Minecraft.getInstance();
            // the world's only, not the hand's
            if (e.usedConfiguredFov() && mc.player != null && e.getCamera().getEntity() == mc.player) e.setFOV(fov((float) e.getFOV()));
        });
        *///?}
    }

    private static ItemStack held() {
        var player = Minecraft.getInstance().player;
        return player == null ? ItemStack.EMPTY : player.getMainHandItem();
    }

    private static float raw() {
        //? if >=26 {
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        //?} else {
        /*float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        *///?}
        return NtmClient.rawAim(partial);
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

    /** the world's field of view in this frame, by what it would be */
    public static float fov(float plain) {
        ItemStack stack = held();
        boolean scope = ScopeGlass.on(stack);
        float to = scope ? (float) ScopeZoom.zoomed(ScopeGlass.zoom(stack), raw(), plain) : plain;
        if (world == null) world = new SecondOrderDynamics(0.5F, 1.2F, 0.5F, to);
        float now = world.update(to);
        if (scope) {
            leaving = true;
            return now;
        }
        leaving &= Math.abs(now - plain) > 0.2F;
        return leaving ? now : plain;
    }

    /** what is left of the mouse's turn */
    public static double mouse() {
        ItemStack stack = held();
        return ScopeGlass.on(stack) ? ScopeZoom.sensitivity(ScopeGlass.zoom(stack), raw(), Minecraft.getInstance().options.fov().get()) : 1D;
    }
}
