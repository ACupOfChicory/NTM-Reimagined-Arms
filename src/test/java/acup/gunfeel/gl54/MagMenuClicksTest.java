package acup.gunfeel.gl54;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.hbm.registration.RegistryHandle;
import com.mojang.authlib.GameProfile;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

// The GL-54 magazine's window clicked as the game clicks it (AbstractContainerMenu.clicked), on the game's own stacks and
// inventory: whatever moved a grenade, it is in one place, the magazine's stack, the inventory, the cursor or thrown. Only
// a shift-click used to be written to the magazine: a grenade taken out by any other click stayed in it too, and one put
// in was lost with the window.
class MagMenuClicksTest {
    // the menu's slots: 0..7 the cells, 8..34 the inventory's 9..35, 35..43 the hotbar's 0..8. The magazine is in hotbar 0
    private static final int PACK = MagWindow.CELLS + 11, BAR5 = 35 + 5;
    private static final String HE = "he", AP = "ap";
    private static final Map<String, Object> WAS = new java.util.HashMap<>();
    private static final Map<String, RegistryHandle<Item>> GRENADES_WERE = new java.util.LinkedHashMap<>();
    private static sun.misc.Unsafe unsafe;

    private Someone player;
    private Inventory inventory;
    private MagMenu menu;

    // a player with an inventory and no world
    private static final class Someone extends Player {
        private Inventory held;
        private ServerLevel at;
        private List<ItemStack> thrown;

        private Someone(Level level, GameProfile profile) {
            super(level, profile);
        }

        @Override public Inventory getInventory() { return held; }
        @Override public Level level() { return at; }
        @Override public GameType gameMode() { return GameType.SURVIVAL; }
        @Override public boolean hasInfiniteMaterials() { return false; }
        @Override public boolean canDropItems() { return true; }
        @Override public ItemEntity drop(ItemStack stack, boolean named) {
            if (!stack.isEmpty()) thrown.add(stack);
            return null;
        }
    }

    // a level asked only for the features it has on
    private static final class Nowhere extends ServerLevel {
        private Nowhere() {
            super(null, null, null, null, null, null, false, 0, null, false);
        }

        @Override public FeatureFlagSet enabledFeatures() { return FeatureFlagSet.of(); }
    }

    @BeforeAll
    static void items() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        unsafe = (sun.misc.Unsafe) f.get(null);
        bootstrap();
        for (String name : List.of("MAG", "MAG_EMPTY", "MAG_CONTENTS", "MAG_MENU")) WAS.put(name, Gl54Items.class.getField(name).get(null));
        GRENADES_WERE.putAll(Gl54Items.GRENADES);
        Gl54Items.MAG = RegistryHandle.bound(null, item(MagItem.class, 4));
        Gl54Items.MAG_EMPTY = RegistryHandle.bound(null, item(MagItem.class, 4));
        Gl54Items.MAG_CONTENTS = RegistryHandle.bound(null, DataComponentType.<MagContents>builder().persistent(MagContents.CODEC).networkSynchronized(MagContents.STREAM_CODEC).build());
        Gl54Items.MAG_MENU = RegistryHandle.bound(null, null);
        for (String kind : List.of(HE, AP)) {
            Item grenade = item(GrenadeItem.class, 64);
            set(GrenadeItem.class, "kind", grenade, kind);
            Gl54Items.GRENADES.put(kind, RegistryHandle.bound(null, grenade));
        }
    }

    @AfterAll
    static void restore() throws Exception {
        for (var e : WAS.entrySet()) Gl54Items.class.getField(e.getKey()).set(null, e.getValue());
        Gl54Items.GRENADES.clear();
        Gl54Items.GRENADES.putAll(GRENADES_WERE);
    }

    // an item outside the registries, which are closed by now: its class, its holder with the size of its stack
    private static Item item(Class<? extends Item> type, int stack) throws Exception {
        Item item = (Item) unsafe.allocateInstance(type);
        Holder.Reference<Item> holder = Holder.Reference.createIntrusive(BuiltInRegistries.ITEM, item);
        holder.bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, stack).build());
        set(Item.class, "builtInRegistryHolder", item, holder);
        set(Item.class, "requiredFeatures", item, FeatureFlagSet.of());
        return item;
    }

    private static void set(Class<?> type, String name, Object of, Object to) throws Exception {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        f.set(of, to);
    }

    // the game's registries without a game: a loader in production with no mods (as FlamerBurnTest)
    private static void bootstrap() throws Exception {
        Class<?> type = Class.forName("net.neoforged.fml.loading.FMLLoader");
        Field f = type.getDeclaredField("current"), production = type.getDeclaredField("production"), mods = type.getDeclaredField("loadingModList");
        for (Field x : new Field[] {f, production, mods}) x.setAccessible(true);
        @SuppressWarnings("unchecked") AtomicReference<Object> current = (AtomicReference<Object>) f.get(null);
        Object was = current.get(), loader = unsafe.allocateInstance(type);
        production.setBoolean(loader, true);
        mods.set(loader, net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), List.of(), Map.of()));
        current.set(loader);
        try {
            SharedConstants.tryDetectVersion();
            Bootstrap.bootStrap();
        } finally {
            current.set(was);
        }
    }

    @BeforeEach
    void someone() throws Exception {
        player = (Someone) unsafe.allocateInstance(Someone.class);
        player.at = (ServerLevel) unsafe.allocateInstance(Nowhere.class);
        player.thrown = new ArrayList<>();
        inventory = player.held = new Inventory(player, new EntityEquipment());
    }

    private static ItemStack grenades(String kind, int n) {
        return new ItemStack(Gl54Items.GRENADES.get(kind).get(), n);
    }

    // the window of a magazine of these, with so many HE grenades in the inventory
    private void open(List<String> rounds, int held) {
        inventory.setItem(0, Gl54Items.magazine(new MagContents(rounds)));
        if (held > 0) inventory.setItem(PACK - MagWindow.CELLS + 9, grenades(HE, held));
        menu = new MagMenu(1, inventory, MagSession.open(MagStacks.OPS, MagStacks.slots(inventory), 0));
    }

    private void click(int slot, int button, ContainerInput input) {
        menu.clicked(slot, button, input, player);
        // after every click, not only at closing: a crash or a death in between loses and doubles nothing
        assertEquals(menu.remaining(), rounds(), "the magazine holds what its window shows");
        assertTrue(menu.stillValid(player), "the window stays open");
    }

    private List<String> rounds() {
        return MagItem.contents(inventory.getItem(0)).rounds();
    }

    private void closed(List<String> rounds, int held, int thrown) {
        ItemStack cursor = menu.getCarried();
        int have = cursor.getCount();
        for (int i = 1; i < inventory.getContainerSize(); i++) have += inventory.getItem(i).getCount();
        assertEquals(rounds, rounds());
        assertEquals(held, have, "grenades in the inventory and on the cursor");
        assertEquals(thrown, player.thrown.stream().mapToInt(ItemStack::getCount).sum(), "grenades thrown");
    }

    private static List<String> he(int n) {
        return Collections.nCopies(n, HE);
    }

    // the menu lays the grenades out one by one: were each written to the magazine at once, a full one would open with a half
    @Test
    void openingAndClosingChangesNothing() {
        for (int n = 0; n <= MagWindow.CELLS; n++) {
            List<String> mixed = new ArrayList<>();
            for (int i = 0; i < n; i++) mixed.add(i % 3 == 1 ? AP : HE);
            for (List<String> of : List.of(he(n), mixed)) {
                inventory.clearContent();
                open(of, 3);
                assertEquals(of, rounds(), "opened");
                assertEquals(of, menu.remaining(), "shown");
                menu.removed(player);
                closed(of, 3, 0);
            }
        }
    }

    @Test
    void plainClicksTakeEveryGrenadeOut() {
        open(he(8), 0);
        for (int i = 0; i < 8; i++) {
            click(i, 0, ContainerInput.PICKUP);
            click(PACK, 0, ContainerInput.PICKUP);
        }
        closed(List.of(), 8, 0);
        assertTrue(inventory.getItem(0).is(Gl54Items.MAG_EMPTY.get()), "the empty magazine");
    }

    @Test
    void aGrenadeOnTheCursorIsNoMoreInTheMagazine() {
        open(List.of(AP, HE, HE), 0);
        click(5, 0, ContainerInput.PICKUP);
        assertEquals(1, menu.getCarried().getCount());
        assertEquals(AP, MagMenu.key(menu.getCarried()));
        closed(he(2), 1, 0);
        // not the leftmost: refused
        click(7, 0, ContainerInput.PICKUP);
        closed(he(2), 1, 0);
    }

    @Test
    void aPlainClickPutsOneIn() {
        open(List.of(AP), 10);
        click(PACK, 0, ContainerInput.PICKUP);
        // into the far cell: it slides to the others and fires first
        click(0, 1, ContainerInput.PICKUP);
        assertEquals(9, menu.getCarried().getCount());
        click(PACK, 0, ContainerInput.PICKUP);
        closed(List.of(HE, AP), 9, 0);
    }

    @Test
    void aNumberKeyTakesAndPutsOne() {
        open(he(5), 0);
        click(3, 5, ContainerInput.SWAP);
        assertEquals(1, inventory.getItem(5).getCount());
        closed(he(4), 1, 0);
        click(0, 5, ContainerInput.SWAP);
        assertTrue(inventory.getItem(5).isEmpty());
        closed(he(5), 0, 0);
        // F: to the other hand
        click(3, 40, ContainerInput.SWAP);
        assertEquals(1, inventory.getItem(40).getCount());
        closed(he(4), 1, 0);
        click(0, 40, ContainerInput.SWAP);
        closed(he(5), 0, 0);
        // the magazine's own key: refused
        click(3, 0, ContainerInput.SWAP);
        closed(he(5), 0, 0);
    }

    @Test
    void throwingOneOut() {
        for (int button = 0; button < 2; button++) {
            open(he(5), 0);
            player.thrown.clear();
            click(3, button, ContainerInput.THROW);
            closed(he(4), 0, 1);
        }
    }

    @Test
    void aDragLeavesOneInEachCell() {
        for (int button = 0; button < 2; button++) for (int[] over : new int[][] {{0, 4, 5}, {5, 4, 3}, {3, 4, 5}}) {
            open(he(2), 3);
            click(PACK, 0, ContainerInput.PICKUP);
            click(-999, button << 2, ContainerInput.QUICK_CRAFT);
            for (int cell : over) click(cell, 1 | button << 2, ContainerInput.QUICK_CRAFT);
            click(-999, 2 | button << 2, ContainerInput.QUICK_CRAFT);
            closed(he(5), 0, 0);
        }
    }

    @Test
    void aDoubleClickGathersThemAll() {
        open(he(4), 2);
        click(PACK, 0, ContainerInput.PICKUP);
        click(PACK, 0, ContainerInput.PICKUP_ALL);
        assertEquals(6, menu.getCarried().getCount());
        closed(List.of(), 6, 0);
    }

    @Test
    void shiftClicksAmongTheOthers() {
        open(he(5), 0);
        click(3, 0, ContainerInput.QUICK_MOVE);
        click(4, 0, ContainerInput.PICKUP);
        closed(he(3), 2, 0);
        click(BAR5, 0, ContainerInput.PICKUP);
        click(BAR5, 0, ContainerInput.QUICK_MOVE);
        closed(he(4), 1, 0);
    }

    @Test
    void closingJoinsTheStackItCameFromOnlyWhenTheSame() {
        for (boolean taken : new boolean[] {false, true}) {
            ItemStack two = Gl54Items.magazine(new MagContents(he(3)));
            two.setCount(2);
            inventory.clearContent();
            inventory.setItem(0, two);
            menu = new MagMenu(1, inventory, MagSession.open(MagStacks.OPS, MagStacks.slots(inventory), 0));
            if (taken) menu.clicked(5, 0, ContainerInput.PICKUP, player);
            menu.setCarried(ItemStack.EMPTY);
            menu.removed(player);
            assertEquals(taken ? 1 : 2, inventory.getItem(0).getCount());
            assertEquals(taken ? he(2) : List.of(), MagItem.contents(inventory.getItem(1)).rounds());
        }
    }

    // the client's window: the server's cells come one by one, and none may slide before the rest are there
    @Test
    void theClientTakesTheCellsAsTheServerSendsThem() {
        open(List.of(AP, HE, HE, HE, HE), 0);
        List<ItemStack> sent = new ArrayList<>();
        for (var slot : menu.slots) sent.add(slot.getItem().copy());
        MagMenu client = new MagMenu(1, new Inventory(player, new EntityEquipment()));
        client.initializeContents(1, sent, ItemStack.EMPTY);
        assertEquals(List.of(AP, HE, HE, HE, HE), client.remaining());
        for (int i = 0; i < MagWindow.CELLS; i++) assertEquals(MagMenu.key(sent.get(i)), MagMenu.key(client.getSlot(i).getItem()), "cell " + i);
        // and its own click shows at once what the server will have
        client.clicked(3, 0, ContainerInput.PICKUP, player);
        assertEquals(he(4), client.remaining());
    }
}
