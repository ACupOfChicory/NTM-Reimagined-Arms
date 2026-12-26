package acup.gunfeel.ai;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.GunBaseNTItem;

import acup.gunfeel.DebugLog;
import acup.gunfeel.GameRandoms;
import acup.gunfeel.McApi;
import acup.gunfeel.ai.pack.BotGroup;
import acup.gunfeel.ai.pack.BotKit;
import acup.gunfeel.ai.pack.BotMark;
import acup.gunfeel.ai.pack.BotPack;
import acup.gunfeel.ai.pack.BotTier;
import acup.gunfeel.mixin.mc.MobGoalsAccess;
import acup.gunfeel.mixin.mc.PiglinAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
//? if >=26 {
import net.minecraft.world.entity.EntitySpawnReason;
//?} else {
/*import net.minecraft.world.entity.MobSpawnType;
*///?}
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Any mob of a person's size made an AI mob by an author's group (core's BotPack) and let go again: what it is given
 * (its gun, armour, rounds, health), what is kept of what it had, and its own mind back as the AI leaves it. A mob
 * tagged by hand (/tag … add armsai) is taken as it is (AiAdapter).
 */
public final class AiRecruit {
    /** what a mob had before it was taken, on the mob: the stacks of the slots written over, and what else is put back */
    private static final String WAS_KEY = "armsaiWas";
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** the game's own chance that a mob drops what it wears (Mob.DEFAULT_EQUIPMENT_DROP_CHANCE) */
    private static final float OWN_DROP = 0.085F;
    static final Identifier HEALTH = Identifier.fromNamespaceAndPath("ntmgunfeel", "bot_health");

    /** the kinds of mob refused already, with why: told once */
    private static final Set<String> TOLD = new HashSet<>();

    private AiRecruit() {
    }

    /** why the AI cannot drive this mob, null: it can */
    static @Nullable String unfit(Mob mob) {
        if (AiBots.get(mob) != null) return null;
        // (a blaze hovers on a walker's navigation)
        boolean walks = mob.getNavigation() instanceof GroundPathNavigation && !mob.isNoGravity() && mob.getType() != EntityTypes.BLAZE;
        return AiFit.why(mob.getBbWidth(), mob.getBbHeight(), mob.isBaby(), walks);
    }

    /** whether the AI can drive it; the log says once a kind of mob why not */
    static boolean fits(Mob mob) {
        String why = unfit(mob);
        if (why != null) refused(mob, why);
        return why == null;
    }

    private static void refused(Mob mob, String why) {
        String line = EntityType.getKey(mob.getType()) + ": it " + why;
        if (TOLD.add(line)) DebugLog.LOGGER.warn("no AI mob can be made of {}", line);
    }

    /** what came of one asked for: the bot, or why there is none */
    record Taken(@Nullable AiBot bot, @Nullable String why) {
    }

    /**
     * The mob, one of the world's, made the AI's: of this line of a group (null: of the tier its kind has). It keeps
     * what is not written over, and gets the rest back as it is let go.
     */
    static Taken take(Mob mob, @Nullable BotGroup group, BotGroup.@Nullable Member member, int raid) {
        return take(mob, group, member, raid, false, true);
    }

    /** a mob that came by itself (AiTakeover): as {@link #take}, but it goes far from players as its kind does, or the world would fill with them */
    static Taken takeOver(Mob mob, BotGroup group, BotGroup.@Nullable Member member) {
        return take(mob, group, member, 0, false, false);
    }

    /** fresh: made for it, with nothing of its own to keep; stays: it does not go when far from players */
    private static Taken take(Mob mob, @Nullable BotGroup group, BotGroup.@Nullable Member member, int raid, boolean fresh, boolean stays) {
        String why = acup.gunfeel.compat.Feature.MOB_AI.on() ? unfit(mob) : "is left alone: the mob AI is off on this server";
        if (why != null) {
            refused(mob, why);
            return new Taken(null, why);
        }
        BotPack pack = AiPack.current();
        String kind = EntityType.getKey(mob.getType()).toString();
        BotTier tier = pack.tier(group, member, kind);
        BotKit kit = pack.kit(group, member, kind);
        RandomSource rng = mob.getRandom();
        BotKit.Weapon weapon = kit.weapon(GameRandoms.of(rng));
        Item gun = weapon == null ? null : AiPack.item(weapon.item());
        if (gun == null && !(mob.getMainHandItem().getItem() instanceof GunBaseNTItem)) {
            why = "holds no gun of NTM's, and its " + (tier == null ? "kind has no tier" : "tier " + tier.id() + " names no weapons");
            refused(mob, why);
            return new Taken(null, why);
        }
        AiBot before = AiBots.get(mob);
        if (before != null) {
            before.gunner.dropKeys();
            AiRaids.gone(before, false);
            mindBack(before);
        }
        CompoundTag data = mob.getPersistentData();
        if (!fresh && !data.contains(WAS_KEY) && before == null) data.put(WAS_KEY, new CompoundTag());
        CompoundTag was = data.contains(WAS_KEY) ? McApi.compoundOrEmpty(data, WAS_KEY) : null;
        if (was != null && !was.contains("loot")) {
            was.putBoolean("loot", mob.canPickUpLoot());
            was.putBoolean("stays", mob.isPersistenceRequired());
        }
        double drop = kit.dropChance() == null ? 0 : kit.dropChance();
        if (gun != null) give(mob, was, EquipmentSlot.MAINHAND, new ItemStack(gun), drop);
        // a shield, a second weapon: a gun takes both hands
        if (!mob.getOffhandItem().isEmpty()) give(mob, was, EquipmentSlot.OFFHAND, ItemStack.EMPTY, drop);
        if (kit.armor() != null) {
            Item[] pieces = new Item[4];
            for (int i = 0; i < 4; i++) {
                String id = kit.armor()[i];
                if (id == null) continue;
                keep(mob, was, SLOTS[i]);
                pieces[i] = id.isEmpty() ? net.minecraft.world.item.Items.AIR : AiPack.item(id);
                mob.setDropChance(SLOTS[i], (float) drop);
            }
            AiKitCommand.dress(mob, pieces);
        }
        // it picks up no gun of another's in its place
        mob.setCanPickUpLoot(false);
        if (stays) mob.setPersistenceRequired();
        if (mob instanceof AbstractPiglin p && !((PiglinAccess) p).gunfeel$immune()) {
            if (was != null) was.putBoolean("turns", true);
            p.setImmuneToZombification(true);
        }
        health(mob, kit.health());
        if (member != null && member.name() != null) {
            if (was != null && !mob.hasCustomName()) was.putBoolean("named", true);
            if (was == null || was.contains("named")) mob.setCustomName(Component.literal(member.name()));
        }
        data.putString(AiAdapter.MARK_KEY, new BotMark(group == null ? null : group.id(), tier == null ? null : tier.id(), group == null ? null : group.side(), raid,
                member != null && member.leader(), kit.skill(), kit.senses()).write());
        // its supplies counted anew, not what a tier before it left
        data.remove(AiAdapter.AMMO_KEY);
        if (kit.grenades() == null) data.remove(AiGrenades.STOCK_KEY);
        else data.putInt(AiGrenades.STOCK_KEY, kit.grenades());
        if (kit.smokes() == null) data.remove(AiSmoke.STOCK_KEY);
        else data.putInt(AiSmoke.STOCK_KEY, kit.smokes());
        data.remove(AiRole.ROLE_KEY);
        mob.addTag(AiAdapter.TAG);
        AiBot bot = AiAdapter.adapt(mob);
        bot.gunner.loadFree();
        if (weapon != null && weapon.ammo() != null) AiKitCommand.load(bot, weapon.ammo());
        if (kit.magazines() != null) {
            if (kit.magazines() == AiAmmo.INFINITE) bot.gunner.ammo.setInfinite();
            else bot.gunner.ammo.set(bot.gunner.capacity() * kit.magazines());
        }
        AiAdapter.keep(bot);
        AiRole role = kit.role() == null ? null : AiRole.named(kit.role());
        if (role != null) AiRoles.assign(bot, role);
        return new Taken(bot, null);
    }

    private static void health(Mob mob, @Nullable Double times) {
        AttributeInstance health = mob.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        float share = mob.getMaxHealth() <= 0 ? 1 : mob.getHealth() / mob.getMaxHealth();
        health.removeModifier(HEALTH);
        if (times != null && times != 1) health.addPermanentModifier(new AttributeModifier(HEALTH, times - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        mob.setHealth(mob.getMaxHealth() * share);
    }

    private static void give(Mob mob, @Nullable CompoundTag was, EquipmentSlot slot, ItemStack stack, double drop) {
        keep(mob, was, slot);
        mob.setItemSlot(slot, stack);
        mob.setDropChance(slot, (float) drop);
    }

    // what the mob had in this slot, once: a second tier's gear is not the mob's own
    private static void keep(Mob mob, @Nullable CompoundTag was, EquipmentSlot slot) {
        if (was == null || was.contains(slot.getName())) return;
        RegistryOps<Tag> ops = mob.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        ItemStack.OPTIONAL_CODEC.encodeStart(ops, mob.getItemBySlot(slot)).result().ifPresent(t -> was.put(slot.getName(), t));
    }

    /**
     * The AI lets the mob go: its own goals, its brain, its legs and what it carried are its own again, and what it was
     * given is gone. false: it was none of the AI's.
     */
    static boolean release(Mob mob) {
        AiBot bot = AiBots.get(mob);
        if (bot == null) return false;
        bot.gunner.dropKeys();
        AiRaids.gone(bot, false);
        mindBack(bot);
        AiPose.remove(mob);
        mob.setPose(Pose.STANDING);
        mob.refreshDimensions();
        mob.removeTag(AiAdapter.TAG);
        CompoundTag data = mob.getPersistentData();
        if (data.contains(WAS_KEY)) {
            CompoundTag was = McApi.compoundOrEmpty(data, WAS_KEY);
            RegistryOps<Tag> ops = mob.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                if (!was.contains(slot.getName())) continue;
                mob.setItemSlot(slot, ItemStack.OPTIONAL_CODEC.parse(ops, was.get(slot.getName())).result().orElse(ItemStack.EMPTY));
                mob.setDropChance(slot, OWN_DROP);
            }
            mob.setCanPickUpLoot(McApi.booleanOr(was, "loot", false));
            ((MobGoalsAccess) mob).gunfeel$setStays(McApi.booleanOr(was, "stays", true));
            if (was.contains("turns") && mob instanceof AbstractPiglin p) p.setImmuneToZombification(false);
            if (was.contains("named")) mob.setCustomName(null);
        }
        health(mob, null);
        if (McApi.booleanOr(data, AiAdapter.LEFT_KEY, false)) mob.setLeftHanded(true);
        for (String key : List.of(WAS_KEY, AiAdapter.LEFT_KEY, AiAdapter.MARK_KEY, AiAdapter.AMMO_KEY, AiGrenades.STOCK_KEY, AiSmoke.STOCK_KEY, AiRole.ROLE_KEY, AiSupplyBase.STOCK_KEY))
            data.remove(key);
        return true;
    }

    /** the mob thinks for itself again: its goals, its legs, its jump; the bot is out of the level's */
    private static void mindBack(AiBot bot) {
        Mob mob = bot.mob;
        MobGoalsAccess own = (MobGoalsAccess) mob;
        bot.mover.stop();
        for (WrappedGoal w : List.copyOf(own.gunfeel$goals().getAvailableGoals()))
            if (w.getGoal() instanceof AiGoal a && a.bot == bot || w.getGoal() == bot.floats) {
                if (w.isRunning()) w.stop();
                own.gunfeel$goals().removeGoal(w.getGoal());
            }
        for (WrappedGoal w : bot.ownGoals) own.gunfeel$goals().addGoal(w.getPriority(), w.getGoal());
        for (WrappedGoal w : bot.ownTargets) own.gunfeel$targets().addGoal(w.getPriority(), w.getGoal());
        bot.ownGoals.clear();
        bot.ownTargets.clear();
        if (bot.ownMove != null) own.gunfeel$setMoveControl(bot.ownMove);
        if (bot.ownJump != null) own.gunfeel$setJumpControl(bot.ownJump);
        mob.getNavigation().stop();
        ((AiNavigation) mob.getNavigation()).gunfeel$setAiOwned(false);
        mob.setTarget(null);
        AiBots.let(bot);
    }

    // ------------------------------------------------------------------ a group made

    /**
     * The group's mobs, made round this place (core's SpawnPlace); why: what went wrong with any, for whoever asked.
     * No more than most of them.
     */
    static List<AiBot> spawn(ServerLevel level, Vec3 at, BotGroup group, int raid, int most, List<String> why) {
        RandomSource rng = level.getRandom();
        int[] counts = new int[group.members().size()];
        int all = 0;
        for (int i = 0; i < counts.length; i++) all += counts[i] = group.members().get(i).count().roll(GameRandoms.of(rng));
        List<AiBot> out = new ArrayList<>();
        for (int i = 0; i < counts.length; i++) {
            BotGroup.Member member = group.members().get(i);
            for (int k = 0; k < counts[i] && out.size() < most; k++) {
                Taken t = make(level, at, group, member, raid, Math.max(1, Math.min(all, most)));
                if (t.bot != null) out.add(t.bot);
                else if (!why.contains(member.entity() + " " + t.why)) why.add(member.entity() + " " + t.why);
            }
        }
        return out;
    }

    private static Taken make(ServerLevel level, Vec3 at, BotGroup group, BotGroup.Member member, int raid, int count) {
        EntityType<?> type = AiPack.type(member.entity());
        //? if >=26 {
        Entity made = type == null ? null : type.create(level, EntitySpawnReason.EVENT);
        //?} else {
        /*Entity made = type == null ? null : type.create(level);
        *///?}
        if (!(made instanceof Mob mob)) {
            if (made != null) made.discard();
            return new Taken(null, "is no mob");
        }
        if (!SpawnPlace.place(acup.gunfeel.Wiring.world(level), acup.gunfeel.EntityBody.of(mob), at.x, at.y, at.z, GameRandoms.of(level.getRandom()), count)) {
            mob.discard();
            return new Taken(null, "found no free place to stand");
        }
        // the game's own mobs come bare: no jockeys, no babies, no armour of the hour; another mod's as that mod makes them
        if (!EntityType.getKey(type).getNamespace().equals("minecraft")) {
            //? if >=26 {
            mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), EntitySpawnReason.EVENT, null);
            //?} else {
            /*mob.finalizeSpawn(level, level.getCurrentDifficultyAt(mob.blockPosition()), MobSpawnType.EVENT, null);
            *///?}
            mob.setBaby(false);
        }
        Taken t = take(mob, group, member, raid, true, true);
        if (t.bot == null) {
            mob.discard();
            return t;
        }
        level.addFreshEntity(mob);
        return t;
    }

    /** the line of the group a mob of this kind is taken by: the first of its kind, else null (its own tier's alone) */
    static BotGroup.@Nullable Member line(BotGroup group, Mob mob) {
        String kind = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString();
        for (BotGroup.Member m : group.members()) if (m.entity().equals(kind)) return m;
        return null;
    }
}
