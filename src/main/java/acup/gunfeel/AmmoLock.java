package acup.gunfeel;

import java.util.List;

import com.hbm.handler.KeybindType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineBelt;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

// Ammo on a gun, kept on the gun itself:
// - lock (key tap, AmmoLockPayload): it keeps the ammo type it has, also once empty, and loads no other
// - choice (key held: the radial menu, AmmoSelectPayload): the type it loads when empty / a belt feeds while there is any;
//   choosing unloads the magazine and reloads with the new type
// - reload (MixinAmmoLock): rounds are taken from the inventory, then ammo bags, then infinite bags; the gun notes
//   whether any came from a bag, and an unload puts them back there first
// - the universal ammo bag (UniversalBag) in the inventory: every ammo without end, nothing taken, nothing given back
public final class AmmoLock {
    public static final String KEY = "gunfeel_ammolock";
    public static final String NEXT = "gunfeel_ammonext"; // chosen type id + 1, 0 = none
    public static final String FROM_BAG = "gunfeel_frombag"; // + magazine index: some of its rounds came from a bag
    public static final int INFINITE = AmmoLockBase.INFINITE;
    // the gun a magazine is looking for ammo for (MixinAmmoLock: set where the search starts)
    public static final ThreadLocal<ItemStack> STACK = new ThreadLocal<>();

    private AmmoLock() {
    }

    public static boolean locked(ItemStack stack) {
        // only a gun with a magazine: NTM's power armour melee controller is a "gun" with none
        return stack != null && stack.getItem() instanceof GunBaseNTItem && GunBaseNTItem.getValueInt(stack, KEY) != 0 && primary(stack) != null;
    }

    public static BulletConfig chosen(ItemStack stack) {
        int id = GunBaseNTItem.getValueInt(stack, NEXT) - 1;
        return id >= 0 && id < BulletConfig.configs.size() ? BulletConfig.configs.get(id) : null;
    }

    // the magazine the menu and the choice are about: the first one of the gun
    public static Magazine<?> primary(ItemStack stack) {
        if (!(stack.getItem() instanceof GunBaseNTItem gun) || gun.getConfigCount() == 0) return null;
        Receiver[] receivers = NtmApi.receivers(gun.getConfig(stack, 0), stack);
        return receivers == null || receivers.length == 0 ? null : receivers[0].getMagazine(stack);
    }

    public static List<BulletConfig> accepted(Magazine<?> mag) {
        if (mag instanceof MagazineSingleTypeBase s) return s.acceptedBullets;
        if (mag instanceof MagazineBelt b) return b.acceptedBullets;
        return List.of();
    }

    // rounds of that ammo (items) in the inventory and its ammo bags; INFINITE when an infinite bag holds it or the
    // universal bag is there (core)
    public static int count(BulletConfig type, Container inv) {
        return AmmoLockBase.count(type, inv);
    }

    // the type an empty magazine loads: a locked gun its own, else the menu's choice while there is any, else the first
    // found as NTM does (core: AmmoLockBase.pick)
    public static BulletConfig pick(List<BulletConfig> accepted, BulletConfig current, ItemStack gun, Container inv) {
        return (BulletConfig) AmmoLockBase.pick(accepted, current, gun, inv);
    }

    // what a magazine with rounds in it goes on loading out of the universal bag, null without one (core)
    public static BulletConfig topUp(MagazineSingleTypeBase mag, ItemStack gun, Container inv) {
        return (BulletConfig) AmmoLockBase.topUp(mag.acceptedBullets, mag.getType(gun, null), inv);
    }

    // the universal bag feeds this belt (core)
    public static boolean endless(MagazineBelt mag, ItemStack gun, Container inv) {
        return inv != null && AmmoLockBase.universal(inv) && count(mag.getFirstConfig(gun, inv), inv) == INFINITE;
    }

    // what a belt may feed: on a locked gun only the type it fed (core)
    @SuppressWarnings("unchecked")
    public static List<BulletConfig> belt(MagazineBelt mag, ItemStack stack) {
        return (List<BulletConfig>) AmmoLockBase.belt(mag.acceptedBullets, stack);
    }

    // NTM's standardReload in our order (inventory, bags, infinite bags); false = left to NTM (no inventory) (core)
    public static boolean reload(MagazineSingleTypeBase mag, ItemStack gun, Container inv, int loadLimit) {
        return AmmoLockBase.reload(mag, gun, inv, loadLimit);
    }

    // the server: the held gun's lock on or off
    public static void toggle(ServerPlayer player) {
        AmmoLockBase.toggle(player, SELECTION);
    }

    // the server: the radial menu chose `id` for the held gun: unload the magazine, reload with it (a locked gun stays
    // locked, now on that type)
    public static void select(ServerPlayer player, int id) {
        AmmoLockBase.select(player, id, SELECTION);
    }

    private static final Selection SELECTION = new Selection();

    private static final class Selection implements AmmoLockBase.Toggle {
        @Override public Object mainHand(Object player) { return ((ServerPlayer) player).getMainHandItem(); }
        @Override public Object gun(Object stack) { return ((ItemStack) stack).getItem() instanceof GunBaseNTItem gun ? gun : null; }
        @Override public int roundCount() { return BulletConfig.configs.size(); }
        @Override public int configCount(Object gun) { return ((GunBaseNTItem) gun).getConfigCount(); }
        @Override public boolean idle(Object stack, int config) { return GunBaseNTItem.getState((ItemStack) stack, config) == GunBaseNTItem.GunState.IDLE; }
        @Override public Object primary(Object stack) { return AmmoLock.primary((ItemStack) stack); }
        @Override public Object round(int id) { return BulletConfig.configs.get(id); }
        @Override public List<?> accepted(Object mag) { return AmmoLock.accepted((Magazine<?>) mag); }
        @Override public int count(Object target, Object player) { return AmmoLock.count((BulletConfig) target, ((ServerPlayer) player).getInventory()); }
        @Override public void next(Object stack, int id) { GunBaseNTItem.setValueInt((ItemStack) stack, NEXT, id); }
        @Override public boolean grenades(Object mag) { return mag instanceof acup.gunfeel.gl54.GrenadeMagazine; }
        @Override public boolean belt(Object mag) { return mag instanceof MagazineBelt; }
        @Override public void beltType(Object stack, int id) { MagazineBelt.setMagType((ItemStack) stack, id); }
        @Override public Object single(Object mag) { return mag instanceof MagazineSingleTypeBase ? mag : null; }
        @Override public Object type(Object single, Object stack) { return ((MagazineSingleTypeBase) single).getType((ItemStack) stack, null); }
        @Override public int amount(Object single, Object stack) { return ((MagazineSingleTypeBase) single).getAmount((ItemStack) stack, null); }
        @Override public int capacity(Object single, Object stack) { return ((MagazineSingleTypeBase) single).getCapacity((ItemStack) stack); }
        @Override public boolean fromBag(Object stack, Object single) { return GunBaseNTItem.getValueInt((ItemStack) stack, FROM_BAG + ((MagazineSingleTypeBase) single).index) != 0; }
        @Override public void unload(Object player, Object current, int rounds, boolean fromBag) { AmmoLock.unload((ServerPlayer) player, (BulletConfig) current, rounds, fromBag); }
        @Override public void amount(Object single, Object stack, int rounds) { ((MagazineSingleTypeBase) single).setAmount((ItemStack) stack, rounds); }
        @Override public void type(Object single, Object stack, Object target) { ((MagazineSingleTypeBase) single).setType((ItemStack) stack, (BulletConfig) target); }
        @Override public boolean locked(Object stack) { return AmmoLock.locked((ItemStack) stack); }

        @Override
        public List<?> magazines(Object stack, int config) {
            ItemStack s = (ItemStack) stack;
            Receiver[] receivers = NtmApi.receivers(((GunBaseNTItem) s.getItem()).getConfig(s, config), s);
            if (receivers == null) return List.of();
            List<Magazine<?>> out = new java.util.ArrayList<>(receivers.length);
            for (Receiver r : receivers) {
                Magazine<?> mag = r.getMagazine(s);
                if (mag != null) out.add(mag);
            }
            return out;
        }

        @Override public void beltType(Object mag, Object stack, Object player) { ((MagazineBelt) mag).getType((ItemStack) stack, ((ServerPlayer) player).getInventory()); }
        @Override public Object icon(Object mag, Object stack, Object player) { return NtmApi.hudIcon((Magazine<?>) mag, (ItemStack) stack, (ServerPlayer) player); }
        @Override public void lock(Object stack, boolean on) { GunBaseNTItem.setValueInt((ItemStack) stack, KEY, on ? 1 : 0); }

        @Override
        public void tell(Object player, boolean on, Object icon) {
            ItemStack i = (ItemStack) icon;
            //? if >=26 {
            ((ServerPlayer) player).sendOverlayMessage(on
                    ? Component.translatable("message.ntmgunfeel.ammo_locked", i == null || i.isEmpty() ? Component.literal("?") : i.getHoverName())
                    : Component.translatable("message.ntmgunfeel.ammo_unlocked"));
            //?} else {
            /*((ServerPlayer) player).displayClientMessage(on
                    ? Component.translatable("message.ntmgunfeel.ammo_locked", i == null || i.isEmpty() ? Component.literal("?") : i.getHoverName())
                    : Component.translatable("message.ntmgunfeel.ammo_unlocked"), true);
            *///?}
        }

        @Override public void reload(Object gun, Object player, Object stack, boolean down) { NtmApi.key((GunBaseNTItem) gun, (ServerPlayer) player, (ItemStack) stack, KeybindType.RELOAD, down); }
    }

    // rounds back as items: none while an infinite bag holds that ammo; taken from a bag: into the bags holding it
    // first, then the inventory; what does not fit drops (core)
    private static void unload(ServerPlayer player, BulletConfig type, int rounds, boolean fromBag) {
        AmmoLockBase.unload(player, type, rounds, fromBag);
    }

    /** AmmoLockBase's shelf: each method the one call the old AmmoLock made there */
    public static final class Shelf implements acup.gunfeel.host.AmmoShelf {
        @Override public boolean locked(Object gun) { return AmmoLock.locked((ItemStack) gun); }
        @Override public Object chosen(Object gun) { return AmmoLock.chosen((ItemStack) gun); }
        @Override public void unchoose(Object gun) { GunBaseNTItem.setValueInt((ItemStack) gun, NEXT, 0); }

        @Override
        public boolean fromBag(Object gun, Object mag) {
            return GunBaseNTItem.getValueInt((ItemStack) gun, FROM_BAG + ((MagazineSingleTypeBase) mag).index) != 0;
        }

        @Override
        public void setFromBag(Object gun, Object mag, boolean on) {
            GunBaseNTItem.setValueInt((ItemStack) gun, FROM_BAG + ((MagazineSingleTypeBase) mag).index, on ? 1 : 0);
        }

        @Override
        public Object beltType(Object gun) {
            int id = MagazineBelt.getMagType((ItemStack) gun);
            return id >= 0 && id < BulletConfig.configs.size() ? BulletConfig.configs.get(id) : null;
        }

        @Override public List<?> accepted(Object mag) { return AmmoLock.accepted((Magazine<?>) mag); }
        @Override public int getAmount(Object mag, Object gun) { return ((MagazineSingleTypeBase) mag).getAmount((ItemStack) gun, null); }
        @Override public void setAmount(Object mag, Object gun, int n) { ((MagazineSingleTypeBase) mag).setAmount((ItemStack) gun, n); }
        @Override public Object getType(Object mag, Object gun) { return ((MagazineSingleTypeBase) mag).getType((ItemStack) gun, null); }
        @Override public void setType(Object mag, Object gun, Object round) { ((MagazineSingleTypeBase) mag).setType((ItemStack) gun, (BulletConfig) round); }
        @Override public int getCapacity(Object mag, Object gun) { return ((MagazineSingleTypeBase) mag).getCapacity((ItemStack) gun); }
        @Override public int capacity(Object mag) { return ((MagazineSingleTypeBase) mag).capacity; }
        @Override public int ammoReloadCount(Object round) { return ((BulletConfig) round).ammoReloadCount; }
        @Override public boolean matchesAmmo(Object round, Object stack) { return ((BulletConfig) round).matchesAmmo((ItemStack) stack); }

        @Override
        public int ownCount(Object round, Object inv) {
            return round instanceof acup.gunfeel.gl54.GrenadeType g ? g.count((Container) inv) : NOT_OWN;
        }

        @Override public int getContainerSize(Object container) { return ((Container) container).getContainerSize(); }
        @Override public Object getItem(Object container, int i) { return ((Container) container).getItem(i); }
        @Override public void removeItem(Object container, int i, int n) { ((Container) container).removeItem(i, n); }
        @Override public boolean isEmpty(Object stack) { return ((ItemStack) stack).isEmpty(); }
        @Override public int getCount(Object stack) { return ((ItemStack) stack).getCount(); }
        @Override public Object ammoBag(Object stack) { return NtmApi.ammoBag((ItemStack) stack); }
        @Override public boolean isInfiniteBag(Object stack) { return NtmApi.infiniteBag((ItemStack) stack); }
        @Override public boolean universal(Object inv) { return UniversalBag.in((Container) inv); }
        @Override public boolean hasItem(Object round) { return ((BulletConfig) round).ammoItem != null; }
        @Override public Object ammoStack(Object round) { return ((BulletConfig) round).ammoStack(); }
        @Override public Object copyWithCount(Object stack, int n) { return ((ItemStack) stack).copyWithCount(n); }
        @Override public void shrink(Object stack, int n) { ((ItemStack) stack).shrink(n); }
        @Override public boolean isSameItemSameComponents(Object a, Object b) { return ItemStack.isSameItemSameComponents((ItemStack) a, (ItemStack) b); }
        @Override public int getMaxStackSize(Object container, Object stack) { return ((Container) container).getMaxStackSize((ItemStack) stack); }
        @Override public void setItem(Object container, int j, Object stack) { ((Container) container).setItem(j, (ItemStack) stack); }
        @Override public void add(Object inv, Object stack) { ((net.minecraft.world.entity.player.Inventory) inv).add((ItemStack) stack); }
        @Override public void drop(Object player, Object stack) { ((ServerPlayer) player).drop((ItemStack) stack, false); }
        @Override public Object inventory(Object player) { return ((ServerPlayer) player).getInventory(); }
    }

    /** NtmGunHud's reads of the ammo menu (NtmGunHudPort): RadialMenu's reads as they were, on the holder's hand */
    public static final class Reads {
        private Reads() {
        }

        private static ItemStack stack(acup.gunfeel.host.Body holder, int hand) {
            if (!(EntityBody.entity(holder) instanceof net.minecraft.world.entity.LivingEntity l)) return ItemStack.EMPTY;
            return hand == acup.gunfeel.host.Body.MAIN_HAND ? l.getMainHandItem() : l.getOffhandItem();
        }

        // a player's inventory; none for a mob
        private static Container inventory(acup.gunfeel.host.Body holder) {
            return EntityBody.entity(holder) instanceof net.minecraft.world.entity.player.Player p ? p.getInventory() : null;
        }

        // RadialMenu.choices' magazine and its rounds
        public static int menuRounds(acup.gunfeel.host.Body holder, int hand, int[] out) {
            Magazine<?> mag = primary(stack(holder, hand));
            if (mag == null) return -1;
            if (mag instanceof acup.gunfeel.gl54.GrenadeMagazine) return acup.gunfeel.host.NtmGunHud.ROUNDS_GL54;
            List<BulletConfig> accepted = accepted(mag);
            int n = accepted.size();
            for (int i = 0; i < n && i < out.length; i++) out[i] = RoundNumbers.number(accepted.get(i));
            return n;
        }

        // RadialMenu.choices' count
        public static int reserve(acup.gunfeel.host.Body holder, int round) {
            Container inv = inventory(holder);
            return inv == null ? 0 : count(RoundNumbers.round(round), inv);
        }

        // RadialMenu.open's type: what the first magazine has with the holder's inventory
        public static int loadedRound(acup.gunfeel.host.Body holder, int hand) {
            ItemStack stack = stack(holder, hand);
            Magazine<?> mag = primary(stack);
            Object t = mag == null ? null : mag.getType(stack, inventory(holder));
            return t instanceof BulletConfig b ? RoundNumbers.number(b) : 0;
        }

        // RadialMenu.statsFor's reads of the gun, in its order, under its catch
        public static boolean choiceStats(acup.gunfeel.host.Body holder, int hand, float[] out) {
            ItemStack stack = stack(holder, hand);
            if (!(stack.getItem() instanceof GunBaseNTItem gun) || gun.getConfigCount() == 0) return false;
            try {
                GunConfig cfg = gun.getConfig(stack, 0);
                Receiver rec = NtmApi.receivers(cfg, stack)[0];
                out[acup.gunfeel.host.NtmGunHud.C_WEAR] = GunBaseNTItem.getWear(stack, 0);
                out[acup.gunfeel.host.NtmGunHud.C_DURABILITY] = cfg.getDurability(stack);
                out[acup.gunfeel.host.NtmGunHud.C_BASE_DAMAGE] = rec.getBaseDamage(stack);
                out[acup.gunfeel.host.NtmGunHud.C_SPLIT] = rec.getSplitProjectiles(stack);
                return true;
            } catch (RuntimeException e) {
                // a gun without receivers: no numbers
                return false;
            }
        }

        // RadialMenu.statsFor's reads of a round
        public static void roundStats(int round, float[] out) {
            BulletConfig b = RoundNumbers.round(round);
            out[acup.gunfeel.host.NtmGunHud.S_DAMAGE_MULT] = b.damageMult;
            out[acup.gunfeel.host.NtmGunHud.S_PROJECTILES_MIN] = b.projectilesMin;
            out[acup.gunfeel.host.NtmGunHud.S_PROJECTILES_MAX] = b.projectilesMax;
            out[acup.gunfeel.host.NtmGunHud.S_HEADSHOT_MULT] = b.headshotMult;
            out[acup.gunfeel.host.NtmGunHud.S_THRESHOLD_NEGATION] = b.armorThresholdNegation;
            out[acup.gunfeel.host.NtmGunHud.S_ARMOR_PIERCING] = b.armorPiercingPercent;
        }
    }

}
