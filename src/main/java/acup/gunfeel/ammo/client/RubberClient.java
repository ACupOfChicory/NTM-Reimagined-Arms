package acup.gunfeel.ammo.client;

import acup.gunfeel.ProneClient;
import acup.gunfeel.ammo.RubberPayload;
import acup.gunfeel.ammo.RubberRule;
//? if >=26 {
import acup.gunfeel.mixin.mc.ClientInputAccess;
import net.minecraft.client.player.ClientInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
//?}
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A rubber slug's confusion on this player's client (RubberPayload): for its ticks the movement's actions are swapped
 * after the keys were read (MovementInputUpdateEvent: the player's own bindings are taken already, and a controller's
 * stick swaps too): forward and back, left and right, jump and sneak. Sprint, attack and use stay as they are. A boat or
 * a horse reads the same input, so it steers the other way too; riding, jump and sneak are not swapped (sneak would
 * dismount). Late among the mods: the input as they left it. Thrown down by a hit (RubberDownPayload), no jump either.
 */
public final class RubberClient {
    private RubberClient() {
    }

    /** client ticks of the confusion left */
    private static int left;

    public static void init() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, false, MovementInputUpdateEvent.class, RubberClient::input);
        bus.addListener(ClientTickEvent.Post.class, e -> {
            if (left > 0 && !Minecraft.getInstance().isPaused()) left--;
        });
        bus.addListener(ClientPlayerNetworkEvent.LoggingOut.class, e -> left = 0);
        bus.addListener(ClientPlayerNetworkEvent.Clone.class, e -> left = 0);
    }

    public static void confuse(RubberPayload p) {
        left = Math.clamp(p.ticks(), 0, RubberRule.CONFUSE_TICKS * 4);
    }

    /** whether the controls are mixed up now */
    public static boolean confused() {
        return left > 0;
    }

    private static void input(MovementInputUpdateEvent e) {
        if (left > 0) swap(e);
        if (ProneClient.down()) keepDown(e);
    }

    private static void keepDown(MovementInputUpdateEvent e) {
        //? if <26 {
        /*e.getInput().jumping = false;
        *///?} else {
        Input k = e.getInput().keyPresses;
        if (k.jump()) e.getInput().keyPresses = new Input(k.forward(), k.backward(), k.left(), k.right(), false, k.shift(), k.sprint());
        //?}
    }

    private static void swap(MovementInputUpdateEvent e) {
        //? if <26 {
        /*// 1.21.1: the input's keys and impulses are its public fields (worked out from the keys before this event)
        var in = e.getInput();
        boolean[] s = RubberRule.swapped(in.up, in.down, in.left, in.right, in.jumping, in.shiftKeyDown);
        boolean riding = e.getEntity().isPassenger();
        in.up = s[0];
        in.down = s[1];
        in.left = s[2];
        in.right = s[3];
        if (!riding) {
            in.jumping = s[4];
            in.shiftKeyDown = s[5];
        }
        in.leftImpulse = -in.leftImpulse;
        in.forwardImpulse = -in.forwardImpulse;
        *///?} else {
        ClientInput in = e.getInput();
        Input k = in.keyPresses;
        boolean[] s = RubberRule.swapped(k.forward(), k.backward(), k.left(), k.right(), k.jump(), k.shift());
        // riding (a boat, a minecart, a horse) the jump stays a jump: sneak would throw the player off
        boolean riding = e.getEntity().isPassenger();
        in.keyPresses = new Input(s[0], s[1], s[2], s[3], riding ? k.jump() : s[4], riding ? k.shift() : s[5], k.sprint());
        ClientInputAccess a = (ClientInputAccess) in;
        Vec2 v = a.gunfeel$moveVector();
        a.gunfeel$setMoveVector(new Vec2(-v.x, -v.y));
        //?}
    }
}
