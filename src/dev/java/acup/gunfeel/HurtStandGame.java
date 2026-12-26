package acup.gunfeel;

import com.hbm.items.ModItems;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;

/** What the hurt stands (HurtTableCheck, SuitCheck) ask of the game and of NTM under names that differ by version. */
final class HurtStandGame {
    private HurtStandGame() {
    }

    //? if >=26 {
    static final Holder<MobEffect> RESISTANCE = MobEffects.RESISTANCE, SPEED = MobEffects.SPEED, JUMP = MobEffects.JUMP_BOOST;
    //?} else {
    /*static final Holder<MobEffect> RESISTANCE = MobEffects.DAMAGE_RESISTANCE, SPEED = MobEffects.MOVEMENT_SPEED, JUMP = MobEffects.JUMP;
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

    static void strike(Mob mob, ServerLevel level, Entity target) {
        //? if >=26 {
        mob.doHurtTarget(level, target);
        //?} else {
        /*mob.doHurtTarget(target);
        *///?}
    }

    /** a player others may hurt */
    static FakePlayer target(ServerLevel level, GameProfile profile) {
        return new FakePlayer(level, profile) {
            @Override
            public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {
                return true;
            }

            //? if <26 {
            /*// NeoForge's of 1.21.1 takes no damage at all
            @Override
            public boolean isInvulnerableTo(DamageSource source) {
                return isInvulnerable() && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
            }
            *///?}
        };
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

    static ItemStack electricSword() {
        ItemStack sword = new ItemStack(ModItems.ELEC_SWORD.get());
        //? if >=26 {
        if (sword.getItem() instanceof com.hbm.items.tool.SwordAbilityPowerItem item) item.setCharge(sword, item.getMaxCharge(sword));
        //?} else {
        /*if (sword.getItem() instanceof com.hbm.items.tool.ItemSwordAbilityPower item) item.setCharge(sword, item.getMaxCharge(sword));
        *///?}
        return sword;
    }
}
