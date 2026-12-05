package acup.gunfeel;

import java.util.AbstractList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

// HEAD's select body; local NTM types forward the actual reads and writes to the recording shelf.
final class AmmoSelectOld {
    private static AmmoLockBase.Selection p;
    private static final String NEXT = "gunfeel_ammonext", FROM_BAG = "gunfeel_frombag";
    private static final Map<Object, BulletConfig> rounds = new IdentityHashMap<>();
    private static IMagazine<?> magazine;

    static void select(Object player, int id, AmmoLockBase.Selection shelf) {
        p = shelf;
        rounds.clear();
        select(new ServerPlayer(player), id);
    }

    public static void select(ServerPlayer player, int id) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof ItemGunBaseNT gun) || id < 0 || id >= BulletConfig.configs.size()) return;
        for (int c = 0; c < gun.getConfigCount(); c++) if (ItemGunBaseNT.getState(stack, c) != ItemGunBaseNT.GunState.IDLE) return;
        IMagazine<?> mag = primary(stack);
        BulletConfig target = BulletConfig.configs.get(id);
        if (mag == null || !accepted(mag).contains(target) || count(target, player.getInventory()) == 0) return;
        ItemGunBaseNT.setValueInt(stack, NEXT, id + 1);
        // the GL-54's wheel sends magazines' contents (Gl54SelectPayload), not a config
        if (mag instanceof GrenadeMagazine) return;
        if (mag instanceof MagazineBelt) {
            MagazineBelt.setMagType(stack, id);
            return;
        }
        if (!(mag instanceof MagazineSingleTypeBase single)) return;
        BulletConfig current = single.getType(stack, null);
        int rounds = single.getAmount(stack, null);
        if (current == target && rounds >= single.getCapacity(stack)) return;
        if (current != target && rounds > 0) {
            unload(player, current, rounds, ItemGunBaseNT.getValueInt(stack, FROM_BAG + single.index) != 0);
            single.setAmount(stack, 0);
        }
        single.setType(stack, target);
        gun.handleKeybind(player, stack, EnumKeybind.RELOAD, true);
        gun.handleKeybind(player, stack, EnumKeybind.RELOAD, false);
    }

    private static BulletConfig round(Object value) {
        return value == null ? null : rounds.computeIfAbsent(value, BulletConfig::new);
    }
    private record ServerPlayer(Object value) {
        ItemStack getMainHandItem() { return new ItemStack(p.mainHand(value)); }
        Object getInventory() { return value; }
    }
    private record ItemStack(Object value) {
        Object getItem() {
            Object gun = p.gun(value);
            return gun == null ? null : new ItemGunBaseNT(gun);
        }
    }
    private record BulletConfig(Object value) {
        static final List<BulletConfig> configs = new AbstractList<>() {
            @Override public int size() { return p.roundCount(); }
            @Override public BulletConfig get(int id) { return round(p.round(id)); }
        };
    }
    private record ItemGunBaseNT(Object value) {
        enum GunState { IDLE, BUSY }
        int getConfigCount() { return p.configCount(value); }
        static GunState getState(ItemStack stack, int config) { return p.idle(stack.value, config) ? GunState.IDLE : GunState.BUSY; }
        static void setValueInt(ItemStack stack, String key, int id) { p.next(stack.value, id); }
        static int getValueInt(ItemStack stack, String key) { return p.fromBag(stack.value, magazine.value) ? 1 : 0; }
        void handleKeybind(ServerPlayer player, ItemStack stack, EnumKeybind key, boolean down) { p.reload(value, player.value, stack.value, down); }
    }
    private enum EnumKeybind { RELOAD }
    private static class IMagazine<T> {
        final Object value;
        IMagazine(Object value) { this.value = value; }
    }
    private static final class GrenadeMagazine extends IMagazine<Object> {
        GrenadeMagazine(Object value) { super(value); }
    }
    private static final class MagazineBelt extends IMagazine<Object> {
        MagazineBelt(Object value) { super(value); }
        static void setMagType(ItemStack stack, int id) { p.beltType(stack.value, id); }
    }
    private static final class MagazineSingleTypeBase extends IMagazine<Object> {
        final int index = 0;
        MagazineSingleTypeBase(Object value) { super(value); }
        BulletConfig getType(ItemStack stack, Object inv) { return round(p.type(value, stack.value)); }
        int getAmount(ItemStack stack, Object inv) { return p.amount(value, stack.value); }
        int getCapacity(ItemStack stack) { return p.capacity(value, stack.value); }
        void setAmount(ItemStack stack, int amount) { p.amount(value, stack.value, amount); }
        void setType(ItemStack stack, BulletConfig target) { p.type(value, stack.value, target.value); }
    }
    private static IMagazine<?> primary(ItemStack stack) {
        Object value = p.primary(stack.value);
        if (value == null) return null;
        // Runtime types in the old code were data, not calls of the game. The fixture supplies those same types.
        magazine = switch (((AmmoSelectTest.Shelf) p).kind) {
            case 0 -> new GrenadeMagazine(value);
            case 1 -> new MagazineBelt(value);
            case 2 -> new MagazineSingleTypeBase(value);
            default -> new IMagazine<>(value);
        };
        return magazine;
    }
    private static List<BulletConfig> accepted(IMagazine<?> mag) {
        List<?> accepted = p.accepted(mag.value);
        return new AbstractList<>() {
            @Override public int size() { return accepted.size(); }
            @Override public BulletConfig get(int index) { return round(accepted.get(index)); }
            @Override public boolean contains(Object target) { return accepted.contains(((BulletConfig) target).value); }
        };
    }
    private static int count(BulletConfig target, Object inv) { return p.count(target.value, inv); }
    private static void unload(ServerPlayer player, BulletConfig current, int amount, boolean fromBag) {
        p.unload(player.value, current == null ? null : current.value, amount, fromBag);
    }
}
