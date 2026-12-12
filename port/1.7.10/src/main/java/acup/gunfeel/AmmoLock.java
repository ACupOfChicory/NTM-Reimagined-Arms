package acup.gunfeel;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.items.ModItems;
import com.hbm.items.tool.ItemAmmoBag.InventoryAmmoBag;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.IMagazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;

import acup.gunfeel.host.AmmoShelf;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmGunHud;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;

// Ammo on a gun, kept on the gun itself (26.2: AmmoLock): the lock, the menu's choice, whether rounds came from a bag.
// STUB: what the HUD and the menu read of it is whole ({@link Reads}, {@link #count}, {@link #locked}); the server's side
// (toggle, select, the reload's order, the wired AmmoShelf) is the server part's, whose class takes this one's place.
public final class AmmoLock {
    public static final String KEY = "gunfeel_ammolock";
    public static final String NEXT = "gunfeel_ammonext"; // chosen type id + 1, 0 = none
    public static final String FROM_BAG = "gunfeel_frombag"; // + magazine index: some of its rounds came from a bag
    public static final int INFINITE = AmmoLockBase.INFINITE;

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
        return List.of();
    }

    // rounds of that ammo (items) in the inventory and its ammo bags; INFINITE when an infinite bag holds it (core)
    public static int count(@Nullable BulletConfig type, @Nullable IInventory inv) {
        return AmmoLockBase.count(type, inv, SHELF);
    }

    // the server: the held gun's lock on or off (the server part's)
    public static void toggle(EntityPlayerMP player) {
    }

    // the server: the radial menu chose `id` for the held gun (the server part's)
    public static void select(EntityPlayerMP player, int id) {
    }

    private static final AmmoShelf SHELF = new Counting();

    /** AmmoLockBase.count's shelf: only its reads */
    private static final class Counting implements AmmoShelf {
        private static UnsupportedOperationException none() {
            return new UnsupportedOperationException("the server part's AmmoShelf");
        }

        @Override public boolean matchesAmmo(Object round, Object stack) {
            BulletConfig b = (BulletConfig) round;
            return b.ammo != null && b.ammo.matchesRecipe((ItemStack) stack, true);
        }
        // the GL-54 (gl54.GrenadeType) is not here
        @Override public int ownCount(Object round, Object inv) { return NOT_OWN; }
        @Override public int getContainerSize(Object container) { return ((IInventory) container).getSizeInventory(); }
        @Override public Object getItem(Object container, int i) { return ((IInventory) container).getStackInSlot(i); }
        // (1.7.10: an empty slot is null)
        @Override public boolean isEmpty(Object stack) { return stack == null || ((ItemStack) stack).getItem() == null || ((ItemStack) stack).stackSize <= 0; }
        @Override public int getCount(Object stack) { return ((ItemStack) stack).stackSize; }
        @Override public @Nullable Object ammoBag(Object stack) {
            ItemStack s = (ItemStack) stack;
            return s.getItem() == ModItems.ammo_bag || s.getItem() == ModItems.ammo_bag_infinite ? new InventoryAmmoBag(s) : null;
        }
        @Override public boolean isInfiniteBag(Object stack) { return ((ItemStack) stack).getItem() == ModItems.ammo_bag_infinite; }

        @Override public boolean locked(@Nullable Object gun) { throw none(); }
        @Override public @Nullable Object chosen(Object gun) { throw none(); }
        @Override public void unchoose(Object gun) { throw none(); }
        @Override public boolean fromBag(Object gun, Object mag) { throw none(); }
        @Override public void setFromBag(Object gun, Object mag, boolean on) { throw none(); }
        @Override public @Nullable Object beltType(Object gun) { throw none(); }
        @Override public List<?> accepted(Object mag) { throw none(); }
        @Override public int getAmount(Object mag, Object gun) { throw none(); }
        @Override public void setAmount(Object mag, Object gun, int n) { throw none(); }
        @Override public @Nullable Object getType(Object mag, Object gun) { throw none(); }
        @Override public void setType(Object mag, Object gun, Object round) { throw none(); }
        @Override public int getCapacity(Object mag, Object gun) { throw none(); }
        @Override public int capacity(Object mag) { throw none(); }
        @Override public int ammoReloadCount(Object round) { throw none(); }
        @Override public void removeItem(Object container, int i, int n) { throw none(); }
        @Override public @Nullable Object ammoStack(Object round) { throw none(); }
        @Override public Object copyWithCount(Object stack, int n) { throw none(); }
        @Override public void shrink(Object stack, int n) { throw none(); }
        @Override public boolean isSameItemSameComponents(Object a, Object b) { throw none(); }
        @Override public int getMaxStackSize(Object container, Object stack) { throw none(); }
        @Override public void setItem(Object container, int j, Object stack) { throw none(); }
        @Override public void add(Object inv, Object stack) { throw none(); }
        @Override public void drop(Object player, Object stack) { throw none(); }
        @Override public Object inventory(Object player) { throw none(); }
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
