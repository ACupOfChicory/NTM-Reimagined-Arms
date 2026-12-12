package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.packet.toclient.HbmAnimationPacket;
import com.hbm.render.anim.AnimationEnums.GunAnimation;

import acup.gunfeel.mixins.early.ItemRendererAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * instantSwitch: NTM starts a gun's draw animation from the server, so until the next server tick and the packet the new
 * gun is drawn at rest, fully up. The client starts the draw itself the frame the slot changes, and the server's draw
 * for that slot and gun is then not started again (26.2: InstantSwitch and MixinItemInHandRenderer, {@link #take}).
 */
public final class InstantSwitch {
    /** the thread running NTM's packet handler: the animation it starts comes from the server, the client's own does not */
    public static volatile @Nullable Thread serverPacket;
    private static int lastSlot = -1;
    private static @Nullable Item lastItem;
    private static final SwitchPrediction PREDICTED = new SwitchPrediction();

    private InstantSwitch() {
    }

    /** each frame, before anything is drawn */
    public static void frame(@Nullable EntityPlayer player) {
        if (player == null) {
            lastSlot = -1;
            lastItem = null;
            return;
        }
        int slot = player.inventory.currentItem;
        ItemStack stack = player.getHeldItem();
        Item item = stack == null ? null : stack.getItem();
        if (slot != lastSlot || item != lastItem) {
            lastSlot = slot;
            lastItem = item;
            PREDICTED.clear();
            if (Config.instantSwitch && GunFeelClient.isGun(stack) && slot >= 0 && slot <= 8) predict(player, stack, slot);
        }
        if (Config.instantSwitch) take(stack, slot);
    }

    private static void predict(EntityPlayer player, ItemStack stack, int slot) {
        int n = ((ItemGunBaseNT) stack.getItem()).getConfigCount();
        try {
            for (int i = 0; i < n; i++) HbmAnimationPacket.Handler.handleSedna(player, stack, slot, GunAnimation.EQUIP, 0, i);
        } catch (RuntimeException e) {
            GunFeel.LOGGER.debug("Could not start the draw animation", e);
            return;
        }
        PREDICTED.start(slot, stack.getItem(), n, GunClock.millis());
    }

    // Vanilla keeps drawing the old item until the next ticks have lowered it; NTM's guns ignore the height, so a gun
    // stayed fully up on a slot that no longer has it. To or from a gun the new item is taken at once: a gun as it is
    // (its draw animation lifts it), anything else from below as vanilla raises it.
    private static void take(@Nullable ItemStack next, int slot) {
        ItemRendererAccess r = (ItemRendererAccess) Minecraft.getMinecraft().entityRenderer.itemRenderer;
        ItemStack shown = r.gunfeel$getItemToRender();
        if (next == shown) return;
        boolean nextGun = GunFeelClient.isGun(next);
        if (!nextGun && !GunFeelClient.isGun(shown)) return;
        r.gunfeel$setItemToRender(next);
        r.gunfeel$setEquippedItemSlot(slot);
        if (!nextGun) {
            r.gunfeel$setEquippedProgress(0F);
            r.gunfeel$setPrevEquippedProgress(0F);
        }
    }

    /** the server's animation for the held gun: false = skip it (the client already started this draw) */
    public static boolean accept(int slot, Item item, GunAnimation type, int index) {
        return PREDICTED.accept(slot, item, type == GunAnimation.EQUIP, index, GunClock.millis());
    }
}
