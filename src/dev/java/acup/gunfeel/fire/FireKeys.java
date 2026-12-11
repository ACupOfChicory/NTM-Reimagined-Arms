package acup.gunfeel.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

import acup.gunfeel.compat.Feature;
import acup.gunfeel.smoke.client.SmokeRender;

/**
 * The owner's keys for the fire, in the dev runs only (src/dev): F9 switches the fire's look between NTM's and the new
 * one, to compare in play (11-19); F10 opens the stream's sliders by fuel (FireTuneScreen, 11-21).
 */
public final class FireKeys {
    private FireKeys() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(InputEvent.Key.class, e -> pressed(e.getKey(), e.getAction()));
    }

    /** A key's press or release (the editors' check presses them here). */
    public static void pressed(int key, int action) {
        Minecraft mc = Minecraft.getInstance();
        if (action == GLFW.GLFW_PRESS && key == GLFW.GLFW_KEY_F10 && mc.gui.screen() == null && mc.level != null) {
            mc.gui.setScreen(new FireTuneScreen());
            return;
        }
        if (action != GLFW.GLFW_PRESS || key != GLFW.GLFW_KEY_F9 || mc.gui.screen() != null) return;
        VoxelFire.toggleLook();
        String shown = !Feature.NTM_FIRE.on() ? "как в NTM (новый выключен в настройках)" : SmokeRender.irisPack() ? "как в NTM (с шейдерами Iris новый не рисуется)"
                : "ntm".equals(VoxelFire.look) ? "как в NTM" : "новый, кубиками";
        mc.gui.hud.setOverlayMessage(Component.literal("Огонь NTM: " + shown + " (F9 — переключить)"), false);
    }
}
