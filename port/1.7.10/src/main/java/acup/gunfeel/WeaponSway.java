// SPDX-License-Identifier: GPL-3.0-only
// Адаптировано из Superb Warfare, Mercurows и участники проекта.
// ClientEventHandler.handleWeaponTurn / gunRootMoveV2, dabb00774e8290bdeac804d237d1f5c50364c6f7.
// Изменения: Java/NeoForge 26.2, Forge 1.7.10 и интеграция NTM.
package acup.gunfeel;

import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

import net.minecraft.client.entity.EntityPlayerSP;

/** Отставание от поворота камеры по расчёту Superb Warfare, без второго фильтра; расчёт в core (WeaponSwayMath). */
public final class WeaponSway {
    private WeaponSway() {
    }

    public static void apply(EntityPlayerSP player) {
        float partial = ItemRenderWeaponBase.interp;
        float armPitch = GunFeelClient.lerp(partial, player.prevRenderArmPitch, player.renderArmPitch);
        float armYaw = GunFeelClient.lerp(partial, player.prevRenderArmYaw, player.renderArmYaw);
        float aiming = GunFeelClient.aiming(partial);
        WeaponSwayMath.Turn turn = WeaponSwayMath.fromAngles(player.rotationPitch, player.rotationYaw, armPitch, armYaw, aiming);
        if (TestLog.frames()) TestLog.c(-1, "sway", "view", new Vector3f(player.rotationPitch, player.rotationYaw, 0F),
                "arm", new Vector3f(armPitch, armYaw, 0F), "aiming", aiming, "pitch", turn.pitch(), "yaw", turn.yaw(), "roll", turn.roll(), "x", turn.x());
        GL11.glTranslatef(turn.x(), 0F, 0F);
        GL11.glRotatef(turn.pitch(), 1F, 0F, 0F);
        GL11.glRotatef(turn.yaw(), 0F, 1F, 0F);
        GL11.glRotatef(turn.roll(), 0F, 0F, 1F);
        Wiring.checks().weaponSway(turn, aiming);
    }
}
