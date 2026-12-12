package acup.gunfeel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemAmmoBag.InventoryAmmoBag;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.hbm.packet.PacketDispatcher;
import com.hbm.packet.toclient.PlayerInformPacket;

import acup.gunfeel.host.AmmoShelf;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGunHud;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ChatComponentTranslation;
import net.minecraft.util.IChatComponent;

// Ammo on a gun, kept on the gun itself (26.2: AmmoLock):
// - lock (key tap, AmmoLockPayload): it keeps the ammo type it has, also once empty, and loads no other
// - choice (key held: the radial menu, AmmoSelectPayload): the type it loads when empty / a belt feeds while there is any;
//   choosing unloads the magazine and reloads with the new type
// - reload (MixinAmmoLock): rounds are taken from the inventory, then ammo bags, then infinite bags; the gun notes
//   whether any came from a bag, and an unload puts them back there first
// The GL-54's grenades (its own magazine and counts) are not here yet.
public final class AmmoLock {
    public static final String KEY = "gunfeel_ammolock";
    public static final String NEXT = "gunfeel_ammonext"; // chosen type id + 1, 0 = none
    public static final String FROM_BAG = "gunfeel_frombag"; // + magazine index: some of its rounds came from a bag
    public static final int INFINITE = AmmoLockBase.INFINITE;

    // the gun a magazine is looking for ammo for (MixinAmmoLock: set where the search starts)
    public static final ThreadLocal<ItemStack> STACK = new ThreadLocal<>();
    // the line over the hotbar NTM puts its notes on: one of the lock's replaces the last
    private static final int INFORM_ID = 7710;

    private AmmoLock() {
    }

    public static boolean locked(@Nullable ItemStack stack) {
        // only a gun with a magazine: NTM's power armour melee controller is a "gun" with none
        return stack != null && stack.getItem() instanceof ItemGunBaseNT && ItemGunBaseNT.getValueInt(stack, KEY) != 0 && primary(stack) != null;
    }

    public static @Nullable BulletConfig chosen(ItemStack stack) {
        int id = ItemGunBaseNT.getValueInt(stack, NEXT) - 1;
        return id >= 0 && id < BulletConfig.configs.size() ? BulletConfig.configs.get(id) : null;
    }

    // the magazine the menu and the choice are about: the first one of the gun
    public static @Nullable IMagazine<?> primary(@Nullable ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof ItemGunBaseNT gun) || gun.getConfigCount() == 0) return null;
        Receiver[] receivers = gun.getConfig(stack, 0).getReceivers(stack);
        return receivers == null || receivers.length == 0 ? null : receivers[0].getMagazine(stack);
    }

    public static List<BulletConfig> accepted(IMagazine<?> mag) {
        if (mag instanceof MagazineSingleTypeBase s) return s.acceptedBullets;
        if (mag instanceof MagazineBelt b) return b.acceptedBullets;
        return Collections.emptyList();
    }

    // rounds of that ammo (items) in the inventory and its ammo bags; INFINITE when an infinite bag holds it (core)
    public static int count(@Nullable BulletConfig type, @Nullable IInventory inv) {
        return AmmoLockBase.count(type, inv);
    }

    // the type an empty magazine loads: a locked gun its own, else the menu's choice while there is any, else the first
    // found as NTM does (core: AmmoLockBase.pick)
    public static @Nullable BulletConfig pick(List<BulletConfig> accepted, @Nullable BulletConfig current, ItemStack gun, IInventory inv) {
        return (BulletConfig) AmmoLockBase.pick(accepted, current, gun, inv);
    }

    // what a belt may feed: on a locked gun only the type it fed (core)
    @SuppressWarnings("unchecked")
    public static List<BulletConfig> belt(MagazineBelt mag, @Nullable ItemStack stack) {
        return (List<BulletConfig>) AmmoLockBase.belt(mag.acceptedBullets, stack);
    }

    // NTM's standardReload in our order (inventory, bags, infinite bags); false = left to NTM (no inventory) (core)
    public static boolean reload(MagazineSingleTypeBase mag, ItemStack gun, @Nullable IInventory inv, int loadLimit) {
        return AmmoLockBase.reload(mag, gun, inv, loadLimit);
    }

    // the server: the held gun's lock on or off
    public static void toggle(EntityPlayerMP player) {
        if (player.getHeldItem() != null) AmmoLockBase.toggle(player, SELECTION);
    }

    // the server: the radial menu chose `id` for the held gun: unload the magazine, reload with it (a locked gun stays
    // locked, now on that type)
    public static void select(EntityPlayerMP player, int id) {
        if (player.getHeldItem() != null) AmmoLockBase.select(player, id, SELECTION);
    }

    private static final Selection SELECTION = new Selection();

    private static final class Selection implements AmmoLockBase.Toggle {
        @Override public Object mainHand(Object player) { return ((EntityPlayerMP) player).getHeldItem(); }
        @Override public @Nullable Object gun(Object stack) { return ((ItemStack) stack).getItem() instanceof ItemGunBaseNT gun ? gun : null; }
        @Override public int roundCount() { return BulletConfig.configs.size(); }
        @Override public int configCount(Object gun) { return ((ItemGunBaseNT) gun).getConfigCount(); }
        @Override public boolean idle(Object stack, int config) { return ItemGunBaseNT.getState((ItemStack) stack, config) == ItemGunBaseNT.GunState.IDLE; }
        @Override public @Nullable Object primary(Object stack) { return AmmoLock.primary((ItemStack) stack); }
        @Override public Object round(int id) { return BulletConfig.configs.get(id); }
        @Override public List<?> accepted(Object mag) { return AmmoLock.accepted((IMagazine<?>) mag); }
        @Override public int count(Object target, Object player) { return AmmoLock.count((BulletConfig) target, ((EntityPlayerMP) player).inventory); }
        @Override public void next(Object stack, int id) { ItemGunBaseNT.setValueInt((ItemStack) stack, NEXT, id); }
        @Override public boolean grenades(Object mag) { return false; }
        @Override public boolean belt(Object mag) { return mag instanceof MagazineBelt; }
        @Override public void beltType(Object stack, int id) { MagazineBelt.setMagType((ItemStack) stack, id); }
        @Override public @Nullable Object single(Object mag) { return mag instanceof MagazineSingleTypeBase ? mag : null; }
        @Override public Object type(Object single, Object stack) { return ((MagazineSingleTypeBase) single).getType((ItemStack) stack, null); }
        @Override public int amount(Object single, Object stack) { return ((MagazineSingleTypeBase) single).getAmount((ItemStack) stack, null); }
        @Override public int capacity(Object single, Object stack) { return ((MagazineSingleTypeBase) single).getCapacity((ItemStack) stack); }
        @Override public boolean fromBag(Object stack, Object single) { return ItemGunBaseNT.getValueInt((ItemStack) stack, FROM_BAG + ((MagazineSingleTypeBase) single).index) != 0; }
        @Override public void unload(Object player, Object current, int rounds, boolean fromBag) { AmmoLockBase.unload(player, current, rounds, fromBag); }
        @Override public void amount(Object single, Object stack, int rounds) { ((MagazineSingleTypeBase) single).setAmount((ItemStack) stack, rounds); }
        @Override public void type(Object single, Object stack, Object target) { ((MagazineSingleTypeBase) single).setType((ItemStack) stack, (BulletConfig) target); }
        @Override public boolean locked(Object stack) { return AmmoLock.locked((ItemStack) stack); }

        @Override
        public List<?> magazines(Object stack, int config) {
            ItemStack s = (ItemStack) stack;
            Receiver[] receivers = ((ItemGunBaseNT) s.getItem()).getConfig(s, config).getReceivers(s);
            if (receivers == null) return Collections.emptyList();
            List<IMagazine<?>> out = new ArrayList<>(receivers.length);
            for (Receiver r : receivers) {
                IMagazine<?> mag = r.getMagazine(s);
                if (mag != null) out.add(mag);
            }
            return out;
        }

        @Override public void beltType(Object mag, Object stack, Object player) { ((MagazineBelt) mag).getType((ItemStack) stack, ((EntityPlayerMP) player).inventory); }
        @Override public @Nullable Object icon(Object mag, Object stack, Object player) { return ((IMagazine<?>) mag).getIconForHUD((ItemStack) stack, (EntityPlayerMP) player); }
        @Override public void lock(Object stack, boolean on) { ItemGunBaseNT.setValueInt((ItemStack) stack, KEY, on ? 1 : 0); }

        @Override
        public void tell(Object player, boolean on, @Nullable Object icon) {
            // (1.7.10: no line over the hotbar of the game's own: NTM's. The item's name is worked out here, so on a
            // dedicated server in its language, as NTM names items in its messages)
            IChatComponent msg = on
                    ? new ChatComponentTranslation("message.ntmgunfeel.ammo_locked", icon == null ? "?" : ((ItemStack) icon).getDisplayName())
                    : new ChatComponentTranslation("message.ntmgunfeel.ammo_unlocked");
            PacketDispatcher.wrapper.sendTo(new PlayerInformPacket(msg, INFORM_ID, 1500), (EntityPlayerMP) player);
        }

        @Override public void reload(Object gun, Object player, Object stack, boolean down) { ((ItemGunBaseNT) gun).handleKeybind((EntityPlayerMP) player, (ItemStack) stack, EnumKeybind.RELOAD, down); }
    }

    /** AmmoLockBase's shelf: each method the one call 26.2's AmmoLock makes there. An empty slot is null here. */
    public static final class Shelf implements AmmoShelf {
        @Override public boolean locked(@Nullable Object gun) { return AmmoLock.locked((ItemStack) gun); }
        @Override public @Nullable Object chosen(Object gun) { return AmmoLock.chosen((ItemStack) gun); }
        @Override public void unchoose(Object gun) { ItemGunBaseNT.setValueInt((ItemStack) gun, NEXT, 0); }

        @Override
        public boolean fromBag(Object gun, Object mag) {
            return ItemGunBaseNT.getValueInt((ItemStack) gun, FROM_BAG + ((MagazineSingleTypeBase) mag).index) != 0;
        }

        @Override
        public void setFromBag(Object gun, Object mag, boolean on) {
            ItemGunBaseNT.setValueInt((ItemStack) gun, FROM_BAG + ((MagazineSingleTypeBase) mag).index, on ? 1 : 0);
        }

        @Override
        public @Nullable Object beltType(Object gun) {
            int id = MagazineBelt.getMagType((ItemStack) gun);
            return id >= 0 && id < BulletConfig.configs.size() ? BulletConfig.configs.get(id) : null;
        }

        @Override public List<?> accepted(Object mag) { return AmmoLock.accepted((IMagazine<?>) mag); }
        @Override public int getAmount(Object mag, Object gun) { return ((MagazineSingleTypeBase) mag).getAmount((ItemStack) gun, null); }
        @Override public void setAmount(Object mag, Object gun, int n) { ((MagazineSingleTypeBase) mag).setAmount((ItemStack) gun, n); }
        @Override public @Nullable Object getType(Object mag, Object gun) { return ((MagazineSingleTypeBase) mag).getType((ItemStack) gun, null); }
        @Override public void setType(Object mag, Object gun, Object round) { ((MagazineSingleTypeBase) mag).setType((ItemStack) gun, (BulletConfig) round); }
        @Override public int getCapacity(Object mag, Object gun) { return ((MagazineSingleTypeBase) mag).getCapacity((ItemStack) gun); }
        @Override public int capacity(Object mag) { return ((MagazineSingleTypeBase) mag).capacity; }
        @Override public int ammoReloadCount(Object round) { return ((BulletConfig) round).ammoReloadCount; }

        @Override
        public boolean matchesAmmo(Object round, @Nullable Object stack) {
            BulletConfig b = (BulletConfig) round;
            return stack != null && b.ammo != null && b.ammo.matchesRecipe((ItemStack) stack, true);
        }

        @Override public int ownCount(Object round, Object inv) { return NOT_OWN; }
        @Override public int getContainerSize(Object container) { return ((IInventory) container).getSizeInventory(); }
        @Override public @Nullable Object getItem(Object container, int i) { return ((IInventory) container).getStackInSlot(i); }
        @Override public void removeItem(Object container, int i, int n) { ((IInventory) container).decrStackSize(i, n); }
        @Override public boolean isEmpty(@Nullable Object stack) { return stack == null || ((ItemStack) stack).getItem() == null || ((ItemStack) stack).stackSize <= 0; }
        @Override public int getCount(Object stack) { return ((ItemStack) stack).stackSize; }

        @Override
        public @Nullable Object ammoBag(Object stack) {
            ItemStack s = (ItemStack) stack;
            return s.getItem() == ModItems.ammo_bag || s.getItem() == ModItems.ammo_bag_infinite ? new InventoryAmmoBag(s) : null;
        }

        @Override public boolean isInfiniteBag(Object stack) { return ((ItemStack) stack).getItem() == ModItems.ammo_bag_infinite; }
        @Override public @Nullable Object ammoStack(Object round) { return ((BulletConfig) round).ammo == null ? null : ((BulletConfig) round).ammo.toStack(); }

        @Override
        public Object copyWithCount(Object stack, int n) {
            ItemStack out = ((ItemStack) stack).copy();
            out.stackSize = n;
            return out;
        }

        @Override public void shrink(Object stack, int n) { ((ItemStack) stack).stackSize -= n; }

        @Override
        public boolean isSameItemSameComponents(Object a, Object b) {
            return ((ItemStack) a).isItemEqual((ItemStack) b) && ItemStack.areItemStackTagsEqual((ItemStack) a, (ItemStack) b);
        }

        @Override
        public int getMaxStackSize(Object container, Object stack) {
            return Math.min(((IInventory) container).getInventoryStackLimit(), ((ItemStack) stack).getMaxStackSize());
        }

        @Override public void setItem(Object container, int j, Object stack) { ((IInventory) container).setInventorySlotContents(j, (ItemStack) stack); }
        @Override public void add(Object inv, Object stack) { ((InventoryPlayer) inv).addItemStackToInventory((ItemStack) stack); }
        @Override public void drop(Object player, Object stack) { ((EntityPlayerMP) player).dropPlayerItemWithRandomChoice((ItemStack) stack, false); }
        @Override public Object inventory(Object player) { return ((EntityPlayerMP) player).inventory; }
    }

    /** NtmGunHud's reads of the ammo menu (NtmGunHudPort), on the holder's hand (26.2: AmmoLock.Reads) */
    public static final class Reads {
        private Reads() {
        }

        private static @Nullable ItemStack stack(Body holder, int hand) {
            return hand == Body.MAIN_HAND && EntityBody.entity(holder) instanceof EntityLivingBase l ? l.getHeldItem() : null;
        }

        // a player's inventory; none for a mob
        private static @Nullable IInventory inventory(Body holder) {
            return EntityBody.entity(holder) instanceof EntityPlayer p ? p.inventory : null;
        }

        // RadialMenu.choices' magazine and its rounds
        public static int menuRounds(Body holder, int hand, int[] out) {
            IMagazine<?> mag = primary(stack(holder, hand));
            if (mag == null) return -1;
            List<BulletConfig> accepted = accepted(mag);
            int n = accepted.size();
            for (int i = 0; i < n && i < out.length; i++) out[i] = RoundNumbers.number(accepted.get(i));
            return n;
        }

        // RadialMenu.choices' count
        public static int reserve(Body holder, int round) {
            IInventory inv = inventory(holder);
            return inv == null ? 0 : count(RoundNumbers.round(round), inv);
        }

        // RadialMenu.open's type: what the first magazine has with the holder's inventory
        public static int loadedRound(Body holder, int hand) {
            ItemStack stack = stack(holder, hand);
            IMagazine<?> mag = primary(stack);
            Object t = mag == null ? null : mag.getType(stack, inventory(holder));
            return t instanceof BulletConfig b ? RoundNumbers.number(b) : 0;
        }

        // RadialMenu.statsFor's reads of the gun, in its order, under its catch
        public static boolean choiceStats(Body holder, int hand, float[] out) {
            ItemStack stack = stack(holder, hand);
            if (stack == null || !(stack.getItem() instanceof ItemGunBaseNT gun) || gun.getConfigCount() == 0) return false;
            try {
                GunConfig cfg = gun.getConfig(stack, 0);
                Receiver rec = cfg.getReceivers(stack)[0];
                out[NtmGunHud.C_WEAR] = ItemGunBaseNT.getWear(stack, 0);
                out[NtmGunHud.C_DURABILITY] = cfg.getDurability(stack);
                out[NtmGunHud.C_BASE_DAMAGE] = rec.getBaseDamage(stack);
                out[NtmGunHud.C_SPLIT] = rec.getSplitProjectiles(stack);
                return true;
            } catch (RuntimeException e) {
                // a gun without receivers: no numbers
                return false;
            }
        }

        // RadialMenu.statsFor's reads of a round
        public static void roundStats(int round, float[] out) {
            BulletConfig b = RoundNumbers.round(round);
            out[NtmGunHud.S_DAMAGE_MULT] = b.damageMult;
            out[NtmGunHud.S_PROJECTILES_MIN] = b.projectilesMin;
            out[NtmGunHud.S_PROJECTILES_MAX] = b.projectilesMax;
            out[NtmGunHud.S_HEADSHOT_MULT] = b.headshotMult;
            out[NtmGunHud.S_THRESHOLD_NEGATION] = b.armorThresholdNegation;
            out[NtmGunHud.S_ARMOR_PIERCING] = b.armorPiercingPercent;
        }
    }
}
