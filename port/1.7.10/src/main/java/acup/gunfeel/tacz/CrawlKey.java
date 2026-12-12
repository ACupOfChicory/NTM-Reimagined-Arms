// SPDX-License-Identifier: GPL-3.0-only
// Copied from TaCZ (Timeless and Classics Zero), MCModderAnchor/TACZ and contributors, GPL-3.0.
// https://github.com/MCModderAnchor/TACZ, revision 19f14c8, src/main/java/com/tacz/guns/client/input/CrawlKey.java,
// with isInGame from util/InputExtraCheck.java. Changes: the package; the key's name and category are the mod's;
// TaCZ's event subscription is a listener the mod adds (ProneClient.registerClient), and the press comes from the same tick
// (TaCZ's GunInputHandler); the Controllable gamepad parts are left out; TaCZ's settings are the mod's (proneHold,
// prone, proneWithoutGun); a TaCZ gun is any NTM gun; TaCZ's crawl on its player (IClientPlayerGunOperator) is the
// mod's LocalPlayerCrawl kept in ProneClient; the key is X, not C (NTM's jetpack switch is on C). For 1.7.10: the key is
// the game's KeyBinding; no spectators; no loading overlay over a world, only a screen.
package acup.gunfeel.tacz;

import org.lwjgl.input.Keyboard;
import org.lwjgl.opengl.Display;

import acup.gunfeel.Config;
import acup.gunfeel.GunFeelClient;
import acup.gunfeel.Prone;
import acup.gunfeel.ProneClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityClientPlayerMP;
import net.minecraft.client.settings.KeyBinding;

public class CrawlKey {
    /** the category of the mod's keys (26.2: AmmoLockKey.CATEGORY) */
    public static final String CATEGORY = "key.category.ntmgunfeel.main";
    public static final KeyBinding CRAWL_KEY = new KeyBinding("key.ntmgunfeel.prone", Keyboard.KEY_X, CATEGORY);

    public static boolean onCrawlPress() {
        return onCrawlInput(true);
    }

    public static void onCrawlHoldingInput() {
        if (Config.proneHold) {
            // 持续检查也能处理先松开修饰键，以及冷却期间松开主键的情况。
            onCrawlInput(false);
        }
    }

    private static boolean onCrawlInput(boolean isPress) {
        EntityClientPlayerMP player = Minecraft.getMinecraft().thePlayer;
        LocalPlayerCrawl operator = ProneClient.local(player);
        if (operator == null) {
            return false;
        }
        boolean holdToCrawl = Config.proneHold;
        boolean gun = GunFeelClient.isGun(player.getHeldItem());
        boolean inputEnabled = isInGame() && Prone.enabled();
        boolean playerAllowed = inputEnabled && !player.isRiding();
        boolean crawlAllowed = playerAllowed && (gun || Prone.withoutGun());
        if (!crawlAllowed) {
            if (holdToCrawl && operator.isCrawling()) {
                operator.crawl(false);
            }
            return false;
        }
        if (!isPress && !holdToCrawl) {
            return false;
        }
        boolean crawl = holdToCrawl ? CRAWL_KEY.getIsKeyPressed() : !operator.isCrawling();
        if (operator.isCrawling() != crawl) {
            operator.crawl(crawl);
        }
        return true;
    }

    public static boolean isInGame() {
        Minecraft mc = Minecraft.getMinecraft();
        // 不能打开任何 GUI
        if (mc.currentScreen != null) {
            return false;
        }
        // 当前窗口捕获鼠标操作
        if (!mc.inGameHasFocus) {
            return false;
        }
        // 选择了当前窗口
        return Display.isActive();
    }
}
