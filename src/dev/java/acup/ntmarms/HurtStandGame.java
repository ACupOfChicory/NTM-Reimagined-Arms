package acup.ntmarms;

import com.hbm.items.weapon.grenade.GrenadeFillingItem.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.GrenadeShellItem.EnumGrenadeShell;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.common.util.FakePlayer;

/** What the hurt stands (HurtTableCheck, SuitCheck, BlastCheck, WearCheck, HealCheck, MeleeCheck) ask of the game and of NTM under names that differ by version. */
final class HurtStandGame {
    private HurtStandGame() {
    }

    //? if >=26 {
    static final Holder<MobEffect> RESISTANCE = MobEffects.RESISTANCE, SPEED = MobEffects.SPEED, JUMP = MobEffects.JUMP_BOOST,
            SLOWNESS = MobEffects.SLOWNESS, STRENGTH = MobEffects.STRENGTH, HEALING = MobEffects.INSTANT_HEALTH;
    //?} else {
    /*static final Holder<MobEffect> RESISTANCE = MobEffects.DAMAGE_RESISTANCE, SPEED = MobEffects.MOVEMENT_SPEED, JUMP = MobEffects.JUMP,
            SLOWNESS = MobEffects.MOVEMENT_SLOWDOWN, STRENGTH = MobEffects.DAMAGE_BOOST, HEALING = MobEffects.HEAL;
    *///?}

    static boolean hurt(LivingEntity e, ServerLevel level, DamageSource source, float damage) {
        //? if >=26 {
        return e.hurtServer(level, source, damage);
        //?} else {
        /*return e.hurt(source, damage);
        *///?}
    }

    static void move(Entity e, double x, double y, double z, float yaw, float pitch) {
        //? if >=26 {
        e.snapTo(x, y, z, yaw, pitch);
        //?} else {
        /*e.moveTo(x, y, z, yaw, pitch);
        *///?}
    }

    /** somebody who strikes and shoots, stands still and is no player; the balance has no line of its own for either */
    static LivingEntity shooter(ServerLevel level) {
        //? if >=26 {
        return net.minecraft.world.entity.EntityTypes.MANNEQUIN.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*var villager = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
        villager.setNoAi(true);
        return villager;
        *///?}
    }

    static Mob zombie(ServerLevel level) {
        //? if >=26 {
        return net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*return net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        *///?}
    }

    static Mob husk(ServerLevel level) {
        //? if >=26 {
        return net.minecraft.world.entity.EntityTypes.HUSK.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*return net.minecraft.world.entity.EntityType.HUSK.create(level);
        *///?}
    }

    /** an entity of {@code type}, in no level yet */
    static <T extends Entity> T make(net.minecraft.world.entity.EntityType<T> type, ServerLevel level) {
        //? if >=26 {
        return type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*return type.create(level);
        *///?}
    }

    static void griefing(ServerLevel level, boolean on) {
        //? if >=26 {
        level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING, on, level.getServer());
        //?} else {
        /*level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_MOBGRIEFING).set(on, level.getServer());
        *///?}
    }

    static void noMobs(ServerLevel level) {
        //? if >=26 {
        level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, level.getServer());
        //?} else {
        /*level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, level.getServer());
        *///?}
    }

    /** the item of a name, or air */
    static Item item(String id) {
        //? if >=26 {
        return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        //?} else {
        /*return BuiltInRegistries.ITEM.get(Identifier.parse(id));
        *///?}
    }

    /** the game shows {@code stack} as not to be used yet */
    static boolean rests(Player player, ItemStack stack) {
        //? if >=26 {
        return player.getCooldowns().isOnCooldown(stack);
        //?} else {
        /*return player.getCooldowns().isOnCooldown(stack.getItem());
        *///?}
    }

    static boolean worn(ItemStack stack) {
        //? if >=26 {
        return stack.has(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        //?} else {
        /*return com.hbm.backport.item.armor.Equippable.get(stack) != null;
        *///?}
    }

    /** the most of NTM's shield {@code player} has */
    static float maxShield(Player player) {
        //? if >=26 {
        return NtmApi.player(player).shieldCapacity(player);
        //?} else {
        /*return NtmApi.player(player).getEffectiveMaxShield(player);
        *///?}
    }

    /** the fists of the power armour on {@code player} */
    static Object fists(Player player) {
        //? if >=26 {
        return com.hbm.items.armor.ArmorPAWeapons.melee(player);
        //?} else {
        /*return com.hbm.items.armor.ArmorPAWeapons.melee(((com.hbm.items.armor.ModArmorItem) player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).getItem()).suit());
        *///?}
    }

    /** NTM makes a grenade of the two */
    static boolean fits(EnumGrenadeFilling filling, EnumGrenadeShell shell) {
        //? if >=26 {
        return filling.compatible(shell);
        //?} else {
        /*return com.hbm.inventory.recipes.crafting.GrenadeCraftingRecipe.compatible(shell, filling);
        *///?}
    }

    /** a mine or a charge goes off */
    static void trigger(Block block, ServerLevel level, BlockPos at) {
        //? if >=26 {
        ((com.hbm.interfaces.TriggerHandler) block).trigger(level, at, null);
        //?} else {
        /*((com.hbm.interfaces.IBomb) block).explode(level, at, null);
        *///?}
    }

    static void strike(Mob mob, ServerLevel level, Entity target) {
        //? if >=26 {
        mob.doHurtTarget(level, target);
        //?} else {
        /*mob.doHurtTarget(target);
        *///?}
    }

    /** a player others may hurt */
    static class Target extends FakePlayer {
        Target(ServerLevel level, GameProfile profile) {
            super(level, profile);
            //? if <26 {
            /*// the server asks the channel of everyone in its list, and a fake player's connection has none
            try {
                var channel = net.minecraft.network.Connection.class.getDeclaredField("channel");
                channel.setAccessible(true);
                channel.set(connection.getConnection(), new io.netty.channel.embedded.EmbeddedChannel());
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            *///?}
        }

        @Override
        public boolean canHarmPlayer(Player other) {
            return true;
        }

        //? if <26 {
        /*// NeoForge's of 1.21.1 takes no damage at all
        @Override
        public boolean isInvulnerableTo(DamageSource source) {
            return isInvulnerable() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
        }
        *///?}
    }

    static FakePlayer target(ServerLevel level, GameProfile profile) {
        return new Target(level, profile);
    }

    /** what keeps a player who has just come from damage is over: 26.2's client not loaded yet, 1.21.1's first three seconds */
    static void loaded(ServerPlayer player) {
        //? if >=26 {
        player.connection.markClientLoaded();
        //?} else {
        /*try {
            var left = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            left.setAccessible(true);
            left.setInt(player, 0);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        *///?}
    }
}
