package acup.ntmarms;

import java.util.function.BooleanSupplier;

import org.jspecify.annotations.Nullable;

import com.hbm.items.tool.SwordAbilityItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem;

import acup.ntmarms.host.Body;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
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
 * Ballistic Gauntlet. What of it is counted is MeleeHitsBase's. NTM's own stun, drain and second hurts are left out for a
 * player: the table's blow has all of it.
 *
 * <p>Mobs are struck as NTM has it, and so is everyone with the door shut.
 */
public final class MeleeHits extends MeleeHitsBase {
    private MeleeHits() {
    }

    static final Identifier STUN_ID = Identifier.fromNamespaceAndPath("ntmarms", "melee_stun");

    private static final Slowed GAME = new Slowed() {
        @Override public boolean slow(Body who, double times) {
            AttributeInstance speed = speed(who);
            if (speed == null) return false;
            speed.addOrUpdateTransientModifier(new AttributeModifier(STUN_ID, times - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            return true;
        }

        @Override public void free(Body who) {
            AttributeInstance speed = speed(who);
            if (speed != null) speed.removeModifier(STUN_ID);
        }

        @Override public long now(Body who) {
            return MeleeHits.now(EntityBody.entity(who));
        }

        private static @Nullable AttributeInstance speed(Body who) {
            return ((LivingEntity) EntityBody.entity(who)).getAttribute(Attributes.MOVEMENT_SPEED);
        }
    };

    static void register() {
        HurtDoorBase.onLoss(MeleeHits::lost);
        // before the door weighs the blow (LOWEST)
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, false, LivingIncomingDamageEvent.class, MeleeHits::incoming);
        NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> tick(GAME, e.getServer().overworld().getGameTime(), e.getServer().getTickCount() % 200 == 0));
        NeoForge.EVENT_BUS.addListener(PlayerEvent.Clone.class, e -> {
            if (e.isWasDeath()) back(e.getEntity().getUUID());
        });
        // another world in the same game starts its ticks anew
        NeoForge.EVENT_BUS.addListener(ServerStoppingEvent.class, e -> clear());
    }

    static void clear() {
        clear(GAME);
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
        return holds(victim) ? struck(blade, hurt) : hurt.getAsBoolean();
    }

    // ---------------------------------------------------------------- the gauntlet

    /** a bullet that may be a pellet of a Ballistic Gauntlet and then knows its shell */
    public interface Pellet {
        void ntmarms$shell(Object shell);
    }

    /** {@code puncher}'s gauntlet lets {@code bullet} out */
    public static void fired(Player puncher, Entity bullet) {
        if (HurtDoorBase.on() && bullet instanceof Pellet pellet) pellet.ntmarms$shell(rule().shell(puncher.getUUID(), now(puncher)));
    }

    // ---------------------------------------------------------------- the rest between two blows

    private static void incoming(LivingIncomingDamageEvent e) {
        if (!holds(e.getEntity())) return;
        float shell = ofShell(e.getAmount());
        if (!Float.isNaN(shell)) {
            e.setAmount(shell);
            return;
        }
        DamageSource source = e.getSource();
        if (HurtDoorBase.strikeNow() != null || !source.is(DamageTypes.PLAYER_ATTACK) || !(source.getEntity() instanceof Player by) || source.getDirectEntity() != by) return;
        ItemStack held = by.getMainHandItem();
        // a gun strikes by its own clock
        if (held.getItem() instanceof GunBaseNTItem) return;
        String item = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
        Blow blow = blow(by.getUUID(), item, now(by), e.getAmount(), by.getAttackStrengthScale(0.5F), delay(by, held), by.getCurrentItemAttackStrengthDelay());
        if (blow.damage() != e.getAmount()) e.setAmount(blow.damage());
        // the hand is ready sooner than the hammer: the item shows it
        //? if >=26 {
        if (blow.rest() > 0) by.getCooldowns().addCooldown(held, blow.rest());
        //?} else {
        /*if (blow.rest() > 0) by.getCooldowns().addCooldown(held.getItem(), blow.rest());
        *///?}
    }

    /** the ticks between two whole blows by the item alone, no effect counted */
    private static double delay(Player by, ItemStack held) {
        double[] speed = {by.getAttributeBaseValue(Attributes.ATTACK_SPEED)};
        held.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_SPEED) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) speed[0] += modifier.amount();
        });
        return delay(speed[0]);
    }

    // ---------------------------------------------------------------- the stun and the drink

    private static void lost(HurtDoorBase.Loss loss) {
        After blow = after(loss, GAME, by -> runs(((Player) EntityBody.entity(by)).getMainHandItem()));
        if (blow == null) return;
        if (blow.drinks() > 0F) BalanceKit.drink((Player) EntityBody.entity(blow.by()), blow.drinks());
        if (blow.stuns()) stun(blow.target(), GAME);
    }

    // NTM asks its powered blades for their charge before any ability
    private static boolean runs(ItemStack held) {
        return !(held.getItem() instanceof SwordAbilityItem sword) || sword.canOperate(held);
    }

    // ---------------------------------------------------------------- the throw

    /**
     * {@code victim}'s motion after a Shimmer Sledge's blow that gives it {@code motion}. The game tells a player's client
     * its new motion before the item has its say, so NTM's throw never comes to a player: it is told again here.
     */
    public static Vec3 thrown(LivingEntity victim, Vec3 motion) {
        if (!holds(victim)) return motion;
        victim.hurtMarked = true;
        return new Vec3(motion.x, thrown(motion.y), motion.z);
    }
}
