package acup.gunfeel;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.fire.FireKeys;

/**
 * The checks' and editors' entry on the client (src/dev, never in the jar): the game's port of checks becomes theirs
 * (ClientCheckHooks, through Wiring), and the client's check starts if its run asked for it, as GunFeel did for it. The
 * editors' keys and command: the gun editor (O), /gunfeel set|unset|settings (GripSetCommand), the fire's F9 and F10.
 */
@Mod(value = "ntmgunfeel", dist = Dist.CLIENT)
public final class CheckModClient {
    public CheckModClient(IEventBus modBus) {
        Wiring.checks(new ClientCheckHooks());
        ClientSmoke.init();
        acup.gunfeel.smoke.client.SmokePlan.standLooks = true;
        if (Feature.ARMS.on()) {
            GunEditor.register(modBus);
            NeoForge.EVENT_BUS.addListener(RegisterClientCommandsEvent.class, e -> GripSetCommand.register(e.getDispatcher()));
        }
        FireKeys.register();
    }
}
