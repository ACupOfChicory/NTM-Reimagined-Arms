package acup.gunfeel.gl54;

import java.util.List;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase;
import com.hbm.particle.casing.Casing;

import acup.gunfeel.AmmoLock;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

// The GL-54's magazine: the magazine is the ammunition. The gun holds the grenades of the magazine in it and the one in the
// barrel (GunMag); a reload swaps the magazine for the fullest one of the wanted kind from the inventory (at the end of the
// begin phase of NTM's reload, so a reload cut short loses nothing); the barrel's grenade stays: 8 + 1 = 9, and an empty gun
// is cocked and the first fed in: 8. The old magazine goes to the inventory; one not fired out pours into the fullest
// unfinished one of its kind first (MagLogic). Semi-automatic: after a shot the next grenade is fed into the barrel.
// getType is the barrel's grenade (the one NTM fires, Lego.doStandardFire).
public final class GrenadeMagazine extends MagazineSingleTypeBase {
    public GrenadeMagazine() {
        super(0, Gl54Ammo.CAPACITY);
    }

    public static GunMag gun(ItemStack stack) {
        GunMag g = stack == null ? null : stack.get(Gl54Items.GUN_MAG.get());
        return g == null ? GunMag.NONE : g;
    }

    static void set(ItemStack stack, GunMag g) {
        stack.set(Gl54Items.GUN_MAG.get(), g);
    }

    // ---- what the gun holds ----

    @Override
    public int getAmount(ItemStack stack, Container inventory) {
        return gun(stack).count();
    }

    @Override
    public void setAmount(ItemStack stack, int amount) {
        // filled up or cut down (the dev stand, a mob): missing grenades are HE (core: MagReload.setAmount)
        MagReload.setAmount(stack, amount);
    }

    // the grenade that fires: the barrel's
    @Override
    public BulletConfig getType(ItemStack stack, Container inventory) {
        String next = gun(stack).next();
        return next.isEmpty() ? null : Gl54Ammo.type(next);
    }

    @Override
    public void setType(ItemStack stack, BulletConfig type) {
        // the kind is in the grenades themselves
    }

    @Override
    public void initNewType(ItemStack stack, Container inventory) {
    }

    @Override
    //? if >=26 {
    public void consumeAmmo(ItemStack stack, Container inventory, int amount) {
        if (!com.hbm.items.armor.ArmorSuitEffects.spendsRound(inventory)) return;
    //?} else {
    /*public void useUpAmmo(ItemStack stack, Container inventory, int amount) {
        if (!Magazine.shouldUseUpTrenchie(inventory)) return;
    *///?}
        GunMag g = gun(stack);
        for (int i = 0; i < amount; i++) g = g.afterShot();
        set(stack, g);
    }

    @Override
    public Casing getCasing(ItemStack stack, Container inventory) {
        BulletConfig t = getType(stack, inventory);
        return (t != null ? t : Gl54Ammo.he()).casing;
    }

    // the magazine in the gun as an item (the HUD's icon, the lock's message); the one in the gun with nothing left: the empty one
    @Override
    //? if >=26 {
    public ItemStack getIconForHud(ItemStack stack, Player player) {
    //?} else {
    /*public ItemStack getIconForHUD(ItemStack stack, Player player) {
    *///?}
        return Gl54Items.magazine(new MagContents(gun(stack).mag()));
    }

    @Override
    //? if >=26 {
    public String getAmmoStateForHud(ItemStack stack, Player player) {
    //?} else {
    /*public String reportAmmoStateForHUD(ItemStack stack, Player player) {
    *///?}
        return gun(stack).hudText(getCapacity(stack));
    }

    // ---- what a reload does ----

    // what R would load: exactly the contents the wheel chose or the gun last took, as a list of grenades in fire order; with none
    // of those about, the fullest magazine there is (MagLogic.wantedContents)
    public List<String> wanted(ItemStack stack, Container inv) {
        return MagReload.wanted(stack, inv);
    }

    // the kind of the first grenade wanted (NTM asks for a config; the HUD and the wheel use `wanted`)
    @Override
    public BulletConfig getFirstConfig(ItemStack stack, Container inventory) {
        if (inventory == null) return null;
        List<String> w = wanted(stack, inventory);
        return w.isEmpty() ? null : Gl54Ammo.typeOrNull(w.get(0));
    }

    // would a swap change anything; right after one the decider asks once more and must hear no (fresh)
    @Override
    public boolean canReload(ItemStack stack, Container inventory) {
        return MagReload.canReload(this, stack, inventory);
    }

    // the swap (core: MagReload.reloadAction): a mob gets a full magazine of HE, a player the fullest of the wanted kind; the
    // old one is poured into the fullest unfinished one of its kind or given back, to the floor when there is no room
    @Override
    public void reloadAction(ItemStack stack, Container inventory) {
        MagReload.reloadAction(this, stack, inventory);
    }

    @Override
    public void standardReload(ItemStack stack, Container inventory, int loadLimit) {
        reloadAction(stack, inventory);
    }

    @Override
    public void setAmountAfterReload(ItemStack stack, int amount) {
        GunMag g = gun(stack);
        if (g.fresh()) set(stack, g.withFresh(false));
        super.setAmountAfterReload(stack, amount);
    }

    // the wheel picked magazines with these contents: R loads them. True when the gun's magazine is another, so a reload follows
    public boolean choose(ItemStack stack, List<String> contents) {
        GunMag g = gun(stack);
        set(stack, g.withWant(contents));
        return g.swapsFor(contents);
    }

    // the server: the wheel chose these contents for the held gun (a magazine with exactly them has to be in the inventory)
    public static void select(net.minecraft.server.level.ServerPlayer player, List<String> contents) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof com.hbm.items.weapon.sedna.GunBaseNTItem gun) || !MagLogic.selectable(contents)) return;
        var mag = AmmoLock.primary(stack);
        if (!(mag instanceof GrenadeMagazine grenades)) return;
        for (int c = 0; c < gun.getConfigCount(); c++) if (com.hbm.items.weapon.sedna.GunBaseNTItem.getState(stack, c) != com.hbm.items.weapon.sedna.GunBaseNTItem.GunState.IDLE) return;
        if (MagLogic.exact(GrenadeType.magazines(player.getInventory()), contents) < 0) return;
        if (grenades.choose(stack, contents)) {
            gun.handleKeybind(player, player.getInventory(), stack, com.hbm.handler.KeybindType.RELOAD, true);
            gun.handleKeybind(player, player.getInventory(), stack, com.hbm.handler.KeybindType.RELOAD, false);
        }
    }

    /** MagReload's shelf: each method the one call GrenadeMagazine and GrenadeType made there */
    public static final class Shelf implements acup.gunfeel.host.MagShelf {
        @Override public GunMag gunMag(Object gun) { return gun((ItemStack) gun); }
        @Override public void setGunMag(Object gun, GunMag g) { set((ItemStack) gun, g); }
        @Override public boolean locked(Object gun) { return AmmoLock.locked((ItemStack) gun); }
        @Override public int getCapacity(Object mag, Object gun) { return ((GrenadeMagazine) mag).getCapacity((ItemStack) gun); }
        @Override public int getContainerSize(Object inv) { return ((Container) inv).getContainerSize(); }
        @Override public Object getItem(Object inv, int i) { return ((Container) inv).getItem(i); }
        @Override public List<String> rounds(Object stack) { return MagItem.contents((ItemStack) stack).rounds(); }

        @Override
        public Object grenade(String kind) {
            var h = Gl54Items.GRENADES.get(kind);
            return h == null ? null : new ItemStack(h.get());
        }

        @Override public String kind(Object stack) { return ((ItemStack) stack).getItem() instanceof GrenadeItem g ? g.kind : null; }
        @Override public boolean universal(Object inv) { return acup.gunfeel.UniversalBag.in((Container) inv); }
        @Override public boolean emptyMagazine(Object stack) { return ((ItemStack) stack).getItem() == Gl54Items.MAG_EMPTY.get(); }
        @Override public void setItem(Object inv, int slot, Object stack) { ((Container) inv).setItem(slot, (ItemStack) stack); }

        @Override
        public List<String> contents(Object stack) {
            ItemStack s = (ItemStack) stack;
            MagContents c = s.getItem() == Gl54Items.MAG.get() ? s.get(Gl54Items.MAG_CONTENTS.get()) : null;
            return c == null ? null : c.rounds();
        }

        @Override public int getCount(Object stack) { return ((ItemStack) stack).getCount(); }
        @Override public void removeItem(Object inv, int slot, int n) { ((Container) inv).removeItem(slot, n); }
        @Override public void shrink(Object stack, int n) { ((ItemStack) stack).shrink(n); }
        @Override public void setContents(Object stack, List<String> rounds) { ((ItemStack) stack).set(Gl54Items.MAG_CONTENTS.get(), new MagContents(rounds)); }
        @Override public Object magazine(List<String> rounds) { return Gl54Items.magazine(new MagContents(rounds)); }
        @Override public boolean isEmpty(Object stack) { return ((ItemStack) stack).isEmpty(); }
        @Override public boolean isPlayerInventory(Object inv) { return inv instanceof Inventory; }
        @Override public void add(Object inv, Object stack) { ((Inventory) inv).add((ItemStack) stack); }
        @Override public void drop(Object inv, Object stack) { ((Inventory) inv).player.drop((ItemStack) stack, false); }
        @Override public boolean isSimpleContainer(Object inv) { return inv instanceof net.minecraft.world.SimpleContainer; }
        @Override public void addItem(Object inv, Object stack) { ((net.minecraft.world.SimpleContainer) inv).addItem((ItemStack) stack); }
    }
}
