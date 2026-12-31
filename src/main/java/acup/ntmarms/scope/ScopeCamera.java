package acup.ntmarms.scope;

import acup.ntmarms.NtmClient;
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
    private static final ScopeMotion MOTION = new ScopeMotion();

    private ScopeCamera() {
    }

    public static void init(net.neoforged.bus.api.IEventBus modBus) {
        ScopeLens.init(modBus);
        NtmClient.eased = new NtmClient.Eased() {
            @Override
            public float at(float raw) {
                return MOTION.raised(lens(), raw);
            }

            @Override
            public boolean place(ItemStack stack, org.joml.Vector3f aimed) {
                Lens l = ScopeGlass.of(stack);
                if (l != null) l.place(aimed);
                return l != null;
            }

            @Override
            public float push() {
                Lens l = lens();
                return l == null ? 0F : l.push();
            }

            @Override
            public void pushed(float back) {
                ScopeGlass.pushed(back);
            }

            @Override
            public float looking() {
                return lens() != null ? ScopeGlass.open() : 0F;
            }

            @Override
            public float zoom() {
                Lens l = lens();
                return l == null ? 1F : l.zoom();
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

    /** of the gun in the hand */
    private static Lens lens() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : ScopeGlass.of(player.getMainHandItem());
    }

    private static float raw() {
        //? if >=26 {
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        //?} else {
        /*float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        *///?}
        return NtmClient.rawAim(partial);
    }

    /** the world's field of view in this frame, by what it would be */
    public static float fov(float plain) {
        return MOTION.fov(lens(), raw(), plain);
    }

    /** what is left of the mouse's turn */
    public static double mouse() {
        return ScopeMotion.mouse(lens(), raw(), Minecraft.getInstance().options.fov().get());
    }
}
