package acup.gunfeel.gas.client;

import java.util.Arrays;
import java.util.Random;

import com.hbm.handler.HbmKeybinds;

import acup.gunfeel.gas.GasPayloads;
import acup.gunfeel.gas.GasState;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.common.MinecraftForge;

/**
 * Client: what the server tells the player about the gases on them (26.2: GasClient). The doses (for the HUD, {@link
 * GasHud}), whether sprinting is shut (read by {@code MixinGasSprint}), and each cough: a shake of the camera for its
 * ticks and, when the server says so, no aiming meanwhile ({@code MixinGasAim}).
 */
public final class GasClient {
    private static final float[] DOSE = new float[GasState.N];
    private static float k;
    private static boolean noSprint;
    private static int cough, coughTotal;
    private static boolean blockAim;
    // the aim key was down while a cough shut aiming: up for NTM until the player lets go of it
    private static boolean turnedAway;

    private GasClient() {
    }

    public static void init() {
        GasClient events = new GasClient();
        FMLCommonHandler.instance().bus().register(events);
        MinecraftForge.EVENT_BUS.register(events);
    }

    @SubscribeEvent
    public void tick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        tick();
        WpSparks.tick();
    }

    @SubscribeEvent
    public void overlay(RenderGameOverlayEvent.Post e) {
        if (e.type == RenderGameOverlayEvent.ElementType.HELMET) GasHud.layer(e.resolution.getScaledHeight());
    }

    public static void state(GasPayloads.State p) {
        System.arraycopy(p.dose(), 0, DOSE, 0, Math.min(DOSE.length, p.dose().length));
        k = p.k();
        noSprint = p.noSprint();
    }

    public static void cough(GasPayloads.Cough p) {
        cough = coughTotal = p.ticks();
        blockAim = p.blockAim();
        // NTM looks at its keys only when one changes: told now, it finds the aim let go
        if (aimBlocked() && Minecraft.getMinecraft().thePlayer != null) HbmKeybinds.handleProps(false, 0);
    }

    /**
     * NTM's third gun key (the aim) as NTM is to find it, {@code down} as it is (MixinGasAim). A cough knocks the aim
     * out of the hands: up at once, and up until the player presses it again after.
     */
    public static boolean aimKey(boolean down) {
        if (!down) {
            turnedAway = false;
            return false;
        }
        if (aimBlocked()) turnedAway = true;
        return !turnedAway;
    }

    static void reset() {
        Arrays.fill(DOSE, 0F);
        k = 0F;
        noSprint = turnedAway = false;
        cough = 0;
    }

    public static float dose(int kind) {
        return DOSE[kind];
    }

    public static float k() {
        return k;
    }

    /** The server shut sprinting (a dose of chlorine). */
    public static boolean noSprint() {
        return noSprint;
    }

    /** A cough is on and the server asked for aiming to be shut meanwhile. */
    public static boolean aimBlocked() {
        return cough > 0 && blockAim;
    }

    public static boolean coughing() {
        return cough > 0;
    }

    private static void tick() {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        if (player == null) {
            reset();
            return;
        }
        if (cough <= 0) return;
        // the shake: a jolt of the view that dies away over the cough, a little more up and down than sideways
        float f = cough / (float) Math.max(1, coughTotal);
        Random rng = player.getRNG();
        player.rotationPitch = Math.max(-90F, Math.min(90F, player.rotationPitch + (rng.nextFloat() - 0.4F) * 2.2F * f));
        player.rotationYaw += (rng.nextFloat() - 0.5F) * 1.2F * f;
        cough--;
    }
}
