package acup.gunfeel;

import com.hbm.extprop.HbmPlayerProps;
import com.hbm.handler.HbmKeybinds.EnumKeybind;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.ItemGunBaseNT;
import com.hbm.items.weapon.sedna.factory.Lego;

import acup.gunfeel.compat.Feature;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * sprintFireDelay (server, ntm-gunfeel-server.properties, global and "<gun>.sprintFireDelay"): no shot right after a
 * sprint, as TaCZ's sprint_time. While the player sprints the sprint time grows to the gun's sprintFireTime (seconds,
 * "<gun>.sprintFireTime"), and after it shrinks back at the same rate; the gun does not fire while it is above zero.
 *
 * <p>The client stops the sprint while a fire key is held or the gun aims (TaCZ does the same), otherwise a sprinting
 * player could never shoot. A click the delay holds back is kept while its key is held and fires once the time runs
 * out; a held burst waits in NTM's cooldown and goes on by itself (MixinSprintFire*).
 */
public final class SprintFire {
    public static final float DEFAULT_TIME = SprintHold.DEFAULT_TIME;

    private static final SprintHold<Item, EnumKeybind> HOLD = new SprintHold<>();

    private SprintFire() {
    }

    static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    /** The delay is on for this gun (the server's file, or its copy on a connected client). */
    public static boolean on(Item gun) {
        if (!Feature.SPRINT_FIRE.on()) return false;
        String id = id(gun);
        return SprintHold.on(id);
    }

    public static float time(Item gun) {
        String id = id(gun);
        return SprintHold.time(id);
    }

    /** Sprint time after one tick: grows while sprinting, shrinks after, within 0..max (TaCZ's tickSprint). */
    static float step(float time, boolean sprinting, float max, float dt) {
        return SprintClock.step(time, sprinting, max, dt);
    }

    // ---- server

    /** Once a tick for the gun in the main hand, before NTM's state machine (ItemGunBaseNT.inventoryTick). */
    public static void tick(ItemStack stack, LivingEntity entity) {
        if (!(entity instanceof Player player) || entity.level().isClientSide()) return;
        Item gun = stack.getItem();
        SprintHold.State<Item, EnumKeybind> s = HOLD.tick(player.getUUID());
        int now = player.tickCount;
        if (!s.next(now)) return;
        if (!on(gun)) {
            HOLD.disabled(s);
            return;
        }
        float before = s.advance(player.isSprinting() && !player.isCrouching(), time(gun));
        if (TestLog.server && before != s.time) TestLog.s(-1, "sprintFire", "time", s.time, "sprinting", player.isSprinting());
    }

    /** After NTM's state machine: a held-back click fires once the sprint time is out, if its key is still held. */
    public static void retry(ItemStack stack, LivingEntity entity) {
        if (!(entity instanceof Player player) || entity.level().isClientSide()) return;
        HOLD.retry(HOLD.state(player.getUUID()), stack, player, RETRY);
    }

    private static final Retry RETRY = new Retry();

    private static final class Retry implements SprintHold.Retry<Item, EnumKeybind, ItemStack, Player> {
        public Item gun(ItemStack stack) { return stack.getItem(); }
        public Item validGun(ItemStack stack) {
            return stack.getItem() instanceof ItemGunBaseNT gun ? gun : null;
        }
        public boolean held(ItemStack stack, int index, EnumKeybind key) { return SprintFire.held(stack, index, key); }
        public boolean idle(ItemStack stack, int index) { return ItemGunBaseNT.getState(stack, index) == ItemGunBaseNT.GunState.IDLE; }
        public void fire(ItemStack stack, Player player, Item gun, int index, int receiver, SprintHold.State<Item, EnumKeybind> state) {
            GunConfig config = ((ItemGunBaseNT) gun).getConfig(stack, index);
            if (TestLog.server) TestLog.s(-1, "sprintFire", "retry", state.time);
            Lego.clickReceiver(stack, new ItemGunBaseNT.LambdaContext(config, player, player.getInventory(), index), receiver);
        }
    }

    private static boolean held(ItemStack stack, int index, EnumKeybind key) {
        return key == EnumKeybind.GUN_SECONDARY ? ItemGunBaseNT.getSecondary(stack, index) : ItemGunBaseNT.getPrimary(stack, index);
    }

    public static void pressing(EnumKeybind key) {
        HOLD.pressing(key);
    }

    static boolean blocked(LivingEntity entity, ItemStack stack) {
        if (!(entity instanceof Player player) || entity.level().isClientSide() || !on(stack.getItem())) return false;
        return HOLD.blocked(player.getUUID());
    }

    /** Lego.clickReceiver on an idle gun: false = no shot now (the click is kept while its key is held). */
    public static boolean allowClick(ItemStack stack, ItemGunBaseNT.LambdaContext ctx, int receiver) {
        // only a click from a key press: NTM calls clickReceiver from nothing else, but a mod might
        if (!HOLD.pressed(EnumKeybind.GUN_PRIMARY, EnumKeybind.GUN_SECONDARY)) return true;
        LivingEntity entity = ctx.entity();
        if (!blocked(entity, stack)) return true;
        SprintHold.State<Item, EnumKeybind> s = HOLD.state(entity.getUUID());
        HOLD.gun(s, stack.getItem());
        HOLD.index(s, ctx.configIndex());
        HOLD.allowClick(s, receiver);
        if (TestLog.server) TestLog.s(-1, "sprintFire", "held", s.time);
        return false;
    }

    /** NTM's held burst (GunStateDecider.deciderAutoRefire after a cooldown): false = wait a tick in the cooldown. */
    public static boolean allowRefire(ItemStack stack, ItemGunBaseNT.LambdaContext ctx) {
        return !blocked(ctx.entity(), stack);
    }

    // ---- client

    /** The local player may not sprint: an NTM gun with the delay, a fire key held or aiming (MixinSprintStop). */
    public static boolean stopsSprint(Player player) {
        // the server's rule, not the player's settings: kept with the mod's own effects switched off too
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof ItemGunBaseNT) || !on(stack.getItem())) return false;
        if (ItemGunBaseNT.getIsAiming(stack)) return true;
        HbmPlayerProps props = HbmPlayerProps.getData(player);
        return props.getKeyPressed(EnumKeybind.GUN_PRIMARY) || props.getKeyPressed(EnumKeybind.GUN_SECONDARY);
    }
}
