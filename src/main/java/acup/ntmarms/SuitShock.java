package acup.ntmarms;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.hbm.extprop.PlayerState;
import com.hbm.items.armor.ArmorFullSetBonus;
import com.hbm.items.armor.ArmorSuitEffects;
import com.hbm.items.armor.ModArmorItem;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * What a hit does to the set worn, with the one door open (HurtDoor), in the game. An electric shock takes every ability
 * the set has while it is charged: NTM asks ArmorSuitEffects.hasFullSet for each of them, on both sides, and is told no
 * (MixinSuitShock); its fists and its shoulder rocket do not ask for the charge and are asked apart (MixinSuitWeapons).
 * A hit of any kind holds the DNS suit's flight down to SuitStates.HELD_SPEED: the client's own motion (MixinSuitFlight),
 * watched by the server. What the flight costs and the most a set's wearer runs (ArmorAbilities.pace) are here too.
 *
 * <p>NTM's euphemium knows no shock. With the door shut nothing here is done.
 */
public final class SuitShock {
    private SuitShock() {
    }

    private static final Map<UUID, SuitStates.Watch> WATCHED = new HashMap<>();

    // the client's own player: the level's time until which the shock and the hold last
    private static long shockUntil, holdUntil;

    static void register() {
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.Clone.class, e -> {
            if (e.isWasDeath()) SuitStates.forget(e.getEntity().getUUID());
        });
        // another world in the same game starts its ticks anew
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> {
            SuitStates.clear();
            WATCHED.clear();
        });
    }

    // ---------------------------------------------------------------- asked by both sides

    /** a shock holds {@code e}'s set now; on a client only its own player is known of */
    public static boolean on(LivingEntity e) {
        if (e.level().isClientSide()) return shockUntil != 0 && e instanceof Player p && p.isLocalPlayer() && lasts(shockUntil, p);
        return SuitStates.shocked(e.getUUID(), e.level().getGameTime());
    }

    // a time too far ahead is another world's
    private static boolean lasts(long until, Player p) {
        long left = until - p.level().getGameTime();
        return left > 0 && left <= 1200;
    }

    /** a set run dry only stops guarding: NTM's Lunar Cybernetics kill their wearer then */
    public static boolean spares() {
        return HurtDoorBase.on();
    }

    /** the suit of NTM's worn whole, its charge aside, or null */
    static ModArmorItem.@Nullable Suit worn(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof ModArmorItem plate && plate.suit() != ModArmorItem.Suit.NONE
                && ArmorSuitEffects.hasFullSet(e, plate.suit(), false) ? plate.suit() : null;
    }

    /** the DNS suit's flight, thrusting or hovering, as NTM's own tick has it (ArmorSuitEffects.jetpackServerTick) */
    static boolean flying(Player p) {
        if (ArmorSuitEffects.jetpackKind(p) != ArmorSuitEffects.Jetpack.DNS) return false;
        PlayerState props = NtmApi.player(p);
        //? if >=26 {
        boolean thrust = props.jetpackActive();
        //?} else {
        /*boolean thrust = props.isJetpackActive();
        *///?}
        return thrust || !p.isShiftKeyDown() && !p.onGround() && props.enableBackpack && !p.isFallFlying();
    }

    // ---------------------------------------------------------------- the server

    /** {@code e}, a player or a soldier of the mob AI, has lost something to a hurt of the door's; {@code attack}: by one who strikes */
    static void struck(LivingEntity e, boolean shocks, boolean attack) {
        ModArmorItem.Suit suit = worn(e);
        if (suit == null || suit == ModArmorItem.Suit.EUPHEMIUM) return;
        long now = e.level().getGameTime();
        HurtNumbers n = HurtNumbers.get();
        boolean shock = shocks && SuitStates.shock(e.getUUID(), n, now);
        if (shock) fade(e, suit);
        if (!(e instanceof ServerPlayer p)) return;
        boolean hold = attack && suit == ModArmorItem.Suit.DNS && SuitStates.hold(p.getUUID(), now);
        if (shock || hold) PacketDistributor.sendToPlayer(p, new SuitHitPayload(shock ? n.shockTicks() : 0, hold ? SuitStates.HOLD_TICKS : 0));
    }

    // NTM gives the set's effects anew every tick for a second more: that second is not the shock's
    private static void fade(LivingEntity p, ModArmorItem.Suit suit) {
        ArmorFullSetBonus bonus = ArmorFullSetBonus.get(suit);
        if (bonus == null) return;
        for (ArmorFullSetBonus.EffectBonus given : bonus.effects()) {
            MobEffectInstance has = p.getEffect(given.effect());
            if (has != null && has.isAmbient() && has.getDuration() <= 21) p.removeEffect(given.effect());
        }
    }

    private static void tick(MinecraftServer server) {
        boolean on = HurtDoorBase.on();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ArmorAbilities.pace(p, on && worn(p) != null);
            if (on && !p.isSpectator() && flying(p)) fly(p);
            else if (!WATCHED.isEmpty()) WATCHED.remove(p.getUUID());
        }
    }

    private static void fly(ServerPlayer p) {
        ItemStack plate = p.getItemBySlot(EquipmentSlot.CHEST);
        if (!p.isCreative() && plate.getItem() instanceof ModArmorItem armor) armor.setCharge(plate, armor.getCharge(plate) - SuitStates.FLIGHT_COST);
        if (p.isPassenger() || p.getAbilities().flying || !SuitStates.held(p.getUUID(), p.level().getGameTime())) {
            WATCHED.remove(p.getUUID());
            return;
        }
        SuitStates.Watch watch = WATCHED.computeIfAbsent(p.getUUID(), k -> new SuitStates.Watch());
        if (watch.tick(p.getX(), p.getY(), p.getZ())) p.teleportTo(watch.x(), watch.y(), watch.z());
    }

    // ---------------------------------------------------------------- the client

    /** {@code p}: the client's own player */
    static void told(Player p, SuitHitPayload told) {
        long now = p.level().getGameTime();
        if (told.shock() > 0) shockUntil = now + told.shock();
        if (told.hold() > 0) holdUntil = now + told.hold();
    }

    /** NTM has moved its suits' wearer: a held flight goes no faster than it may */
    public static void flown(@Nullable Player p) {
        if (p == null || holdUntil == 0 || !lasts(holdUntil, p) || p.getAbilities().flying || !flying(p)) return;
        Vec3 motion = p.getDeltaMovement();
        double k = SuitStates.held(motion.length());
        if (k < 1) p.setDeltaMovement(motion.scale(k));
    }
}
