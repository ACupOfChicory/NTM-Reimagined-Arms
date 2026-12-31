// SPDX-License-Identifier: GPL-3.0-only
// Copied from TaCZ (Timeless and Classics Zero), MCModderAnchor/TACZ and contributors, GPL-3.0.
// https://github.com/MCModderAnchor/TACZ, revision 19f14c8, src/main/java/com/tacz/guns/client/gameplay/LocalPlayerCrawl.java.
// Changes: the package; TaCZ's settings (SyncConfig.ENABLE_CRAWL, ENABLE_CRAWL_WITHOUT_GUN) are the mod's server keys
// prone and proneWithoutGun (Prone); a TaCZ gun (IGun, isCanCrawl, the gun index) is any NTM gun; the protected
// field jumping is read through an accessor; the packet is the mod's ProneCrawlPayload; serverStood() is added (the
// server's ProneStandPayload: up without telling the server back) and so is
// serverThrew() (a rubber slug's fall: down until the server has it up).
package acup.ntmarms.tacz;

import com.hbm.items.weapon.sedna.GunBaseNTItem;

import acup.ntmarms.Prone;
import acup.ntmarms.ProneClient;
import acup.ntmarms.ProneCrawlPayload;
import acup.ntmarms.mixin.mc.LivingEntityAccess;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;

public class LocalPlayerCrawl {
    /**
     * 冷却时间为 10 tick
     */
    private static final int COOLDOWN_TICKS = 10;
    private final LocalPlayer player;
    private boolean isCrawling = false;
    private int crawCooldownTicks = 0;
    // the server has it thrown down: the ticks it is waited for at most, should its word to get up never come
    private static final int DOWN_AT_MOST = 200;
    private int down;

    public LocalPlayerCrawl(LocalPlayer player) {
        this.player = player;
    }

    public LocalPlayer player() {
        return player;
    }

    public void serverThrew() {
        down = DOWN_AT_MOST;
        isCrawling = true;
        player.setForcedPose(Pose.SWIMMING);
    }

    public boolean down() {
        return down > 0;
    }

    public void crawl(boolean isCrawl) {
        if (down > 0) {
            return;
        }
        // 退出不能被冷却、切枪或离地拦截，且只同步实际发生的状态变化。
        if (!isCrawl) {
            setCrawling(false);
            return;
        }
        if (isCrawling || crawCooldownTicks > 0 || !canCrawl()) {
            return;
        }
        setCrawling(true);
        this.crawCooldownTicks = COOLDOWN_TICKS;
    }

    public void tickCrawl() {
        if (crawCooldownTicks > 0) {
            crawCooldownTicks--;
        }
        if (!isCrawling) {
            return;
        }
        if (down > 0) {
            if (--down == 0 || !player.isAlive()) {
                serverStood();
            }
            return;
        }
        boolean poseChanged = player.getForcedPose() != Pose.SWIMMING;
        if (poseChanged || !canCrawl()) {
            setCrawling(false);
        }
    }

    public void serverStood() {
        down = 0;
        if (!isCrawling) {
            return;
        }
        isCrawling = false;
        if (player.getForcedPose() == Pose.SWIMMING) {
            player.setForcedPose(null);
        }
    }

    public boolean isCrawling() {
        return isCrawling;
    }

    private boolean canCrawl() {
        if (!Prone.enabled()) {
            return false;
        }
        boolean invalidState = !player.isAlive() || player.isSpectator() || player.isPassenger();
        boolean invalidMovement = ((LivingEntityAccess) player).ntmarms$jumping() || player.isSwimming() || !player.onGround();
        boolean incompatiblePose = player.isSleeping() || player.isFallFlying() || player.isAutoSpinAttack();
        if (invalidState || invalidMovement || incompatiblePose) {
            return false;
        }
        ItemStack mainHandItem = player.getMainHandItem();
        if (mainHandItem.getItem() instanceof GunBaseNTItem) {
            return true;
        }
        return Prone.withoutGun();
    }

    private void setCrawling(boolean crawling) {
        if (isCrawling == crawling) {
            return;
        }
        isCrawling = crawling;
        // 趴下状态变化时设置或清除一次
        if (crawling || player.getForcedPose() == Pose.SWIMMING) {
            player.setForcedPose(crawling ? Pose.SWIMMING : null);
        }
        ProneClient.send(new ProneCrawlPayload(crawling));
    }
}
