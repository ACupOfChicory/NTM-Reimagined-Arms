// SPDX-License-Identifier: GPL-3.0-only
// Copied from TaCZ (Timeless and Classics Zero), MCModderAnchor/TACZ and contributors, GPL-3.0.
// https://github.com/MCModderAnchor/TACZ, revision 19f14c8, src/main/java/com/tacz/guns/client/gameplay/LocalPlayerCrawl.java.
// Changes: the package; TaCZ's settings (SyncConfig.ENABLE_CRAWL, ENABLE_CRAWL_WITHOUT_GUN) are the mod's server keys
// prone and proneWithoutGun (Prone); a TaCZ gun (IGun, isCanCrawl, the gun index) is any NTM gun; the packet is the mod's
// (Prone.ASK); serverStood() is added (the server's Prone.STOOD: up without telling the server back). For 1.7.10: the
// forced pose is the mod's (Stances), and the rules are the server's own (LivingEntityCrawl.canCrawl), the same ones.
package acup.gunfeel.tacz;

import acup.gunfeel.Prone;
import acup.gunfeel.Stances;
import net.minecraft.client.entity.EntityClientPlayerMP;

public class LocalPlayerCrawl {
    /**
     * 冷却时间为 10 tick
     */
    private static final int COOLDOWN_TICKS = 10;
    private final EntityClientPlayerMP player;
    private boolean isCrawling = false;
    private int crawCooldownTicks = 0;

    public LocalPlayerCrawl(EntityClientPlayerMP player) {
        this.player = player;
    }

    public EntityClientPlayerMP player() {
        return player;
    }

    public void crawl(boolean isCrawl) {
        // 退出不能被冷却、切枪或离地拦截，且只同步实际发生的状态变化。
        if (!isCrawl) {
            setCrawling(false);
            return;
        }
        if (isCrawling || crawCooldownTicks > 0 || !LivingEntityCrawl.canCrawl(player)) {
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
        if (!Stances.forced(player) || !LivingEntityCrawl.canCrawl(player)) {
            setCrawling(false);
        }
    }

    public void serverStood() {
        if (!isCrawling) {
            return;
        }
        isCrawling = false;
        if (Stances.forced(player)) {
            Stances.force(player, false);
        }
    }

    public boolean isCrawling() {
        return isCrawling;
    }

    private void setCrawling(boolean crawling) {
        if (isCrawling == crawling) {
            return;
        }
        isCrawling = crawling;
        // 趴下状态变化时设置或清除一次
        if (crawling || Stances.forced(player)) {
            Stances.force(player, crawling);
        }
        Prone.ASK.toServer(crawling);
    }
}
