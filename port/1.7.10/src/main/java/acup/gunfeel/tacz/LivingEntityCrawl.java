// SPDX-License-Identifier: GPL-3.0-only
// Copied from TaCZ (Timeless and Classics Zero), MCModderAnchor/TACZ and contributors, GPL-3.0.
// https://github.com/MCModderAnchor/TACZ, revision 19f14c8, src/main/java/com/tacz/guns/entity/shooter/LivingEntityCrawl.java.
// Changes: the package; the crawl flag of TaCZ's ShooterDataHolder is a field here; TaCZ's settings are the mod's
// server keys prone and proneWithoutGun (Prone); a TaCZ gun is any NTM gun; only a player lies down; the protected
// field jumping is read through an accessor (on the server it is never set for a player, so there only the client's own
// check gets a jumping player up); shooter() is added. For 1.7.10: the forced pose is the mod's (Stances); the game has
// no spectators, no swimming, gliding or spin attack to check for.
package acup.gunfeel.tacz;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;

import acup.gunfeel.Prone;
import acup.gunfeel.Stances;
import acup.gunfeel.mixins.early.LivingEntityAccess;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;

public class LivingEntityCrawl {
    private final EntityPlayer shooter;
    private boolean isCrawling = false;

    public LivingEntityCrawl(EntityPlayer shooter) {
        this.shooter = shooter;
    }

    public EntityPlayer shooter() {
        return shooter;
    }

    public boolean isCrawling() {
        return isCrawling;
    }

    public void crawl(boolean isCrawl) {
        setCrawling(isCrawl && canCrawl(shooter));
    }

    public void tickCrawling() {
        if (!isCrawling) {
            return;
        }
        if (!Stances.forced(shooter) || !canCrawl(shooter)) {
            setCrawling(false);
        }
    }

    /** the same rules on both sides */
    public static boolean canCrawl(EntityPlayer shooter) {
        if (!Prone.enabled()) {
            return false;
        }
        boolean invalidState = !shooter.isEntityAlive() || shooter.isRiding();
        boolean invalidMovement = ((LivingEntityAccess) shooter).gunfeel$jumping() || !shooter.onGround;
        if (invalidState || invalidMovement || shooter.isPlayerSleeping()) {
            return false;
        }
        // 玩家可以从未持过枪，也可能刚切换物品，以实际主手物品为准。
        ItemStack gunItem = shooter.getHeldItem();
        if (gunItem != null && gunItem.getItem() instanceof ItemGunBaseNT) {
            return true;
        }
        return Prone.withoutGun();
    }

    private void setCrawling(boolean crawling) {
        if (isCrawling == crawling) {
            return;
        }
        isCrawling = crawling;
        // 只在 TACZ 的趴下状态变化时设置或清除一次，不持续写入姿态。
        Stances.force(shooter, crawling);
    }
}
