package acup.gunfeel;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.hbm.items.ModItems;
import com.hbm.items.armor.FueledModArmorItem;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;

// What a loss costs the armour (SuitWear), after HurtTableCheck's table on the same server: charge, fuel and durability by
// the health lost, a deadly hit's too, a burst that hardly comes through, and NTM's own wear with the switch at ntm.
// PASS or FAIL a line, in wears.tsv beside the table.
final class WearCheck {
    private WearCheck() {
    }

    private static final List<String> OUT = new ArrayList<>();
    private static final List<HurtDoorBase.Loss> LOSSES = new ArrayList<>();
    private static int fails;
    private static List<Runnable> steps;
    // over the blows of a set: the health lost and the share of the plate it cost
    private static double lost, share;

    private static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    private static String f(String format, Object... of) {
        return String.format(Locale.ROOT, format, of);
    }

    private static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) steps.add(() -> {
        });
    }

    private static ServerPlayer target() {
        return HurtTableCheck.target;
    }

    private static HurtTableCheck.Kit kit(String name, Supplier<Item> head, Supplier<Item> chest, Supplier<Item> legs, Supplier<Item> feet) {
        return new HurtTableCheck.Kit(name, head, chest, legs, feet, 0F, 0F, false);
    }

    private static long left(ItemStack stack) {
        if (stack.getItem() instanceof FueledModArmorItem armor) return armor.getFill(stack);
        if (stack.getItem() instanceof ModArmorItem armor && armor.isPowered()) return armor.getCharge(stack);
        return stack.getMaxDamage() - stack.getDamageValue();
    }

    private static long whole(ItemStack stack) {
        if (stack.getItem() instanceof FueledModArmorItem armor) return armor.maxFuel();
        if (stack.getItem() instanceof ModArmorItem armor && armor.isPowered()) return armor.maxPower();
        return stack.getMaxDamage();
    }

    private static void wear(ServerPlayer p, HurtTableCheck.Kit kit) {
        for (EquipmentSlot slot : HurtTableCheck.WORN) {
            ItemStack stack = kit.of(slot);
            HurtTableCheck.full(stack);
            p.setItemSlot(slot, stack);
        }
    }

    private static void fresh(HurtTableCheck.Kit kit) {
        wear(target(), kit);
        SuitStates.clear();
        HurtDoorBase.forgetLedgers();
        HurtTableCheck.begin(kit);
    }

    /** one hurt; every piece must lose the health's share of it to the unit, a set {@code lasts} times longer than most */
    private static void hurt(String name, double lasts, Runnable act) {
        long[] before = new long[HurtTableCheck.WORN.length];
        ItemStack[] worn = new ItemStack[before.length];
        for (int i = 0; i < before.length; i++) {
            worn[i] = target().getItemBySlot(HurtTableCheck.WORN[i]);
            before[i] = left(worn[i]);
        }
        float health = target().getHealth();
        target().invulnerableTime = 0;
        act.run();
        double hp = health - target().getHealth();
        boolean ok = hp > 0;
        StringBuilder got = new StringBuilder(f("lost %.3f HP:", hp));
        for (int i = 0; i < before.length; i++) {
            long spent = before[i] - left(worn[i]);
            double want = hp * 0.005 / lasts * whole(worn[i]);
            ok &= Math.abs(spent - want) <= 1 + want * 1e-4;
            got.append(f(" %d of %d (want %.2f)", spent, whole(worn[i]), want));
            if (i == 1) share += (double) spent / whole(worn[i]);
        }
        lost += hp;
        check(name, ok, got.toString());
    }

    private static DamageSource anvil() {
        return new DamageSource(HurtTableCheck.level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DamageTypes.FALLING_ANVIL));
    }

    private static void set(HurtTableCheck.Kit kit, double lasts) {
        steps.add(() -> {
            fresh(kit);
            lost = share = 0;
        });
        for (int i = 0; i < 6; i++) {
            rest(25);
            steps.add(() -> hurt(kit.name() + ": a mob's blow", lasts, () -> HurtTableCheck.mobHit(30F)));
        }
        rest(25);
        steps.add(() -> {
            double twenty = share / lost * 20;
            // a unit a blow, by the roll
            double off = 6.0 / whole(target().getItemBySlot(EquipmentSlot.CHEST)) / lost * 20 + 1e-6;
            check(kit.name() + ": 20 HP", Math.abs(twenty - 0.1 / lasts) <= off, f("%.4f %% of the plate, by %.2f HP lost", twenty * 100, lost));
        });
    }

    /** the armour of one killed lies on the ground when the loss is told; a FakePlayer does not die */
    private static void deadly(HurtTableCheck.Kit kit) {
        steps.add(() -> {
            var level = HurtTableCheck.level;
            ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.nameUUIDFromBytes("wearDying".getBytes()), "wearDying"),
                    ClientInformation.createDefault());
            // one of its own: from a death on it waits for a respawn, and nobody of that connection is hurt
            p.connection = new FakePlayer(level, p.getGameProfile()).connection;
            p.connection.markClientLoaded();
            p.setGameMode(GameType.SURVIVAL);
            p.snapTo(target().getX(), target().getY(), target().getZ(), 0F, 0F);
            level.addNewPlayer(p);
            wear(p, kit);
            p.setHealth(1F);
            HurtDoorBase.forgetLedgers();
            LOSSES.clear();
            long full = whole(p.getItemBySlot(EquipmentSlot.CHEST));
            Item plate = p.getItemBySlot(EquipmentSlot.CHEST).getItem();
            var zombie = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.COMMAND);
            p.hurtServer(level, level.damageSources().mobAttack(zombie), 60F);
            double hp = LOSSES.stream().filter(l -> l.target() == EntityBody.of(p)).mapToDouble(l -> (double) l.health() + l.yellow() + l.shield()).sum();
            var dropped = level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(6), e -> e.getItem().is(plate));
            long spent = dropped.isEmpty() ? -1 : full - left(dropped.get(0).getItem());
            check(kit.name() + ": a deadly hit wears what fell",
                    p.isDeadOrDying() && dropped.size() == 1 && hp > 0 && Math.abs(spent - hp * 0.005 * full) <= 1 + spent * 1e-4,
                    f("dead %s, %d on the ground, %.3f HP, %d of %d", p.isDeadOrDying(), dropped.size(), hp, spent, full));
            level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(16)).forEach(ItemEntity::discard);
            level.removePlayerImmediately(p, Entity.RemovalReason.KILLED);
        });
        rest(5);
    }

    private static final HurtTableCheck.Gun GREASE = new HurtTableCheck.Gun("", ModItems.GUN_GREASEGUN::get, () -> XFactory9mm.p9_fmj);

    /** thirty rounds, two ticks apart, with what the suit spends by itself in those ticks */
    private static void burst(HurtTableCheck.Kit kit) {
        long[] before = {0};
        steps.add(() -> {
            fresh(kit);
            before[0] = left(target().getItemBySlot(EquipmentSlot.CHEST));
        });
        for (int i = 0; i < 30; i++) {
            steps.add(() -> HurtTableCheck.shoot(GREASE));
            rest(1);
        }
        rest(8);
        steps.add(() -> {
            ItemStack plate = target().getItemBySlot(EquipmentSlot.CHEST);
            double spent = (double) (before[0] - left(plate)) / whole(plate), hp = 100F - target().getHealth();
            check(kit.name() + ": a burst of a Grease Gun", hp > 0 && spent < 0.02, f("%.3f HP lost, %.4f %% of the plate", hp, spent * 100));
        });
    }

    /** a set of the table whose piece has nothing to wear by does not wear at all */
    private static void endless() {
        List<String> none = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ItemStack stack = new ItemStack(item);
            String name = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (HurtDoorRule.setName(name) != null && stack.has(DataComponents.EQUIPPABLE) && whole(stack) <= 0) none.add(name);
        }
        OUT.add("NOTE\tpieces without durability, charge or fuel\t" + none);
    }

    static void plan(List<Runnable> to, String table) {
        steps = to;
        var t51 = HurtTableCheck.kit("t51");
        var iron = HurtTableCheck.kit("iron");
        steps.add(() -> {
            HurtTableCheck.keys(Map.of("balance", "arms"));
            HurtDoorBase.onLoss(LOSSES::add);
            endless();
        });
        set(t51, 1);
        set(iron, 1);
        set(kit("cobalt", ModItems.COBALT_HELMET::get, ModItems.COBALT_PLATE::get, ModItems.COBALT_LEGS::get, ModItems.COBALT_BOOTS::get), 2.5);
        set(kit("dieselsuit", ModItems.DIESELSUIT_HELMET::get, ModItems.DIESELSUIT_PLATE::get, ModItems.DIESELSUIT_LEGS::get, ModItems.DIESELSUIT_BOOTS::get), 1);
        steps.add(() -> {
            fresh(iron);
            hurt("iron: an anvil wears the helmet no more than the rest", 1, () -> target().hurtServer(HurtTableCheck.level, anvil(), 20F));
        });
        rest(25);
        deadly(t51);
        burst(kit("fau", ModItems.FAU_HELMET::get, ModItems.FAU_PLATE::get, ModItems.FAU_LEGS::get, ModItems.FAU_BOOTS::get));
        rest(25);

        steps.add(() -> {
            HurtTableCheck.keys(Map.of("balance", "ntm"));
            fresh(iron);
            LOSSES.clear();
            HurtTableCheck.mobHit(30F);
            StringBuilder got = new StringBuilder();
            boolean ok = LOSSES.isEmpty();
            for (EquipmentSlot slot : HurtTableCheck.WORN) {
                int worn = target().getItemBySlot(slot).getDamageValue();
                ok &= worn == 7;
                got.append(worn).append(' ');
            }
            check("ntm: a quarter of the damage off every piece", ok, got + "told " + LOSSES);
        });
        rest(25);
        steps.add(() -> {
            HurtTableCheck.keys(Map.of("balance", "arms"));
            write(table);
            if (fails > 0) throw new IllegalStateException(fails + " of the wear's checks, see wears.tsv");
        });
    }

    private static void write(String table) {
        try {
            Files.write(Path.of(table).resolveSibling("wears.tsv"), OUT, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        OUT.forEach(System.out::println);
    }
}
