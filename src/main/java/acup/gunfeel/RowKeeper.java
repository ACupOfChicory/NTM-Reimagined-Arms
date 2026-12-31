package acup.gunfeel;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.jspecify.annotations.Nullable;

import com.hbm.inventory.container.WeaponTableMenu;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.mods.XWeaponModManager;

import acup.gunfeel.RowStore.Kept;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class RowKeeper {
    private static final int TABLE_GUN = 7;
    private static final String SAVED = "ntmgunfeel_row";
    // ticks: a creative player's cursor is known to their own game alone
    private static final int ON_CURSOR = 200;
    private static final Map<UUID, Integer> AWAY = new HashMap<>();
    static final Map<UUID, Integer> TOLD = new HashMap<>();

    private RowKeeper() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
            watch(player);
            say(player);
        });
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (e.getLevel() instanceof ServerLevel level && e.getEntity() instanceof ItemEntity item && marked(item.getItem())) {
                e.setCanceled(true);
                fallen(level.getServer(), item.getItem());
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer player)) return;
            boolean drawn = out(player);
            Kept kept = putAway(player);
            if (kept == null) return;
            if (drawn) TOLD.put(player.getUUID(), 20);
            unload(kept.gun);
            tell(player, kept);
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> {
            TOLD.remove(e.getEntity().getUUID());
            AWAY.remove(e.getEntity().getUUID());
            if (e.getEntity() instanceof ServerPlayer player && putAway(player) != null)
                PacketDistributor.sendToAllPlayers(new RowStackPayload(player.getUUID(), ItemStack.EMPTY));
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer player)) return;
            RowStore save = RowStore.of(server(player));
            for (ServerPlayer other : server(player).getPlayerList().getPlayers()) {
                Kept kept = save.kept.get(other.getUUID());
                if (kept == null) continue;
                if (other == player) {
                    open(save, player);
                    show(kept);
                    tell(player, kept);
                } else {
                    RowSkinPayload picture = picture(kept);
                    if (picture != null) PacketDistributor.sendToPlayer(player, picture);
                    PacketDistributor.sendToPlayer(player, look(other, kept));
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteract.class, e -> {
            if (e.getTarget() instanceof ItemFrame && marked(e.getItemStack())) e.setCanceled(true);
        });
        //? if >=26 {
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteract.class, e -> {
        //?} else {
        /*NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.EntityInteractSpecific.class, e -> {
        *///?}
            if (e.getTarget() instanceof ArmorStand && marked(e.getItemStack())) e.setCanceled(true);
        });
    }

    private static MinecraftServer server(ServerPlayer player) {
        return player.level().getServer();
    }

    private static void over(ServerPlayer player, Component says) {
        //? if >=26 {
        player.sendOverlayMessage(says);
        //?} else {
        /*player.displayClientMessage(says, true);
        *///?}
    }

    static boolean has(ServerPlayer player) {
        return RowStore.of(server(player)).kept.containsKey(player.getUUID());
    }

    private static long number(ItemStack stack) {
        StackRows.Mark mark = stack.get(StackRows.MARK.get());
        return mark == null ? 0 : mark.one();
    }

    private static void number(ItemStack stack, long one, String by) {
        StackRows.Mark mark = stack.get(StackRows.MARK.get());
        if (mark != null) stack.set(StackRows.MARK.get(), new StackRows.Mark(mark.id(), mark.level(), one, by));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (one == 0) tag.remove(SAVED);
            else tag.putLong(SAVED, one);
        });
    }

    // the mark is not saved with a player: after a crash the number alone is left of it
    private static boolean marked(ItemStack stack) {
        return stack.has(StackRows.MARK.get()) || stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(SAVED);
    }

    private static long fresh() {
        long one;
        do one = ThreadLocalRandom.current().nextLong(); while (one == 0);
        return one;
    }

    static void take(ServerPlayer player, ItemStack gun) {
        RowStore save = RowStore.of(server(player));
        Kept old = save.kept.get(player.getUUID());
        if (old != null) strip(player, old.gun);
        Kept kept = new Kept(gun.copy());
        kept.live = fresh();
        number(gun, kept.live, McApi.profileName(player.getGameProfile()));
        save.kept.put(player.getUUID(), kept);
        save.setDirty();
        open(save, player);
        show(kept);
        tell(player, kept);
        over(player, keys());
    }

    private static MutableComponent keys() {
        return Component.keybind("key.sneak").append(" + ").append(Component.keybind("key.swapOffhand"));
    }

    private static boolean out(ServerPlayer player) {
        Kept kept = RowStore.of(server(player)).kept.get(player.getUUID());
        return kept != null && kept.live != 0;
    }

    private static void say(ServerPlayer player) {
        Integer left = TOLD.get(player.getUUID());
        if (left == null || player.containerMenu != player.inventoryMenu) return;
        if (left > 0) {
            TOLD.put(player.getUUID(), left - 1);
            return;
        }
        TOLD.remove(player.getUUID());
        Component says = text(player);
        if (says != null) over(player, says);
    }

    static @Nullable Component text(ServerPlayer player) {
        Kept kept = RowStore.of(server(player)).kept.get(player.getUUID());
        RowFile.Row row = kept == null || kept.live != 0 ? null : StackRows.of(kept.gun);
        Map<String, String> says = RowFile.now().kept();
        if (row == null || says.isEmpty()) return null;
        String[] text = says.getOrDefault(player.clientInformation().language(), says.values().iterator().next()).replace("%s", row.name()).split("%k", 2);
        return Component.literal(text[0]).append(keys()).append(text.length > 1 ? text[1] : "");
    }

    static void strip(ServerPlayer player, ItemStack gun) {
        ItemStack[] mods = XWeaponModManager.getUpgradeItems(gun, 0);
        XWeaponModManager.uninstall((ServerLevel) player.level(), gun, 0);
        for (ItemStack mod : mods) if (mod != null && !mod.isEmpty()) player.getInventory().placeItemBackInInventory(mod.copy());
    }

    public static void key(ServerPlayer player) {
        Kept kept = RowStore.of(server(player)).kept.get(player.getUUID());
        if (kept == null || StackRows.of(kept.gun) == null || !player.isAlive() || player.isSpectator() || player.containerMenu != player.inventoryMenu) return;
        if (kept.live != 0) {
            putAway(player);
            tell(player, kept);
        } else {
            if (!player.getMainHandItem().isEmpty()) return;
            ItemStack gun = kept.gun.copy();
            kept.live = fresh();
            number(gun, kept.live, McApi.profileName(player.getGameProfile()));
            if (gun.getItem() instanceof GunBaseNTItem item) for (int i = 0; i < item.getConfigCount(); i++) {
                GunBaseNTItem.setState(gun, i, GunBaseNTItem.GunState.DRAWING);
                GunBaseNTItem.setTimer(gun, i, item.getConfig(gun, i).getDrawDuration(gun));
            }
            GunBaseNTItem.setIsEquipped(gun, false);
            GunBaseNTItem.setIsAiming(gun, false);
            player.setItemInHand(InteractionHand.MAIN_HAND, gun);
            tell(player, kept);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.8F, 0.9F);
    }

    static void watch(ServerPlayer player) {
        if (StackRows.all().isEmpty()) return;
        RowStore save = RowStore.of(server(player));
        Kept kept = save.kept.get(player.getUUID());
        ItemStack found = find(player, kept);
        if (found != null || kept == null || kept.live == 0) AWAY.remove(player.getUUID());
        if (kept == null || kept.live == 0) return;
        if (found != null) keep(save, kept, found);
        else {
            if (player.hasInfiniteMaterials() && player.containerMenu == player.inventoryMenu && AWAY.merge(player.getUUID(), 1, Integer::sum) < ON_CURSOR) return;
            AWAY.remove(player.getUUID());
            kept.live = 0;
            save.setDirty();
            TOLD.put(player.getUUID(), 0);
            tell(player, kept);
        }
    }

    private static @Nullable ItemStack find(ServerPlayer player, @Nullable Kept kept) {
        Inventory inventory = player.getInventory();
        AbstractContainerMenu menu = player.containerMenu;
        boolean table = menu instanceof WeaponTableMenu;
        ItemStack found = null;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack s = inventory.getItem(i);
            if (!marked(s)) continue;
            long one = number(s);
            if (found == null && lives(kept, one)) {
                found = s;
                continue;
            }
            inventory.setItem(i, ItemStack.EMPTY);
        }
        ItemStack carried = menu.getCarried();
        if (marked(carried)) {
            if (found == null && lives(kept, number(carried))) found = carried;
            if (found != carried) menu.setCarried(ItemStack.EMPTY);
        }
        if (menu != player.inventoryMenu) for (Slot slot : menu.slots) {
            ItemStack s = slot.getItem();
            if (slot.container == inventory || !marked(s)) continue;
            if (found == null && lives(kept, number(s))) {
                if (table && slot.index == TABLE_GUN) {
                    found = s;
                    continue;
                }
                kept.gun = s.copy();
            }
            slot.set(ItemStack.EMPTY);
        }
        return found;
    }

    private static boolean lives(@Nullable Kept kept, long one) {
        return kept != null && kept.live != 0 && kept.live == one;
    }

    private static void keep(RowStore save, Kept kept, ItemStack now) {
        if (ItemStack.matches(kept.gun, now)) return;
        boolean other = StackRows.level(kept.gun) != StackRows.level(now);
        kept.gun = now.copy();
        save.setDirty();
        if (other) show(kept);
    }

    private static void open(RowStore save, ServerPlayer player) {
        if (save.key != null) PacketDistributor.sendToPlayer(player, new RowKeyPayload(save.key));
    }

    static @Nullable RowSkinPayload picture(Kept kept) {
        RowFile.Level level = StackRows.level(kept.gun);
        byte[] png = level == null ? null : RowFile.now().pictures().get(level.texture());
        return png == null ? null : new RowSkinPayload(StackRows.of(kept.gun).id(), level.number(), png);
    }

    private static void show(Kept kept) {
        RowSkinPayload picture = picture(kept);
        if (picture != null) PacketDistributor.sendToAllPlayers(picture);
    }

    private static @Nullable Kept putAway(ServerPlayer player) {
        RowStore save = RowStore.of(server(player));
        Kept kept = save.kept.get(player.getUUID());
        if (kept == null) return null;
        if (kept.live != 0) {
            if (player.containerMenu != player.inventoryMenu) player.closeContainer();
            ItemStack found = find(player, kept);
            if (found != null) keep(save, kept, found);
            kept.live = 0;
            find(player, kept);
            save.setDirty();
        }
        return kept;
    }

    private static void fallen(MinecraftServer server, ItemStack stack) {
        RowStore save = RowStore.of(server);
        save.kept.forEach((who, kept) -> {
            if (!lives(kept, number(stack))) return;
            kept.gun = stack.copy();
            kept.live = 0;
            save.setDirty();
            TOLD.put(who, 0);
            ServerPlayer player = server.getPlayerList().getPlayer(who);
            if (player != null) tell(player, kept);
        });
    }

    private static void unload(ItemStack gun) {
        if (!(gun.getItem() instanceof GunBaseNTItem item)) return;
        for (int i = 0; i < item.getConfigCount(); i++)
            for (var receiver : NtmApi.receivers(item.getConfig(gun, i), gun)) {
                var magazine = receiver.getMagazine(gun);
                if (magazine != null) magazine.setAmount(gun, 0);
            }
    }

    private static RowStackPayload look(ServerPlayer player, Kept kept) {
        if (kept.live != 0) return new RowStackPayload(player.getUUID(), ItemStack.EMPTY);
        ItemStack gun = kept.gun.copy();
        number(gun, 0, "");
        return new RowStackPayload(player.getUUID(), gun);
    }

    private static void tell(ServerPlayer player, Kept kept) {
        PacketDistributor.sendToAllPlayers(look(player, kept));
    }
}
