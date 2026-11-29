package acup.gunfeel;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
final class SprintHoldOld {
    // the sprint time and its tick are core's (SprintClock); the click held back is here
    static final class State extends SprintClock {
        // a click held back: its gun, config index, receiver and key (GUN_PRIMARY / GUN_SECONDARY)
        Item gun;
        int index, receiver;
        EnumKeybind key;
    }

    final Map<UUID, State> STATES = new ConcurrentHashMap<>();
    // the key NTM is handling a press of right now (server thread), null outside a press
    EnumKeybind pressing;

    enum EnumKeybind { GUN_PRIMARY, GUN_SECONDARY, OTHER }
    static class Item {}
    static class LivingEntity { boolean client; UUID id; UUID getUUID(){return id;} }
    static final class Player extends LivingEntity {
        int tickCount;
        boolean sprinting,crouching;
        boolean isSprinting(){return sprinting;}
        boolean isCrouching(){return crouching;}
        Object getInventory(){return this;}
    }
    static final class ItemStack {
        Item item;
        boolean held,idle,on=true;
        float max;
        Item getItem(){return item;}
    }
    static final class GunConfig {}
    static final class ItemGunBaseNT extends Item {
        enum GunState { IDLE, OTHER }
        static GunState getState(ItemStack s,int index){return s.idle?GunState.IDLE:GunState.OTHER;}
        static boolean getPrimary(ItemStack s,int index){return s.held;}
        static boolean getSecondary(ItemStack s,int index){return s.held;}
        GunConfig getConfig(ItemStack s,int index){return new GunConfig();}
        record LambdaContext(GunConfig config, LivingEntity entity, Object inventory, int configIndex) {}
    }
    static final class Lego {
        static java.util.function.IntConsumer fire;
        static void clickReceiver(ItemStack s,ItemGunBaseNT.LambdaContext ctx,int receiver){fire.accept(receiver);}
    }
    ItemStack current;
    boolean on(Item gun){return current.on;}
    float time(Item gun){return current.max;}
    public void tick(ItemStack stack, LivingEntity entity) {
        if (!(entity instanceof Player player) || entity.client) return;
        Item gun = stack.getItem();
        State s = STATES.computeIfAbsent(player.getUUID(), k -> new State());
        int now = player.tickCount;
        if (!s.next(now)) return;
        if (!on(gun)) {
            s.time = 0F;
            s.key = null;
            return;
        }
        float before = s.advance(player.isSprinting() && !player.isCrouching(), time(gun));
        if (TestLog.server && before != s.time) TestLog.s(-1, "sprintFire", "time", s.time, "sprinting", player.isSprinting());
    }

    public void retry(ItemStack stack, LivingEntity entity) {
        if (!(entity instanceof Player player) || entity.client) return;
        State s = STATES.get(player.getUUID());
        if (s == null || s.key == null) return;
        if (s.gun != stack.getItem() || !(stack.getItem() instanceof ItemGunBaseNT gun) || !held(stack, s.index, s.key)) {
            s.key = null;
            return;
        }
        if (s.time > 0F || ItemGunBaseNT.getState(stack, s.index) != ItemGunBaseNT.GunState.IDLE) return;
        int index = s.index, receiver = s.receiver;
        s.key = null;
        GunConfig config = gun.getConfig(stack, index);
        if (TestLog.server) TestLog.s(-1, "sprintFire", "retry", s.time);
        Lego.clickReceiver(stack, new ItemGunBaseNT.LambdaContext(config, player, player.getInventory(), index), receiver);
    }

    private boolean held(ItemStack stack, int index, EnumKeybind key) {
        return key == EnumKeybind.GUN_SECONDARY ? ItemGunBaseNT.getSecondary(stack, index) : ItemGunBaseNT.getPrimary(stack, index);
    }

    boolean blocked(LivingEntity entity, ItemStack stack) {
        if (!(entity instanceof Player player) || entity.client || !on(stack.getItem())) return false;
        State s = STATES.get(player.getUUID());
        return s != null && s.time > 0F;
    }

    /** Lego.clickReceiver on an idle gun: false = no shot now (the click is kept while its key is held). */
    public boolean allowClick(ItemStack stack, ItemGunBaseNT.LambdaContext ctx, int receiver) {
        // only a click from a key press: NTM calls clickReceiver from nothing else, but a mod might
        if (pressing != EnumKeybind.GUN_PRIMARY && pressing != EnumKeybind.GUN_SECONDARY) return true;
        LivingEntity entity = ctx.entity();
        if (!blocked(entity, stack)) return true;
        State s = STATES.get(entity.getUUID());
        s.gun = stack.getItem();
        s.index = ctx.configIndex();
        s.receiver = receiver;
        s.key = pressing;
        if (TestLog.server) TestLog.s(-1, "sprintFire", "held", s.time);
        return false;
    }

}
