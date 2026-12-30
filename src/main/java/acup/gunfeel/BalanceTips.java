package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.hbm.items.armor.FueledModArmorItem;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.tool.SwordAbilityItem;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.Receiver;

import acup.gunfeel.HurtNumbers.ArmorSet;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * What guns, blades, armour and medicines tell of themselves while the one door is open (HurtDoor): health, not NTM's damage, its
 * thresholds and the game's armour points, which mean nothing to a player's hurt then. The numbers are HurtTips'. Written as
 * NTM writes its own lines, "name: number" in their colour. NTM's own
 * block of thresholds is left out in MixinHurtDoorTooltip. With the door shut every tooltip is as it was.
 */
public final class BalanceTips {
    private static final String KEY = "ntmgunfeel.tip.", BASE = "gui.weapon.baseDamage", LOADED = "gui.weapon.damageWithAmmo";
    private static final HurtDoorRule.Reads READS = new HurtDoorReads();
    //? if >=26 {
    private static final Holder<MobEffect> RESISTANCE = MobEffects.RESISTANCE, HEALTH = MobEffects.INSTANT_HEALTH;
    //?} else {
    /*private static final Holder<MobEffect> RESISTANCE = MobEffects.DAMAGE_RESISTANCE, HEALTH = MobEffects.HEAL;
    *///?}

    private BalanceTips() {
    }

    static void register() {
        // after NTM and the others: their lines are looked through
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, ItemTooltipEvent.class, e -> {
            if (HurtDoorBase.on() && e.getEntity() != null) change(e.getItemStack(), e.getEntity(), e.getToolTip());
            // NTM greys the plain lines of its own items only: the mod's are to look the same
            if (BuiltInRegistries.ITEM.getKey(e.getItemStack().getItem()).getNamespace().equals("ntmgunfeel")) grey(e.getToolTip());
        });
    }

    /** NTM's thresholds are not told: a player's hurt does not ask for them */
    public static boolean instead() {
        return HurtDoorBase.on();
    }

    static void change(ItemStack stack, Player reader, List<Component> lines) {
        if (stack.getItem() instanceof GunBaseNTItem) gun(lines, presses(stack, reader), bare(reader));
        List<Component> bonus = new ArrayList<>(), armor = armor(stack, bonus);
        if (!armor.isEmpty()) {
            dropArmorPoints(lines);
            // what a set brings goes under NTM's heading of it, if there is one
            int at = find(lines, SET);
            if (at >= 0) lines.addAll(at + 1, bonus);
            else if (!bonus.isEmpty()) {
                lines.add(line("bonus").withStyle(ChatFormatting.GOLD));
                lines.addAll(bonus);
            }
            lines.addAll(armor);
        }
        HurtTips.Blow blow = blow(stack, reader);
        if (blow != null) blade(lines, blow, bare(reader));
        lines.addAll(medicine(stack));
    }

    private static MutableComponent line(String key, Object... with) {
        return plain(Component.translatable(KEY + key, with));
    }

    /** a line in the colour of NTM's plain ones */
    static MutableComponent plain(MutableComponent line) {
        return line.withStyle(ChatFormatting.GRAY);
    }

    private static void grey(List<Component> lines) {
        for (int i = 1; i < lines.size(); i++) lines.set(i, com.hbm.util.TooltipStyle.defaultColor(lines.get(i), ChatFormatting.GRAY));
    }

    // a line under a heading, a step in as the game's own lines are
    private static MutableComponent step(Component line) {
        return Component.literal(" ").withStyle(line.getStyle()).append(line);
    }

    private static final String CONDITION = "gui.weapon.condition", SET = "armor.fullSetBonus", QUALITY = "gui.weapon.quality.";

    /** a line of what a gun is by itself, among NTM's: over its condition */
    public static void addOfGun(List<Component> lines, Component line) {
        int at = find(lines, CONDITION);
        if (at < 0) at = find(lines, QUALITY);
        lines.add(at < 0 ? lines.size() : at, line);
    }

    /** what acid does to armour: {@code hit}, what one hit of it takes off a set, 0 for a cloud */
    public static MutableComponent corrosion(float hit) {
        double most = HurtDoorBase.on() ? HurtNumbers.get().corrosion : acup.gunfeel.gas.GasRules.ACID_K_MAX;
        long top = Math.round(most * 100), one = Math.round(most * hit / acup.gunfeel.gas.GasRules.ACID_K_MAX * 100);
        return hit > 0F ? line("corrosion_hit", one, top) : line("corrosion", top);
    }

    /** a line that belongs under all NTM says of a gun */
    static void addUnderGun(List<Component> lines, List<Component> under) {
        int at = find(lines, QUALITY);
        lines.addAll(at < 0 ? lines.size() : at + 1, under);
    }

    private static int find(List<Component> lines, String start) {
        for (int i = 0; i < lines.size(); i++) {
            String key = key(lines.get(i));
            if (key != null && key.startsWith(start)) return i;
        }
        return -1;
    }

    // ---------------------------------------------------------------- guns

    /** a gun's receivers in the order its tooltip names them, each with what is loaded; null: nothing is known of it, NTM's lines stay */
    static List<HurtTips.@Nullable Press> presses(ItemStack stack, Player reader) {
        List<HurtTips.@Nullable Press> out = new ArrayList<>();
        GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
        ItemStack plain = new ItemStack(gun);
        for (int i = 0; i < gun.getConfigCount(); i++) {
            GunConfig config = gun.getConfig(stack, i);
            Receiver[] own = NtmApi.receivers(config, stack), made = NtmApi.receivers(gun.getConfig(plain, i), plain);
            for (int r = 0; r < own.length; r++) out.add(press(stack, plain, config, i, own[r], r < made.length ? made[r] : own[r], reader));
        }
        return out;
    }

    private static HurtTips.@Nullable Press press(ItemStack stack, ItemStack plain, GunConfig config, int index, Receiver own, Receiver made, Player reader) {
        // a powered armour's fists are a gun with no magazine at all: NTM's lines stay
        var magazine = own.getMagazine(stack);
        if (magazine == null) return null;
        Object loaded = magazine.getType(stack, reader.getInventory());
        if (loaded == null) return HurtTips.Press.EMPTY;
        if (!(loaded instanceof BulletConfig round)) return null;
        ShotTips.Told t = ShotTips.told(stack, plain, config, index, own, made, round);
        if (t == null) return null;
        return t.shot() == null ? HurtTips.Press.NONE : HurtTips.press(HurtNumbers.get(), t.shot(), t.strong(), t.count(), t.piece(), EntityBody.of(reader), READS);
    }

    private static boolean bare(Player reader) {
        for (EquipmentSlot slot : EquipmentSlot.values()) if (slot.isArmor() && !reader.getItemBySlot(slot).isEmpty()) return false;
        return !reader.hasEffect(RESISTANCE);
    }

    // NTM's two lines of each receiver give way to ours; two guns of a pair are told of once
    private static void gun(List<Component> lines, List<HurtTips.@Nullable Press> presses, boolean bare) {
        Set<String> told = new HashSet<>();
        int at = -1;
        for (int i = 0; i < lines.size(); i++) {
            String key = key(lines.get(i));
            if (BASE.equals(key)) at++;
            else if (!LOADED.equals(key)) continue;
            HurtTips.Press p = at >= 0 && at < presses.size() ? presses.get(at) : null;
            if (p == null) continue;
            lines.remove(i--);
            if (!BASE.equals(key)) continue;
            List<Component> ours = shot(p, bare);
            if (!told.add(String.join("\n", ours.stream().map(Component::getString).toList()))) continue;
            lines.addAll(i + 1, ours);
            i += ours.size();
        }
    }

    private static List<Component> shot(HurtTips.Press p, boolean bare) {
        if (p == HurtTips.Press.EMPTY) return List.of();
        if (p.shot() == null) return List.of(line("harmless"));
        List<Component> out = new ArrayList<>();
        var pieces = p.pieces();
        if (pieces == null) {
            out.add(line("mob", HurtTips.shown(p.mob())));
            out.add(line(!p.most() ? "bare" : p.shot().hit() == null ? "blast_most" : "bare_most", HurtTips.shown(p.bare())));
            if (!bare) out.add(line("me", HurtTips.shown(p.me())));
        } else {
            out.add(line("drops", pieces.count(), HurtTips.shown(pieces.bare())));
            if (!bare) out.add(line("drops_me", HurtTips.shown(pieces.me())));
            out.add(bare ? line("flash", HurtTips.shown(p.bare())) : line("flash_me", HurtTips.shown(p.bare()), HurtTips.shown(p.me())));
        }
        out.add(p.shot().left() < 1 ? line("reach", HurtTips.shown(p.shot().full())) : line("reach_any"));
        return out;
    }

    // ---------------------------------------------------------------- blades

    /** a whole blow with what strikes harder than the bare hand; null: it does not, or it is a gun */
    static HurtTips.@Nullable Blow blow(ItemStack stack, Player reader) {
        if (stack.isEmpty() || stack.getItem() instanceof GunBaseNTItem) return null;
        double hand = reader.getAttributeBaseValue(Attributes.ATTACK_DAMAGE);
        double[] damage = {hand}, speed = {reader.getAttributeBaseValue(Attributes.ATTACK_SPEED)};
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (modifier.operation() != AttributeModifier.Operation.ADD_VALUE) return;
            if (attribute.is(Attributes.ATTACK_DAMAGE)) damage[0] += modifier.amount();
            else if (attribute.is(Attributes.ATTACK_SPEED)) speed[0] += modifier.amount();
        });
        if (!(damage[0] > hand)) return null;
        double whole = Attributes.ATTACK_DAMAGE.value().sanitizeValue(damage[0]);
        // the game's own Sharpness
        for (var e : stack.getEnchantments().entrySet()) if (e.getKey().is(Enchantments.SHARPNESS)) whole += 0.5 + 0.5 * e.getIntValue();
        boolean runs = !(stack.getItem() instanceof SwordAbilityItem sword) || sword.canOperate(stack);
        return HurtTips.blow(HurtNumbers.get(), BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), whole, 20 / Math.max(0.1, speed[0]), runs, EntityBody.of(reader), READS);
    }

    // in the place of the game's line of the damage; its line of the speed goes where the arm is slower than it says
    private static void blade(List<Component> lines, HurtTips.Blow blow, boolean bare) {
        List<Component> ours = new ArrayList<>();
        ours.add(line("blow", HurtTips.shown(blow.bare())));
        if (!bare) ours.add(line("me", HurtTips.shown(blow.me())));
        if (blow.rest() > 0) ours.add(line("slow", HurtTips.shown(blow.rest())));
        if (blow.stun() > 0) ours.add(line("stun", HurtTips.shown(blow.stun())));
        if (blow.drink() > 0) ours.add(line("drink", HurtTips.number(blow.drink())));
        int at = -1;
        for (int i = 0; i < lines.size(); i++) if (tells(lines.get(i), DAMAGE)) {
            lines.remove(i);
            if (at < 0) at = i;
            i--;
        }
        if (blow.rest() > 0) lines.removeIf(l -> tells(l, SPEED));
        if (at < 0) lines.addAll(ours);
        // under the game's heading
        else for (Component l : ours) lines.add(at++, step(l.copy().withStyle(ChatFormatting.DARK_GREEN)));
    }

    private static final Set<String> DAMAGE = Set.of(Attributes.ATTACK_DAMAGE.value().getDescriptionId()), SPEED = Set.of(Attributes.ATTACK_SPEED.value().getDescriptionId());

    // ---------------------------------------------------------------- armour

    /** {@code bonus} gets what the full set brings besides its protection */
    static List<Component> armor(ItemStack stack, List<Component> bonus) {
        //? if >=26 {
        var worn = stack.get(DataComponents.EQUIPPABLE);
        if (worn == null) return List.of();
        EquipmentSlot slot = worn.slot();
        boolean wears = worn.damageOnHurt();
        //?} else {
        /*var worn = net.minecraft.world.item.Equipable.get(stack);
        if (worn == null) return List.of();
        EquipmentSlot slot = worn.getEquipmentSlot();
        // as SuitWear asks it: elytra and the like do not wear by hits
        var own = com.hbm.backport.item.armor.Equippable.get(stack);
        boolean wears = stack.getItem() instanceof net.minecraft.world.item.ArmorItem && (own == null || own.damageOnHurt());
        *///?}
        if (slot.getType() != EquipmentSlot.Type.HUMANOID_ARMOR) return List.of();
        HurtNumbers n = HurtNumbers.get();
        ArmorSet set = HurtTips.setOf(n, BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(), HurtDoorReads.guard(stack, slot));
        if (set == null) return List.of();
        double[] times = HurtTips.times(n, set, !(stack.getItem() instanceof ModArmorItem armor) || armor.isEnabled(stack));
        List<Component> out = new ArrayList<>();
        out.add(line("protection").withStyle(ChatFormatting.GOLD));
        List<HurtKind> strong = HurtTips.side(times, true), weak = HurtTips.side(times, false);
        for (int i = 0; i < times.length; i++) {
            HurtKind kind = HurtTips.KINDS.get(i);
            MutableComponent of = plain(times(times, i));
            if (strong.contains(kind)) of.withStyle(ChatFormatting.GREEN);
            else if (weak.contains(kind)) of.withStyle(ChatFormatting.RED);
            out.add(step(of));
        }
        var apex = set.apex();
        if (apex != null) {
            bonus.add(step(line("bonus_gun", HurtTips.shown(apex.hit()))));
            if (apex.blade() != 1) bonus.add(step(line("bonus_blade", HurtTips.shown(apex.blade()))));
            bonus.add(step(line("bonus_cap", HurtTips.shown(apex.capHp()), HurtTips.shown(apex.capTicks() / 20.0))));
            bonus.add(step(line("bonus_shock", HurtTips.shown(n.shockTicks() / 20.0), Math.round((1 - apex.shockHold()) * 100))));
        }
        lasts(out, n, set, stack, wears);
        return out;
    }

    private static MutableComponent times(double[] times, int kind) {
        Component name = kind(HurtTips.KINDS.get(kind));
        return Double.isInfinite(times[kind]) ? Component.translatable(KEY + "times_all", name) : Component.translatable(KEY + "times", name, HurtTips.shown(times[kind]));
    }

    private static Component kind(HurtKind kind) {
        return Component.translatable(KEY + "kind." + kind.name().toLowerCase(java.util.Locale.ROOT));
    }

    // of the same whole the wear is counted by: a battery put into a suit makes it last longer
    private static void lasts(List<Component> out, HurtNumbers n, ArmorSet set, ItemStack stack, boolean wears) {
        String key;
        double left;
        if (stack.getItem() instanceof FueledModArmorItem armor) {
            key = "lasts_fuel";
            left = (double) armor.getFill(stack) / armor.maxFuel();
        } else if (stack.getItem() instanceof ModArmorItem armor && armor.isPowered()) {
            key = "lasts_charge";
            left = (double) armor.getCharge(stack) / armor.maxPower();
        } else if (wears && stack.isDamageableItem()) {
            key = "lasts";
            left = 1 - (double) stack.getDamageValue() / stack.getMaxDamage();
        } else return;
        int unbreaking = 0;
        for (var e : stack.getEnchantments().entrySet()) if (e.getKey().is(Enchantments.UNBREAKING)) unbreaking = e.getIntValue();
        out.add(line(key, Math.round(HurtTips.lasts(n, set, left, unbreaking))));
    }

    // The game's lines of armour and toughness, and the heading ("When on Body:") left with nothing under it. What else the
    // piece gives (speed, no knockback) stays
    static void dropArmorPoints(List<Component> lines) {
        Set<String> points = Set.of(Attributes.ARMOR.value().getDescriptionId(), Attributes.ARMOR_TOUGHNESS.value().getDescriptionId());
        if (!lines.removeIf(l -> tells(l, points))) return;
        for (int i = lines.size() - 1; i >= 0; i--) {
            String key = key(lines.get(i));
            if (key == null || !key.startsWith("item.modifiers.")) continue;
            if (i + 1 < lines.size() && !blank(lines.get(i + 1)) && modifier(lines.get(i + 1))) continue;
            lines.remove(i);
            if (i > 0 && blank(lines.get(i - 1))) lines.remove(--i);
        }
    }

    private static boolean blank(Component line) {
        return line.getString().isBlank();
    }

    private static boolean modifier(Component line) {
        return tells(line, null);
    }

    // a line of an attribute, with its name among what the line is filled with; null: of any
    private static boolean tells(Component line, @Nullable Set<String> attributes) {
        if (line.getContents() instanceof TranslatableContents t) for (Object o : t.getArgs()) {
            if (!(o instanceof Component c)) continue;
            String key = key(c);
            if (key != null && (attributes == null ? key.startsWith("attribute.name.") : attributes.contains(key))) return true;
        }
        for (Component part : line.getSiblings()) if (tells(part, attributes)) return true;
        return false;
    }

    private static @Nullable String key(Component line) {
        return line.getContents() instanceof TranslatableContents t ? t.getKey() : null;
    }

    // ---------------------------------------------------------------- medicines

    /** what a medicine gives one in a fight with people, and the pause it starts for them all; none: it is no medicine */
    static List<Component> medicine(ItemStack stack) {
        double part = 1;
        String id = null;
        if (stack.is(Items.GOLDEN_APPLE)) id = "golden_apple";
        else if (stack.is(Items.ENCHANTED_GOLDEN_APPLE)) id = "enchanted_apple";
        else if (stack.is(Items.POTION)) {
            var potion = stack.get(DataComponents.POTION_CONTENTS);
            if (potion != null) for (MobEffectInstance effect : potion.getAllEffects()) if (effect.is(HEALTH)) {
                id = "potion_heal2";
                // the table's is of the second level
                part = effect.getAmplifier() > 0 ? 1 : 0.5;
            }
        } else {
            var name = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (name.getNamespace().equals("hbm")) id = name.getPath();
        }
        double[] v = id == null ? null : HurtNumbers.get().row("med", id);
        return v == null || v.length < 3 ? List.of() : List.of(line("medicine", HurtTips.shown(v[0] * part), HurtTips.shown(v[1])), line("medicine_pause", HurtTips.shown(v[2])));
    }
}
