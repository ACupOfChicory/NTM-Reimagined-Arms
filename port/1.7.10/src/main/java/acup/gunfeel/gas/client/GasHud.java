package acup.gunfeel.gas.client;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.opengl.GL11;

import acup.gunfeel.gas.GasKind;
import acup.gunfeel.gas.GasRules;
import acup.gunfeel.gas.GasState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;

/**
 * Client: a small mark for each gas that is working on the player, in the corner HUD's manner (26.2: GasHud; white text
 * with a shadow and a two-pixel bar under it): CL for chlorine, MU for mustard (the colour of the gas, the bar is the
 * dose against the dose that hurts) and K for the acid's corrosion of the armour (the bar is K against its cap).
 * Phosgene has no mark: its smell is the only warning. Bottom left, above the hotbar's edge, so it does not meet the
 * gun's block on the right.
 */
public final class GasHud {
    private GasHud() {
    }

    /** One mark: its label, its colour, how full its bar is (0 to 1; no mark at 0). */
    public record Mark(String label, int argb, float fill) {
    }

    /** The marks for the doses, in a fixed order: chlorine, mustard, acid's K. */
    public static List<Mark> marks(float chlorine, float mustard, float k) {
        List<Mark> out = new ArrayList<>();
        if (chlorine >= GasRules.CHLORINE_COUGH_DOSE) out.add(new Mark("CL", 0xFF000000 | GasKind.CHLORINE.rgb, Math.min(1F, chlorine / (GasRules.CHLORINE_DAMAGE_DOSE * 3F))));
        if (mustard >= 0.2F) out.add(new Mark("MU", 0xFF000000 | GasKind.MUSTARD.rgb, Math.min(1F, mustard / GasRules.MUSTARD_L3)));
        if (k >= 0.01F) out.add(new Mark("K " + Math.round(k * 100F) + "%", 0xFF000000 | GasKind.ACID.rgb, Math.min(1F, k / GasRules.ACID_K_MAX)));
        return out;
    }

    static void layer(int height) {
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings.hideGUI) return;
        List<Mark> marks = marks(GasClient.dose(GasState.CHLORINE), GasClient.dose(GasState.MUSTARD), GasClient.k());
        if (marks.isEmpty()) return;
        FontRenderer font = mc.fontRenderer;
        boolean blend = GL11.glIsEnabled(GL11.GL_BLEND);
        int x = 8, y = height - 30;
        for (Mark m : marks) {
            int w = Math.max(22, font.getStringWidth(m.label));
            font.drawStringWithShadow(m.label, x, y, m.argb);
            Gui.drawRect(x, y + 11, x + w, y + 13, 0x80000000);
            Gui.drawRect(x, y + 11, x + Math.round(w * m.fill), y + 13, m.argb);
            x += w + 6;
        }
        GL11.glColor4f(1F, 1F, 1F, 1F);
        if (blend) GL11.glEnable(GL11.GL_BLEND);
    }
}
