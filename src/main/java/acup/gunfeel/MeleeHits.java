package acup.gunfeel;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

import com.hbm.items.tool.SwordAbilityItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Blows between players with the one door open (HurtDoor), in the game. The door counts a blade's health by the item in the
 * hand; here is what else a blow is: the rest of the heavy hammers, a stun, the health a blade gives back, and the names of
 * blows the item in the hand does not tell: a suit's fist, the Hangman's grip, the Ullapool Caber's blast, the shell of a
 * Ballistic Gauntlet. NTM's own stun, drain and second hurts are left out for a player: the table's blow has all of it.
 *
 * <p>Mobs are struck as NTM has it, and so is everyone with the door shut.
 */
public final class MeleeHits {
    private MeleeHits() {
    }

    // a class of its own: with the door shut nobody needs the numbers' file
    private static final class Rule {
        static final MeleeRule RULE = new MeleeRule(HurtNumbers::get);
    }

    static final Identifier STUN_ID = Identifier.fromNamespaceAndPath("ntmgunfeel", "melee_stun");

    // who is slowed and until when, by the time of their level
    private static final Map<LivingEntity, Long> STUNNED = new HashMap<>();
    // the gauntlet's shell whose pellet or blast hurts now
    private static MeleeRule.@Nullable Shell shellNow;

    static void register() {
        HurtDoorBase.onLoss(MeleeHits::lost);
        // before the door weighs the blow (LOWEST)
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, LivingIncomingDamageEvent.class, MeleeHits::incoming);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.Clone.class, e -> {
            if (e.isWasDeath() && HurtDoorBase.on()) Rule.RULE.forget(e.getEntity().getUUID());
        });
        // another world in the same game starts its ticks anew
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> clear());
    }

    static void clear() {
        if (HurtDoorBase.on()) Rule.RULE.clear();
        for (LivingEntity e : STUNNED.keySet()) free(e);
        STUNNED.clear();
    }

    /** a player or a soldier of the mob AI on the server with the door open: struck by the table */
    public static boolean holds(@Nullable Entity victim) {
        return victim instanceof LivingEntity e && !e.level().isClientSide() && HurtDoorBase.on() && HurtDoor.person(e);
    }

    private static long now(Entity e) {
        return e.level().getGameTime();
    }

    // ---------------------------------------------------------------- blows by their names

    /** NTM's {@code hurt} of {@code victim} is a blow of the table's {@code blade}, whatever is in the hand */
    public static boolean blow(String blade, Entity victim, BooleanSupplier hurt) {
        if (!holds(victim)) return hurt.getAsBoolean();
        boolean[] done = {false};
        HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.blade(blade), true), () -> done[0] = hurt.getAsBoolean());
        return done[0];
    }

    /** whoever is hurt by {@code blast} is struck by {@code blade} */
    public static void blast(String blade, Runnable blast) {
        if (HurtDoorBase.on()) HurtDoorBase.during(new HurtDoorBase.Strike(HurtWhat.blade(blade), true), blast);
        else blast.run();
    }

    // ---------------------------------------------------------------- the gauntlet

    /** a bullet that may be a pellet of a Ballistic Gauntlet and then knows its shell */
    public interface Pellet {
        void gunfeel$shell(Object shell);
    }

    /** {@code puncher}'s gauntlet lets {@code bullet} out */
    public static void fired(Player puncher, Entity bullet) {
        if (HurtDoorBase.on() && bullet instanceof Pellet pellet) pellet.gunfeel$shell(Rule.RULE.shell(puncher.getUUID(), now(puncher)));
    }

    /** a pellet of {@code shell} has come somewhere: what it hurts, by its blast too, is struck by the gauntlet */
    public static void lands(Object shell, Runnable impact) {
        MeleeRule.Shell was = shellNow;
        shellNow = (MeleeRule.Shell) shell;
        try {
            blast(MeleeRule.GAUNTLET, impact);
        } finally {
            shellNow = was;
        }
    }

    // ---------------------------------------------------------------- the rest between two blows

    private static void incoming(LivingIncomingDamageEvent e) {
        if (!holds(e.getEntity())) return;
        if (shellNow != null) {
            e.setAmount(shellNow.takes(e.getAmount()));
            return;
        }
        DamageSource source = e.getSource();
        if (HurtDoorBase.strikeNow() != null || !source.is(DamageTypes.PLAYER_ATTACK) || !(source.getEntity() instanceof Player by) || source.getDirectEntity() != by) return;
        ItemStack held = by.getMainHandItem();
        // a gun strikes by its own clock
        if (held.getItem() instanceof GunBaseNTItem) return;
        String item = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
        double swing = by.getAttackStrengthScale(0.5F), own = delay(by, held);
        double pace = Rule.RULE.pace(by.getUUID(), item, now(by), swing, own, by.getCurrentItemAttackStrengthDelay() / own);
        if (pace < 1) e.setAmount(Rule.RULE.paced(item, e.getAmount(), swing, pace));
        // the hand is ready sooner than the hammer: the item shows it
        double rest = Rule.RULE.rest(item, own);
        //? if >=26 {
        if (rest > 0) by.getCooldowns().addCooldown(held, (int) Math.round(rest));
        //?} else {
        /*if (rest > 0) by.getCooldowns().addCooldown(held.getItem(), (int) Math.round(rest));
        *///?}
    }

    /** the ticks between two whole blows by the item alone, no effect counted */
    private static double delay(Player by, ItemStack held) {
        double[] speed = {by.getAttributeBaseValue(Attributes.ATTACK_SPEED)};
        held.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_SPEED) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) speed[0] += modifier.amount();
        });
        return 20 / Math.max(0.1, speed[0]);
    }

    // ---------------------------------------------------------------- the stun and the drink

    private static void lost(HurtDoorBase.Loss loss) {
        if (loss.by() != HurtDoorBase.By.PLAYER || loss.what() == null || loss.what().of() != HurtWhat.Of.BLADE) return;
        if (!(EntityBody.entity(loss.striker()) instanceof Player by) || !(EntityBody.entity(loss.target()) instanceof LivingEntity target)) return;
        MeleeRule rule = Rule.RULE;
        String item = loss.what().name();
        boolean stuns = rule.stuns(item);
        float drinks = rule.drinks(item, loss.health() + loss.yellow() + loss.shield());
        if (!stuns && drinks <= 0F || !rule.first(by.getUUID(), now(by)) || !runs(by.getMainHandItem())) return;
        if (drinks > 0F) BalanceKit.drink(by, drinks);
        if (stuns && target.isAlive() && rule.stun(target.getUUID(), now(target))) stun(target, now(target) + rule.stunTicks(), rule.stunSpeed());
    }

    // NTM asks its powered blades for their charge before any ability
    private static boolean runs(ItemStack held) {
        return !(held.getItem() instanceof SwordAbilityItem sword) || sword.canOperate(held);
    }

    private static void stun(LivingEntity target, long until, double times) {
        AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        speed.addOrUpdateTransientModifier(new AttributeModifier(STUN_ID, times - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        STUNNED.put(target, until);
    }

    private static void free(LivingEntity target) {
        AttributeInstance speed = target.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(STUN_ID);
    }

    private static void tick(MinecraftServer server) {
        if (!STUNNED.isEmpty()) {
            boolean on = HurtDoorBase.on();
            for (Iterator<Map.Entry<LivingEntity, Long>> it = STUNNED.entrySet().iterator(); it.hasNext();) {
                var one = it.next();
                if (on && !one.getKey().isRemoved() && now(one.getKey()) < one.getValue()) continue;
                free(one.getKey());
                it.remove();
            }
        }
        if (server.getTickCount() % 200 == 0 && HurtDoorBase.on()) Rule.RULE.sweep(server.overworld().getGameTime());
    }

    // ---------------------------------------------------------------- the throw

    /**
     * {@code victim}'s motion after a Shimmer Sledge's blow that gives it {@code motion}. The game tells a player's client
     * its new motion before the item has its say, so NTM's throw never comes to a player: it is told again here.
     */
    public static Vec3 thrown(LivingEntity victim, Vec3 motion) {
        if (!holds(victim)) return motion;
        victim.hurtMarked = true;
        return new Vec3(motion.x, Math.min(motion.y, MeleeRule.UP), motion.z);
    }
}
