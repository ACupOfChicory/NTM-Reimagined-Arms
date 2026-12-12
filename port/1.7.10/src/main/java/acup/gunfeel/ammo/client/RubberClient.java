package acup.gunfeel.ammo.client;

import acup.gunfeel.ammo.RubberPayload;
import acup.gunfeel.ammo.RubberRule;
import acup.gunfeel.compat.Feature;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovementInput;

/**
 * A rubber slug's confusion on this player's client (RubberPayload): for its ticks the movement's actions are swapped
 * after the keys were read (MixinRubberInput: the player's own bindings are taken already): forward and back, left and
 * right, jump and sneak. Sprint, attack and use stay as they are. A boat or a horse reads the same input, so it steers the
 * other way too; riding, jump and sneak are not swapped (sneak would dismount).
 */
public final class RubberClient {
    /** the game's own slowing of a sneaking player's input (MovementInputFromOptions: in the input already) */
    private static final double SNEAK = 0.3;

    private RubberClient() {
    }

    /** client ticks of the confusion left */
    private static int left;

    public static void init() {
        FMLCommonHandler.instance().bus().register(new Events());
    }

    public static final class Events {
        private EntityPlayer player;

        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getMinecraft();
            // a respawn, another world, logged out: a new player or none
            if (mc.thePlayer != player) {
                player = mc.thePlayer;
                left = 0;
            }
            if (left > 0 && !mc.isGamePaused()) left--;
        }
    }

    public static void confuse(RubberPayload p) {
        if (Feature.RUBBER_SLUG.on()) left = Math.clamp(p.ticks(), 0, RubberRule.CONFUSE_TICKS * 4);
    }

    /** whether the controls are mixed up now */
    public static boolean confused() {
        return left > 0;
    }

    /** the local player's input of this tick, just read from the keys (MixinRubberInput) */
    public static void input(MovementInput in, boolean riding) {
        if (left > 0) swap(in, riding);
    }

    // 1.7.10's input has no keys of the four ways, only their sums: turned round they are the swapped keys'
    static void swap(MovementInput in, boolean riding) {
        in.moveStrafe = -in.moveStrafe;
        in.moveForward = -in.moveForward;
        if (riding) return;
        boolean[] s = RubberRule.swapped(false, false, false, false, in.jump, in.sneak);
        // the slowing goes with the sneak there is now (26.2 slows by it after the swap)
        if (s[5] != in.sneak) {
            double slow = s[5] ? SNEAK : 1 / SNEAK;
            in.moveStrafe = (float) (in.moveStrafe * slow);
            in.moveForward = (float) (in.moveForward * slow);
        }
        in.jump = s[4];
        in.sneak = s[5];
    }
}
