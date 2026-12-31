package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.hbm.handler.ArmorModHandler;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.armor.ModPadsItem;

import acup.ntmarms.host.Body;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/** What the one door's rule (HurtDoorRule) asks of the game and of NTM: the armour worn, its charge and inserts, the blow. */
final class HurtDoorReads implements HurtDoorRule.Reads {
    HurtDoorReads() {
        HurtDoorBase.charged(round -> round == com.hbm.items.weapon.sedna.factory.XFactoryAccelerator.tau_uranium_charge);
    }

    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    @Override
    public HurtWhat.Clues clues(Object hurt, float arrived) {
        return new HurtDoor.Source((DamageSource) hurt, arrived);
    }

    @Override
    public boolean is(Object hurt, int what) {
        return BalanceArmorBase.HurtPort.HURTS.is(hurt, what);
    }

    private static @Nullable Body striker(Object hurt) {
        return new HurtDoor.Source((DamageSource) hurt, 0F).strikerBody();
    }

    @Override
    public double blocks(Body target, Object hurt) {
        Body by = striker(hurt);
        if (by == null) return 0;
        double x = by.x() - target.x(), y = by.y() - target.y(), z = by.z() - target.z();
        return Math.sqrt(x * x + y * y + z * z);
    }

    @Override
    public double swing(Object hurt) {
        // the game sets the hand's rest back only after the hurt; a bayonet strikes by its gun's own clock
        var source = (DamageSource) hurt;
        return source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK) && source.getEntity() instanceof Player by && source.getDirectEntity() == by
                && !(by.getMainHandItem().getItem() instanceof com.hbm.items.weapon.sedna.GunBaseNTItem) ? by.getAttackStrengthScale(0.5F) : 1;
    }

    // NTM takes the charge of a blow after its hurt, so the one asked here is the one it strikes with
    @Override
    public boolean powered(Object hurt) {
        ItemStack weapon = ((DamageSource) hurt).getWeaponItem();
        return weapon == null || !(weapon.getItem() instanceof com.hbm.items.tool.SwordAbilityItem sword) || sword.canOperate(weapon);
    }

    @Override
    public @Nullable Body owner(Object hurt) {
        Body by = striker(hurt);
        return by != null && by.player() ? by : null;
    }

    @Override
    public @Nullable Object round(Object hurt) {
        return HurtDoor.roundOf((DamageSource) hurt);
    }

    @Override
    public double uncovered(Body target) {
        return BlastParts.uncovered(EntityBody.entity(target));
    }

    @Override
    public float pads(Body target, Object hurt) {
        float left = 1F;
        LivingEntity e = (LivingEntity) EntityBody.entity(target);
        for (EquipmentSlot slot : WORN) {
            ItemStack armor = e.getItemBySlot(slot);
            if (armor.isEmpty() || !modded(armor)) continue;
            for (int i = 0; i < ArmorModHandler.MOD_SLOTS; i++)
                if (ArmorModHandler.modItem(armor, i) instanceof ModPadsItem pads) left = pads.modDamage(e, (DamageSource) hurt, left, armor);
        }
        return left;
    }

    private static boolean modded(ItemStack armor) {
        //? if >=26 {
        return ArmorModHandler.hasMods(armor);
        //?} else {
        /*return ArmorModHandler.hasMods((com.hbm.backport.ItemInstance) (Object) armor); // DE's mixin puts it on ItemStack
        *///?}
    }

    @Override
    public HurtDoorRule.Worn worn(Body player) {
        LivingEntity e = (LivingEntity) EntityBody.entity(player);
        HurtDoorRule.Piece[] pieces = new HurtDoorRule.Piece[4];
        List<String> inserts = List.of();
        boolean on = true;
        int protection = 0, projectile = 0, blast = 0, fire = 0;
        for (int i = 0; i < 4; i++) {
            ItemStack stack = e.getItemBySlot(WORN[i]);
            if (stack.isEmpty()) continue;
            pieces[i] = new HurtDoorRule.Piece(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), guard(stack, WORN[i]));
            if (stack.getItem() instanceof ModArmorItem armor && !armor.isEnabled(stack)) on = false;
            if (stack.isEnchanted()) {
                protection += level(e, stack, Enchantments.PROTECTION);
                projectile += level(e, stack, Enchantments.PROJECTILE_PROTECTION);
                blast += level(e, stack, Enchantments.BLAST_PROTECTION);
                fire += level(e, stack, Enchantments.FIRE_PROTECTION);
            }
            if (!modded(stack)) continue;
            if (inserts.isEmpty()) inserts = new ArrayList<>();
            for (int slot = 0; slot < ArmorModHandler.MOD_SLOTS; slot++) {
                var insert = ArmorModHandler.modItem(stack, slot);
                if (insert != null && insert != net.minecraft.world.item.Items.AIR) inserts.add(BuiltInRegistries.ITEM.getKey(insert).getPath());
            }
        }
        // NTM's own word on the charge is no with a shock too: the pieces are asked. A set may do without its helmet, or take another
        // set's piece for its own: NTM knows which
        ModArmorItem.Suit suit = SuitShock.worn(e);
        boolean whole = suit != null;
        if (whole) {
            var bonus = com.hbm.items.armor.ArmorFullSetBonus.get(suit);
            boolean bare = bonus != null && bonus.noHelmet();
            on = true;
            for (EquipmentSlot slot : WORN) {
                ItemStack stack = e.getItemBySlot(slot);
                if (!(bare && slot == EquipmentSlot.HEAD) && stack.getItem() instanceof ModArmorItem armor && !armor.isEnabled(stack)) on = false;
            }
        }
        return new HurtDoorRule.Worn(pieces[0], pieces[1], pieces[2], pieces[3], whole, on, whole && on && e instanceof Player p && SuitShock.flying(p), protection, projectile,
                blast, fire, inserts);
    }

    @Override
    public boolean shocked(Body player) {
        return SuitShock.on((LivingEntity) EntityBody.entity(player));
    }

    @Override
    public double corrosion(Body target) {
        return acup.ntmarms.gas.GasServer.corrosion((LivingEntity) EntityBody.entity(target));
    }

    @Override
    public void struck(Body target, boolean shocks, boolean attack) {
        SuitShock.struck((LivingEntity) EntityBody.entity(target), shocks, attack);
    }

    private static int level(LivingEntity e, ItemStack stack, ResourceKey<Enchantment> which) {
        return e.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(which).map(stack::getEnchantmentLevel).orElse(0);
    }

    // what the game says of a piece: asked by the table of a set it has no line for
    static HurtNumbers.Guard guard(ItemStack stack, EquipmentSlot slot) {
        double[] v = new double[2];
        stack.forEachModifier(slot, (attribute, modifier) -> {
            if (attribute.is(Attributes.ARMOR)) v[0] += modifier.amount();
            else if (attribute.is(Attributes.ARMOR_TOUGHNESS)) v[1] += modifier.amount();
        });
        // of the whole set: a chestplate has about two fifths of its points
        double share = slot == EquipmentSlot.CHEST || slot == EquipmentSlot.LEGS ? 0.35 : 0.15;
        return new HurtNumbers.Guard(v[0] / share, v[1] * 4, 0, 0);
    }
}
