package acup.gunfeel;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.HashMap;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

import com.hbm.handler.ArmorModHandler;
import com.hbm.items.armor.ArmorSuitEffects;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.armor.ModInsertItem;
import com.hbm.items.food.MedicalSyringeItem;

import acup.gunfeel.mixin.mc.LivingEntityAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The healing rules (HealRule) in the game. Who is in a fight is told by the door's losses. NTM's medicines, the apples
 * and the healing potions of one in a fight become a dose over some seconds; every other heal is weighed in
 * LivingHealEvent. While the pause lasts the medicines are on the game's cooldown and the one holding any is told how
 * long. Hearts, NTM's shield and yellow hearts are held to their common most at all times.
 *
 * <p>The inserts of the armour, which the door counts without NTM's modDamage, wear here by NTM's own code; and the
 * game's shield holds only its share of a hurt.
 *
 * <p>With the door shut nothing here is done.
 */
public final class HealFight {
    private HealFight() {
    }

    private static HealRule rule() {
        return BalanceKit.Fights.RULE;
    }

    private static long now(LivingEntity e) {
        return e.level().getGameTime();
    }

    /** {@code e} is a player on the server whom the rules of a fight hold now */
    private static @Nullable ServerPlayer fighter(LivingEntity e) {
        return e instanceof ServerPlayer p && BalanceKit.fighting(p) ? p : null;
    }

    static void register() {
        HurtDoorBase.onLoss(HealFight::lost);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.LOWEST, false, LivingHealEvent.class, HealFight::heals);
        bus.addListener(EventPriority.LOWEST, false, LivingShieldBlockEvent.class, HealFight::blocks);
        // nothing has called the death off, the armour is still worn
        bus.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, HealFight::dies);
        bus.addListener(MobEffectEvent.Applicable.class, HealFight::appleGives);
        bus.addListener(LivingEntityUseItemEvent.Finish.class, HealFight::eaten);
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && waits(p) > 0 && medicine(e.getItemStack())) {
                tell(p, p);
                e.setCanceled(true);
            }
        });
        bus.addListener(PlayerTickEvent.Post.class, e -> tick(e.getEntity()));
        bus.addListener(PlayerEvent.PlayerRespawnEvent.class, e -> {
            if (HurtDoorBase.on() && !e.isEndConquered()) rule().forget(e.getEntity().getUUID());
        });
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> SHOWN.remove(e.getEntity().getUUID()));
        bus.addListener(ServerTickEvent.Post.class, e -> {
            if (e.getServer().getTickCount() % 200 == 0 && HurtDoorBase.on()) rule().sweep(e.getServer().overworld().getGameTime());
        });
        // another world in the same game starts its ticks anew
        bus.addListener(ServerStoppedEvent.class, e -> {
            SHOWN.clear();
            wornBy = null;
            if (HurtDoorBase.on()) rule().clear();
        });
    }

    private static void lost(HurtDoorBase.Loss loss) {
        if (!(EntityBody.entity(loss.target()) instanceof ServerPlayer p)) return;
        if (HealRule.fights(loss)) rule().struck(p.getUUID(), now(p));
        else rule().hurt(p.getUUID(), now(p));
        wearBy(p, hurtNow(p));
    }

    // A killing hurt's loss is told when it is all over (26.2: the armour has dropped by then, so it wears before the death)
    // or before the death (1.21.1): whichever comes first wears the inserts, once

    /** the last hurt whose wear is done; the server's thread alone */
    private static @Nullable DamageContainer wornBy;

    private static @Nullable DamageContainer hurtNow(ServerPlayer p) {
        var hurts = ((LivingEntityAccess) p).gunfeel$hurts();
        return hurts == null || hurts.isEmpty() ? null : hurts.peek();
    }

    private static void dies(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !HurtDoorBase.on()) return;
        DamageContainer hurt = hurtNow(p);
        if (hurt == null || HurtDoor.mark(hurt) == null) return;
        wearBy(p, hurt);
    }

    private static void wearBy(ServerPlayer p, @Nullable DamageContainer hurt) {
        if (hurt != null && hurt == wornBy) return;
        wear(p);
        // after it: the ERA's own blast may have hurt somebody meanwhile
        wornBy = hurt;
    }

    // ---------------------------------------------------------------- medicines

    public static final String BLOOD = HealRule.IV_BLOOD;

    /** NTM's medicine {@code id} heals {@code who}: in a fight by the rule, else {@code ntm} */
    public static void dose(LivingEntity who, String id, Runnable ntm) {
        ServerPlayer p = fighter(who);
        if (p == null) ntm.run();
        else rule().take(p.getUUID(), now(p), rule().dose(id));
    }

    /** the rule's name of what heals at once among NTM's syringes, or null */
    public static @Nullable String medicine(MedicalSyringeItem.Type type) {
        return switch (type) {
            case STIMPAK -> HealRule.STIMPAK;
            case SUPER_STIMPAK -> HealRule.SUPER_STIMPAK;
            case MED_BAG -> HealRule.MED_BAG;
            default -> null;
        };
    }

    /** {@code by} may not give {@code who} a medicine now: the pause of the last one lasts. It is told how long. */
    public static boolean refuses(LivingEntity who, LivingEntity by) {
        if (!(who instanceof ServerPlayer p) || waits(p) <= 0) return false;
        if (by instanceof ServerPlayer giver) tell(giver, p);
        return true;
    }

    /** {@code who} is in a fight: a stimpak's price is its pause there */
    public static boolean fights(LivingEntity who) {
        return fighter(who) != null;
    }

    private static int waits(ServerPlayer p) {
        return HurtDoorBase.on() ? rule().waits(p.getUUID(), now(p)) : 0;
    }

    private static void tell(ServerPlayer whom, ServerPlayer of) {
        var text = Component.translatable("message.ntmgunfeel.heal_wait", (waits(of) + 19) / 20);
        //? if >=26 {
        whom.sendOverlayMessage(text);
        //?} else {
        /*whom.displayClientMessage(text, true);
        *///?}
    }

    /** AWESOME's Resistance: III for 20 s (NTM: X for 50 s); the rest of its effects are NTM's */
    public static MobEffectInstance awesome(LivingEntity who, MobEffectInstance effect) {
        if (!(who instanceof Player) || !HurtDoorBase.on() || !effect.is(RESISTANCE)) return effect;
        double[] v = HurtNumbers.get().row("heal", "awesome");
        return v == null ? effect : new MobEffectInstance(RESISTANCE, (int) (v[1] * 20), (int) v[0] - 1);
    }

    private static final net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> RESISTANCE =
            //? if >=26 {
            MobEffects.RESISTANCE;
            //?} else {
            /*MobEffects.DAMAGE_RESISTANCE;
            *///?}

    private static @Nullable String apple(ItemStack stack) {
        return stack.is(Items.GOLDEN_APPLE) ? HealRule.APPLE : stack.is(Items.ENCHANTED_GOLDEN_APPLE) ? HealRule.ENCHANTED_APPLE : null;
    }

    // eaten in a fight an apple heals by the rule: its regeneration and yellow hearts do not come
    private static void appleGives(MobEffectEvent.Applicable e) {
        ServerPlayer p = fighter(e.getEntity());
        MobEffectInstance effect = e.getEffectInstance();
        if (p == null || effect == null || !effect.is(MobEffects.REGENERATION) && !effect.is(MobEffects.ABSORPTION)) return;
        // the bite is over, its effects are being given
        if (p.isUsingItem() && p.getUseItemRemainingTicks() <= 0 && apple(p.getUseItem()) != null) e.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    private static void eaten(LivingEntityUseItemEvent.Finish e) {
        ServerPlayer p = fighter(e.getEntity());
        String apple = p == null ? null : apple(e.getItem());
        if (apple != null) rule().take(p.getUUID(), now(p), rule().dose(apple));
    }

    // ---------------------------------------------------------------- every other heal

    private static void heals(LivingHealEvent e) {
        ServerPlayer p = e.getEntity() instanceof ServerPlayer s ? fighter(s) : null;
        HealRule.Source source = HealRule.source();
        if (p == null || source == HealRule.Source.COUNTED) return;
        float hp = e.getAmount(), left = 0F;
        if (source == HealRule.Source.POTION) rule().take(p.getUUID(), now(p), rule().potion(hp));
        else if (source != HealRule.Source.FOOD && hp >= HealRule.DOSE) rule().take(p.getUUID(), now(p), rule().unknown(hp));
        else left = rule().restored(p.getUUID(), now(p), hp);
        if (left > 0F) e.setAmount(left);
        else e.setCanceled(true);
    }

    // Bismuth's regeneration by the table: NTM gives the effect anew every tick, so the tick it would heal on never comes
    private static void bySet(ServerPlayer p) {
        if (p.tickCount % 20 != 0 || !p.isHurt() || !ArmorSuitEffects.hasFullSet(p, ModArmorItem.Suit.BISMUTH) || SuitShock.on(p)) return;
        BalanceKit.heal(p, rule().restored(p.getUUID(), now(p), rule().regen("bismuth")));
    }

    /** the hunger bar heals {@code p} now, if it is hurt at all */
    public static boolean feeds(Player p) {
        return !HurtDoorBase.on() || p.level().isClientSide() || rule().feeds(p.getUUID(), now(p));
    }

    /** runs {@code heals}, its healing being {@code source}'s */
    private static void from(HealRule.Source source, Runnable heals) {
        var was = HealRule.source(source);
        try {
            heals.run();
        } finally {
            HealRule.source(was);
        }
    }

    public static void fed(Runnable tick) {
        from(HealRule.Source.FOOD, tick);
    }

    public static void potion(Runnable heal) {
        from(HealRule.Source.POTION, heal);
    }

    // ---------------------------------------------------------------- the game's shield, the inserts

    private static void blocks(LivingShieldBlockEvent e) {
        if (!e.getBlocked() || !(e.getEntity() instanceof ServerPlayer)) return;
        HurtDoorBase.Mark mark = HurtDoor.mark(e.getDamageContainer());
        Float share = mark == null ? null : HealRule.blocks(HurtNumbers.get(), mark.what);
        if (share != null && share < 1F) e.setBlockedDamage(e.getBlockedDamage() * share);
    }

    // The door has counted the insert and passed NTM's modDamage by, where it wears by one a hit, breaks, and the ERA
    // goes off. What it makes of the damage is let go.
    private static void wear(ServerPlayer p) {
        for (EquipmentSlot slot : ARMOR) {
            ItemStack armor = p.getItemBySlot(slot);
            if (armor.isEmpty() || !(ArmorModHandler.modItem(armor, ArmorModHandler.KEVLAR) instanceof ModInsertItem insert)) continue;
            var before = mods(armor);
            insert.modDamage(p, p.damageSources().generic(), 0F, armor);
            if (mods(armor) != before) ArmorModHandler.equipmentChanged(p);
        }
    }

    private static Object mods(ItemStack armor) {
        //? if >=26 {
        return ArmorModHandler.mods(armor);
        //?} else {
        /*return ArmorModHandler.mods((com.hbm.backport.ItemInstance) (Object) armor); // DE's mixin puts it on ItemStack
        *///?}
    }

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    // ---------------------------------------------------------------- the most of the bonuses

    /** HP the hearts and the like add to {@code p}'s own, as held */
    private static float hearts(Player p) {
        var health = p.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return 0F;
        double sum = 0;
        for (AttributeModifier m : health.getModifiers()) if (m.operation() == AttributeModifier.Operation.ADD_VALUE && m.amount() > 0) sum += m.amount();
        return (float) HealRule.eased(sum, rule().bonus());
    }

    /** the most of NTM's shield on {@code p}: {@code most} without the hearts */
    public static float shield(Player p, float most) {
        return HurtDoorBase.on() ? rule().shield(hearts(p), most) : most;
    }

    private static void hold(Player p) {
        boolean on = HurtDoorBase.on();
        cap(p, Attributes.MAX_HEALTH, on ? rule().bonus() : Double.NaN);
        //? if >=26 {
        cap(p, Attributes.MAX_ABSORPTION, on ? rule().yellow(hearts(p), NtmApi.player(p).shieldCapacity(p)) : Double.NaN);
        //?} else {
        /*cap(p, Attributes.MAX_ABSORPTION, on ? rule().yellow(hearts(p), NtmApi.player(p).getEffectiveMaxShield(p)) : Double.NaN);
        *///?}
    }

    private static void cap(Player p, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, double most) {
        if (p.getAttribute(attribute) instanceof HealthCap capped) capped.gunfeel$cap(most);
    }

    // ---------------------------------------------------------------- the tick, what the player sees

    // the medicines by their cooldown's name: the item's
    private static final List<Identifier> MEDICINES = List.of(Identifier.fromNamespaceAndPath("hbm", HealRule.STIMPAK),
            Identifier.fromNamespaceAndPath("hbm", HealRule.SUPER_STIMPAK), Identifier.fromNamespaceAndPath("hbm", HealRule.MED_BAG),
            Identifier.fromNamespaceAndPath("hbm", HealRule.IV_BLOOD), Identifier.withDefaultNamespace("golden_apple"),
            Identifier.withDefaultNamespace("enchanted_golden_apple"));
    private static final Identifier POTIONS = Identifier.withDefaultNamespace("potion");

    static boolean medicine(ItemStack stack) {
        return !stack.isEmpty() && (MEDICINES.contains(BuiltInRegistries.ITEM.getKey(stack.getItem())) || healingPotion(stack));
    }

    private static boolean healingPotion(ItemStack stack) {
        if (!stack.is(Items.POTION)) return false;
        var potion = stack.get(DataComponents.POTION_CONTENTS);
        //? if >=26 {
        if (potion != null) for (MobEffectInstance effect : potion.getAllEffects()) if (effect.is(MobEffects.INSTANT_HEALTH)) return true;
        //?} else {
        /*if (potion != null) for (MobEffectInstance effect : potion.getAllEffects()) if (effect.is(MobEffects.HEAL)) return true;
        *///?}
        return false;
    }

    /** What a player's client has been told: the cooldowns until {@code to}, the potions' too. */
    private record Shown(ServerPlayer player, int to, boolean potions) {
    }

    private static final Map<UUID, Shown> SHOWN = new HashMap<>();

    static void tick(Player player) {
        hold(player);
        if (!(player instanceof ServerPlayer p)) return;
        if (HurtDoorBase.on() && !p.isDeadOrDying()) {
            BalanceKit.heal(p, rule().step(p.getUUID()));
            bySet(p);
        }
        show(p);
    }

    /** the game's cooldown of the item {@code id} for {@code ticks}, or none */
    private static void cooldown(ServerPlayer p, Identifier id, int ticks) {
        //? if >=26 {
        var what = id;
        //?} else {
        /*var what = BuiltInRegistries.ITEM.get(id);
        *///?}
        if (ticks <= 0) p.getCooldowns().removeCooldown(what);
        else p.getCooldowns().addCooldown(what, ticks);
    }

    private static void show(ServerPlayer p) {
        Shown was = SHOWN.get(p.getUUID());
        int waits = waits(p);
        if (waits <= 0 && was == null) return;
        // all potions share one cooldown: it is there only while one that heals is in the hand
        boolean potions = waits > 0 && (healingPotion(p.getMainHandItem()) || healingPotion(p.getOffhandItem()));
        Shown now = waits <= 0 ? null : new Shown(p, (int) (now(p) + waits), potions);
        if (!Objects.equals(was, now)) {
            boolean same = was != null && now != null && was.player() == p && was.to() == now.to();
            if (!same) for (Identifier id : MEDICINES) {
                cooldown(p, id, now == null ? 0 : waits);
            }
            if (potions) cooldown(p, POTIONS, waits);
            else if (was != null && was.potions()) cooldown(p, POTIONS, 0);
            if (now == null) SHOWN.remove(p.getUUID());
            else SHOWN.put(p.getUUID(), now);
        }
        if (now != null && p.tickCount % 10 == 0 && (medicine(p.getMainHandItem()) || medicine(p.getOffhandItem()))) tell(p, p);
    }
}
