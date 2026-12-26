package acup.gunfeel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;

import com.hbm.extprop.PlayerState;
import com.hbm.handler.ArmorModHandler;
import com.hbm.items.ModItems;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// The healing rules (HealFight) on a dedicated server, with the real medicines, apples, totems, hearts and inserts: in a
// fight between people, against a mob, out of any, and with the switch at ntm, where all of it must be NTM's and the
// game's. PASS or FAIL a line: ./gradlew runCheckHeals -PnoAssets
public final class HealCheck {
    public static final String PROPERTY = "ntmgunfeel.checkHeals";
    private static final BlockPos O = new BlockPos(0, 120, 0);
    private static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private HealCheck() {
    }

    private static final List<Runnable> STEPS = new ArrayList<>();
    private static final List<String> LINES = new ArrayList<>();
    private static int fails;
    private static ServerLevel level;
    private static FakePlayer target, other;
    private static LivingEntity mob;

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            level = started.getServer().overworld();
            StandSprint.start(started.getServer());
            int[] at = {0};
            try {
                setup();
                plan();
            } catch (Throwable t) {
                crashed(file, t);
            }
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                try {
                    if (at[0] < STEPS.size()) {
                        // nobody's connection ticks a FakePlayer
                        float was = target.getHealth();
                        if (was != health) trace(level.getGameTime() + " between " + (was - health));
                        target.doTick();
                        if (target.getHealth() != was) trace(level.getGameTime() + " tick " + (target.getHealth() - was));
                        STEPS.get(at[0]++).run();
                        health = target.getHealth();
                        return;
                    }
                    check("the target stayed on its stone", target.getY() >= O.getY(), target.position());
                    StandSprint.stop(level.getServer());
                    HurtTableCheck.keys(Map.of());
                    BulletCheck.finish(file, LINES, fails == 0 ? 0 : 1);
                } catch (Throwable t) {
                    crashed(file, t);
                }
            });
        });
    }

    private static void crashed(String file, Throwable t) {
        LINES.add("FAIL\tcrashed: " + t);
        for (StackTraceElement s : t.getStackTrace()) LINES.add("    at " + s);
        BulletCheck.finish(file, LINES, 1);
    }

    // the target's health of the last changes, for a check that fails: by its own tick, or by anything between the steps
    private static final java.util.ArrayDeque<String> TRACE = new java.util.ArrayDeque<>();
    private static float health;

    private static void trace(String line) {
        TRACE.add(line);
        if (TRACE.size() > 60) TRACE.remove();
    }

    private static void check(String what, boolean ok, Object got) {
        if (!ok) fails++;
        LINES.add((ok ? "PASS\t" : "FAIL\t") + mode + what + "\t" + got);
        if (target != null && target.getY() < O.getY() - 1) {
            fails++;
            LINES.add("FAIL\t" + mode + what + ": the target is off its stone\t" + target.position());
        }
        if (ok) return;
        LINES.add("    now " + level.getGameTime() + ", health " + target.getHealth() + " at " + target.position() + ", effects " + target.getActiveEffects());
        LINES.add("    last hurt by " + target.getLastDamageSource() + ", around " + level.getEntities(target, target.getBoundingBox().inflate(16)));
        LINES.add("    " + String.join("; ", TRACE));
    }

    private static void near(String what, double want, double got, double off) {
        check(what, Math.abs(want - got) <= off, String.format(Locale.ROOT, "want %.3f, got %.3f", want, got));
    }

    private static String mode = "";

    private static FakePlayer player(String name) {
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name)) {
            @Override
            public boolean canHarmPlayer(Player by) {
                return true;
            }

            // a FakePlayer's death does nothing at all: here in the order of ServerPlayer.die, the event, then the drops
            @Override
            public void die(DamageSource source) {
                if (!net.neoforged.neoforge.common.CommonHooks.onLivingDeath(this, source)) dropAllDeathLoot(level(), source);
            }
        };
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private static void setup() {
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        level.getGameRules().set(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS, false, level.getServer());
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 8; z++) level.setBlockAndUpdate(O.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        target = player("healTarget");
        level.addNewPlayer(target);
        target.connection.markClientLoaded();
        target.setInvulnerable(false);
        other = player("healOther");
        other.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
        mob = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
        mob.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
        // NTM's sets, shield and armour mods are ticked for those of the player list
        try {
            var players = net.minecraft.server.players.PlayerList.class.getDeclaredField("players");
            players.setAccessible(true);
            @SuppressWarnings("unchecked")
            var list = (List<ServerPlayer>) players.get(level.getServer().getPlayerList());
            list.add(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    // ---------------------------------------------------------------- the pieces of a step

    private static void step(Runnable r) {
        STEPS.add(r);
    }

    private static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) STEPS.add(() -> {
        });
    }

    /** the target as new, the rule remembering nothing; {@code body} HP of its own, {@code health} now, too hungry to heal by food */
    private static void fresh(float body, float health) {
        BalanceKit.Fights.RULE.clear();
        HurtDoorBase.forgetLedgers();
        target.stopUsingItem();
        target.removeAllEffects();
        for (EquipmentSlot slot : WORN) target.setItemSlot(slot, ItemStack.EMPTY);
        target.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        target.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        target.getInventory().clearContent();
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(body);
        target.setAbsorptionAmount(0F);
        target.getFoodData().setFoodLevel(10);
        target.getFoodData().setSaturation(0F);
        target.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 3.5, 180F, 0F);
        target.setDeltaMovement(Vec3.ZERO);
        target.setOnGround(true);
        target.clearFire();
        target.invulnerableTime = 0;
        PlayerState.getOrCreate(target).shield = 0F;
        PlayerState.getOrCreate(target).maxShield = 0F;
        // NTM's own pause between medicines, if its settings have one
        target.setHealth(health);
    }

    private static void hurt(DamageSource source, float damage) {
        target.invulnerableTime = 0;
        target.hurtServer(level, source, damage);
        // the blows of one check would push it off the stone, down to the slimes of the flat world
        target.setDeltaMovement(Vec3.ZERO);
    }

    private static DamageSource blow() {
        return level.damageSources().playerAttack(other);
    }

    private static float before;

    /** a fresh target of 100 HP, 60 left; {@code by}: 0 nobody has hurt it, 1 a player, 2 a mob */
    private static void struck(int by) {
        step(() -> {
            fresh(100F, 60F);
            other.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
        rest(2);
        step(() -> {
            if (by == 1) hurt(blow(), 4F);
            if (by == 2) hurt(level.damageSources().mobAttack(mob), 4F);
            before = target.getHealth();
        });
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), 3);
    }

    /** the target uses what it is given as a player does, the server deciding */
    private static void use(ItemStack stack) {
        target.setItemInHand(InteractionHand.MAIN_HAND, stack);
        target.gameMode.useItem(target, level, target.getMainHandItem(), InteractionHand.MAIN_HAND);
    }

    private static int held(Item item) {
        int n = 0;
        for (int i = 0; i < target.getInventory().getContainerSize(); i++) if (target.getInventory().getItem(i).is(item)) n += target.getInventory().getItem(i).getCount();
        return n;
    }

    private static void gained(String what, double want, double off) {
        step(() -> near(what, want, target.getHealth() - before, off));
    }

    // ---------------------------------------------------------------- medicines

    private static void medicine(String id, double hp, int ticks, int pause) {
        String name = id.substring(id.indexOf(':') + 1);
        struck(1);
        step(() -> use(item(id)));
        rest(ticks / 2);
        gained(name + " in a fight: half at half the time", hp / 2, hp / ticks * 2 + 0.05);
        rest(ticks / 2 + 5);
        gained(name + " in a fight: its HP", hp, 0.05);
        step(() -> {
            check(name + ": no Slowness", !target.hasEffect(MobEffects.SLOWNESS), target.getActiveEffects());
            check(name + ": all medicines show the pause", target.getCooldowns().isOnCooldown(item(id)) && target.getCooldowns().isOnCooldown(new ItemStack(Items.GOLDEN_APPLE)), "");
            use(item(id));
            check(name + " in the pause: refused and not spent", held(target.getMainHandItem().getItem()) == 3 && target.getMainHandItem().getItem() == item(id).getItem(), target.getMainHandItem());
        });
        rest(30);
        gained(name + " in the pause: nothing", hp, 0.05);
        // kept in the fight to the end of the pause; a hurt and its end again
        int[] left = {0};
        step(() -> left[0] = BalanceKit.Fights.RULE.waits(target.getUUID(), level.getGameTime()));
        step(() -> near(name + ": the pause", pause * 20, left[0] + ticks / 2 * 2 + 5 + 30 + 5, 6));
        for (int t = 0; t < pause * 20; t += 100) {
            step(() -> hurt(blow(), 1F));
            rest(99);
        }
        step(() -> {
            check(name + ": the pause is over", !target.getCooldowns().isOnCooldown(item(id)), "");
            before = target.getHealth();
            use(item(id));
        });
        rest(ticks + 5);
        gained(name + " after the pause", hp, 0.05);
    }

    private static void ntmMedicines(String where, int by) {
        struck(by);
        step(() -> use(item("hbm:syringe_metal_stimpak")));
        gained(where + "a stimpak at once", 5, 0.01);
        struck(by);
        step(() -> {
            use(item("hbm:syringe_metal_super"));
            check(where + "a super stimpak slows", target.hasEffect(MobEffects.SLOWNESS), target.getActiveEffects());
        });
        // the older balance (door shut, switch at arms) is not this stand's
        gained(where + "a super stimpak at once", 25, 0.01);
        struck(by);
        step(() -> {
            use(item("hbm:med_bag"));
            near(where + "a first aid bag heals whole", 100, target.getHealth(), 0.01);
        });
        struck(by);
        step(() -> use(item("hbm:iv_blood")));
        gained(where + "a blood bag at once", 5, 0.01);
        struck(by);
        step(() -> target.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 1)));
        rest(2);
        gained(where + "Healing II at once", 8, 0.01);
        struck(by);
        step(() -> target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 200, 1)));
        rest(202);
        gained(where + "Regeneration II of ten seconds", 8, 1.01);
        struck(by);
        step(() -> use(item("minecraft:golden_apple")));
        rest(36);
        step(() -> check(where + "a golden apple gives its effects", target.hasEffect(MobEffects.REGENERATION) && target.hasEffect(MobEffects.ABSORPTION), target.getActiveEffects()));
        struck(by);
        step(() -> {
            target.getFoodData().setFoodLevel(20);
            target.getFoodData().setSaturation(20F);
        });
        rest(60);
        step(() -> check(where + "a full bar heals fast", target.getHealth() - before >= 4.9F, target.getHealth() - before));
        revival(where, by, () -> 1, () -> 100);
    }

    // ---------------------------------------------------------------- revivals

    private static boolean totem() {
        try {
            var m = LivingEntity.class.getDeclaredMethod("checkTotemDeathProtection", DamageSource.class);
            m.setAccessible(true);
            return (boolean) m.invoke(target, blow());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void scrumpy() {
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        ArmorModHandler.applyMod(chest, item("hbm:wild_p").copyWithCount(1));
        target.setItemSlot(EquipmentSlot.CHEST, chest);
    }

    private static int spent() {
        return ArmorModHandler.pryMod(target.getItemBySlot(EquipmentSlot.CHEST), ArmorModHandler.EXTRA).getDamageValue();
    }

    private static void revival(String where, int by, DoubleSupplier byTotem, DoubleSupplier byNtm) {
        struck(by);
        step(() -> {
            target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            check(where + "a totem works", totem() && target.getOffhandItem().isEmpty(), target.getOffhandItem());
            near(where + "a totem's health", byTotem.getAsDouble(), target.getHealth(), 0.01);
        });
        struck(by);
        step(() -> {
            scrumpy();
            target.setHealth(1F);
            check(where + "NTM's revival works", ArmorModHandler.tryRevive(target) && spent() == 1, spent());
            near(where + "NTM's revival's health", byNtm.getAsDouble(), target.getHealth(), 0.01);
        });
    }

    private static void refused(String what) {
        target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        check(what + ": a totem is refused and kept", !totem() && !target.getOffhandItem().isEmpty(), target.getOffhandItem());
        scrumpy();
        check(what + ": NTM's revival is refused and kept", !ArmorModHandler.tryRevive(target) && spent() == 0, spent());
    }

    /** the mod's numbers with {@code revive_hp} of the stand's */
    private static HealRule with(int hp) {
        List<String> lines = new ArrayList<>();
        try (var in = HurtNumbers.class.getResourceAsStream("/ntmgunfeel-one-balance.tsv")) {
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) if (!l.startsWith("heal\trevive_hp\t")) lines.add(l);
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        lines.add("heal\trevive_hp\t" + hp);
        return new HealRule(HurtNumbers.parse(lines, "the stand's"));
    }

    private static void revivals() {
        HealRule[] own = {null};
        step(() -> {
            own[0] = BalanceKit.Fights.RULE;
            BalanceKit.Fights.RULE = with(10);
        });
        revival("in a fight, 10: ", 1, () -> 10, () -> 10);
        rest(5);
        step(() -> refused("in a fight, 10, the second one"));
        for (int t = 0; t < 6000; t += 200) {
            step(() -> {
                target.setHealth(60F);
                hurt(blow(), 1F);
            });
            rest(199);
        }
        step(() -> {
            target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            check("in a fight, 10: after five minutes a totem works again", totem(), target.getHealth());
        });
        // the whole way: a blow that kills
        struck(1);
        step(() -> {
            target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
            // a fist takes a quarter of an HP
            target.setHealth(0.1F);
            hurt(blow(), 30F);
            near("a killing blow, 10: up again", 10, target.getHealth(), 0.01);
        });
        // the same by the first blow of a fight, both ways of coming back
        for (boolean ntm : new boolean[] {false, true}) {
            struck(0);
            step(() -> {
                if (ntm) scrumpy();
                else target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
                target.setHealth(0.1F);
                hurt(blow(), 30F);
                near("killed by the first blow, 10, " + (ntm ? "NTM's revival" : "a totem") + ": up again", 10, target.getHealth(), 0.01);
            });
        }
        step(() -> BalanceKit.Fights.RULE = with(0));
        struck(1);
        step(() -> refused("in a fight, 0"));
        revival("against a mob, 0: ", 2, () -> 1, () -> 100);
        revival("out of a fight, 0: ", 0, () -> 1, () -> 100);
        step(() -> {
            BalanceKit.Fights.RULE = own[0];
            fresh(100F, 60F);
        });
    }

    // ---------------------------------------------------------------- little by little

    private static void slowly() {
        struck(1);
        step(() -> target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 250, 2)));
        rest(250);
        gained("Regeneration III in a fight: 0.4 HP a second", 5, 0.45);

        struck(1);
        step(() -> {
            target.getFoodData().setFoodLevel(20);
            target.getFoodData().setSaturation(20F);
        });
        rest(155);
        step(() -> {
            near("food in a fight: nothing for 8 s", 0, target.getHealth() - before, 0.01);
            near("food in a fight: no hunger spent in vain", 20, target.getFoodData().getSaturationLevel(), 0.01);
        });
        rest(130);
        step(() -> check("food in a fight: then slowly", target.getHealth() - before >= 1.9F && target.getHealth() - before <= 3.1F, target.getHealth() - before));

        // Bismuth's regeneration is half of the allowance
        struck(1);
        step(() -> {
            target.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.BISMUTH_HELMET.get()));
            target.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.BISMUTH_PLATE.get()));
            target.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.BISMUTH_LEGS.get()));
            target.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.BISMUTH_BOOTS.get()));
        });
        rest(260);
        gained("Bismuth in a fight: 0.2 HP a second", 2.6, 0.25);
        step(() -> {
            SuitStates.shock(target.getUUID(), HurtNumbers.get(), level.getGameTime());
            before = target.getHealth();
        });
        rest(50);
        gained("Bismuth shocked: nothing", 0, 0.01);

        struck(1);
        step(() -> near("a vampire's blade: nothing at first", 0, BalanceKit.drink(target, 5F), 0.1));
        rest(100);
        step(() -> near("a vampire's blade: an HP at most", 1, BalanceKit.drink(target, 5F), 0.01));
    }

    // ---------------------------------------------------------------- the rest

    private static void others() {
        // a friend's syringe
        struck(1);
        step(() -> {
            ItemStack stack = item("hbm:syringe_metal_stimpak");
            other.setItemInHand(InteractionHand.MAIN_HAND, stack);
            stack.getItem().hurtEnemy(stack, target, other);
            check("an injection is spent", stack.getCount() == 2, stack);
            stack.getItem().hurtEnemy(stack, target, other);
            check("the second one is refused and not spent", stack.getCount() == 2, stack);
        });
        rest(45);
        gained("an injection in a fight", 5, 0.05);

        // the fight over, so is the pause
        struck(1);
        step(() -> use(item("hbm:med_bag")));
        rest(305);
        step(() -> {
            check("the fight over: no pause shown", !target.getCooldowns().isOnCooldown(item("hbm:med_bag")), "");
            use(item("hbm:med_bag"));
            near("the fight over: a bag heals whole", 100, target.getHealth(), 0.01);
        });

        apple("minecraft:golden_apple", 6, 120, false);
        apple("minecraft:enchanted_golden_apple", 10, 200, true);

        struck(1);
        step(() -> target.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 1)));
        rest(45);
        gained("Healing II in a fight", 6, 0.05);
        step(() -> target.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 1)));
        rest(45);
        gained("Healing II in the pause: nothing", 6, 0.05);
        step(() -> {
            ItemStack potion = PotionContents.createItemStack(Items.POTION, Potions.STRONG_HEALING);
            use(potion);
            check("a healing potion in the pause is not drunk", !target.isUsingItem(), "");
            use(PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS));
        });
        rest(3);
        step(() -> {
            use(PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS));
            check("another potion is", target.isUsingItem(), "");
        });
        struck(1);
        step(() -> target.addEffect(new MobEffectInstance(MobEffects.INSTANT_HEALTH, 1, 0)));
        rest(45);
        gained("Healing I in a fight", 3, 0.05);

        // a heal of no name (NTM's drinks)
        struck(1);
        step(() -> target.heal(20F));
        rest(45);
        gained("a heal of 20 by no known medicine", 5, 0.05);

        struck(1);
        step(() -> {
            use(item("hbm:syringe_awesome"));
            MobEffectInstance has = target.getEffect(MobEffects.RESISTANCE);
            check("AWESOME: Resistance III for 20 s", has != null && has.getAmplifier() == 2 && has.getDuration() > 395 && has.getDuration() <= 400, has);
            check("AWESOME: the rest is NTM's", target.hasEffect(MobEffects.SPEED) && target.getEffect(MobEffects.SPEED).getDuration() > 990, target.getActiveEffects());
        });
    }

    private static void apple(String id, double hp, int ticks, boolean enchanted) {
        struck(1);
        step(() -> use(item(id)));
        rest(34);
        step(() -> {
            check(id + " in a fight: no regeneration, no yellow hearts", !target.hasEffect(MobEffects.REGENERATION) && !target.hasEffect(MobEffects.ABSORPTION), target.getActiveEffects());
            check(id + " is eaten", target.getMainHandItem().getCount() == 2, target.getMainHandItem());
            if (enchanted) check(id + ": the other effects stay", target.hasEffect(MobEffects.RESISTANCE) && target.hasEffect(MobEffects.FIRE_RESISTANCE), target.getActiveEffects());
        });
        rest(ticks + 5);
        gained(id + " in a fight: its HP", hp, 0.05);
    }

    private static ItemStack plate(String... mods) {
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        for (String mod : mods) ArmorModHandler.applyMod(chest, item(mod).copyWithCount(1));
        return chest;
    }

    private static void bonuses(double hearts, double yellowAlone, double yellowWith, double shieldAlone, double shieldWith) {
        Consumer<ItemStack> wears = chest -> step(() -> {
            fresh(20F, 20F);
            target.setItemSlot(EquipmentSlot.CHEST, chest);
        });
        wears.accept(plate("hbm:heart_fab"));
        rest(5);
        step(() -> {
            near("hearts: the most health", 20 + hearts, target.getMaxHealth(), 0.01);
            target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1));
        });
        rest(3);
        step(() -> near("yellow hearts with them", yellowWith, target.getAbsorptionAmount(), 0.01));
        step(() -> target.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY));
        rest(3);
        step(() -> near("the hearts off: health is the body's own", 20, target.getHealth(), 0.01));
        wears.accept(ItemStack.EMPTY);
        rest(3);
        step(() -> target.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 200, 1)));
        rest(3);
        step(() -> near("yellow hearts alone", yellowAlone, target.getAbsorptionAmount(), 0.01));
        wears.accept(plate("hbm:australium_iii"));
        rest(3);
        step(() -> near("NTM's shield alone", shieldAlone, PlayerState.getOrCreate(target).shieldCapacity(target), 0.01));
        wears.accept(plate("hbm:australium_iii", "hbm:heart_fab"));
        rest(3);
        step(() -> near("NTM's shield with hearts", shieldWith, PlayerState.getOrCreate(target).shieldCapacity(target), 0.01));
    }

    private static void inserts() {
        step(() -> {
            fresh(100F, 60F);
            target.setItemSlot(EquipmentSlot.CHEST, plate("hbm:insert_steel"));
        });
        rest(2);
        step(() -> {
            hurt(blow(), 20F);
            near("an insert wears by one a hit", 1, ArmorModHandler.pryMod(target.getItemBySlot(EquipmentSlot.CHEST), ArmorModHandler.KEVLAR).getDamageValue(), 0);
            hurt(level.damageSources().fall(), 5F);
            near("by a fall too", 2, ArmorModHandler.pryMod(target.getItemBySlot(EquipmentSlot.CHEST), ArmorModHandler.KEVLAR).getDamageValue(), 0);
            ItemStack chest = target.getItemBySlot(EquipmentSlot.CHEST);
            ItemStack worn = item("hbm:insert_steel").copyWithCount(1);
            worn.setDamageValue(worn.getMaxDamage() - 1);
            ArmorModHandler.applyMod(chest, worn);
            hurt(blow(), 20F);
            check("a worn one breaks", ArmorModHandler.pryMod(chest, ArmorModHandler.KEVLAR).isEmpty(), ArmorModHandler.pryMod(chest, ArmorModHandler.KEVLAR));
        });
    }

    // a killing hurt wears too, once: NTM's own way does it before the death. What dies here is a player of its own
    private static void killed() {
        step(() -> {
            FakePlayer p = player("healKilled");
            p.snapTo(O.getX() + 2.5, O.getY(), O.getZ() + 3.5, 180F, 0F);
            level.addNewPlayer(p);
            p.connection.markClientLoaded();
            p.setInvulnerable(false);
            ItemStack chest = plate("hbm:insert_steel");
            p.setItemSlot(EquipmentSlot.CHEST, chest);
            p.setHealth(0.1F);
            int[] worn = {-1};
            Consumer<net.neoforged.neoforge.event.entity.living.LivingDropsEvent> drops = e -> {
                if (e.getEntity() != p) return;
                for (var drop : e.getDrops()) if (drop.getItem().is(Items.IRON_CHESTPLATE)) worn[0] = ArmorModHandler.pryMod(drop.getItem(), ArmorModHandler.KEVLAR).getDamageValue();
            };
            NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDropsEvent.class, drops);
            p.hurtServer(level, blow(), 30F);
            NeoForge.EVENT_BUS.unregister(drops);
            check("a killing blow kills", p.isDeadOrDying(), p.getHealth());
            near("the insert that dropped is worn by one", 1, worn[0], 0);
            p.discard();
        });
    }

    // a sword of the balance's table against the game's shield
    private static void shield(boolean whole) {
        double[] bare = {0};
        for (int i = 0; i < 2; i++) {
            boolean up = i == 1;
            struck(0);
            step(() -> {
                other.setItemInHand(InteractionHand.MAIN_HAND, item("hbm:schrabidium_sword").copyWithCount(1));
                if (up) {
                    target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
                    target.startUsingItem(InteractionHand.OFF_HAND);
                }
            });
            rest(10);
            step(() -> {
                hurt(blow(), 20F);
                double lost = before - target.getHealth();
                if (!up) bare[0] = lost;
                else check("the game's shield against a schrabidium sword holds " + (whole ? "all" : "a part"), whole ? lost < 0.01 : lost > 0.01 && lost < bare[0] - 0.01,
                        lost + " of " + bare[0]);
            });
        }
        step(() -> other.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
    }

    private static void plan() {
        step(() -> HurtTableCheck.keys(Map.of("balance", "arms", "balance.door", "true")));
        medicine("hbm:syringe_metal_stimpak", 5, 40, 15);
        medicine("hbm:syringe_metal_super", 8, 80, 15);
        medicine("hbm:med_bag", 16, 240, 30);
        medicine("hbm:iv_blood", 4, 100, 15);
        others();
        slowly();
        step(() -> mode = "bonuses: ");
        bonuses(4, 4, 0, 4, 0);
        step(() -> mode = "");
        inserts();
        killed();
        shield(false);
        ntmMedicines("out of a fight: ", 0);
        ntmMedicines("against a mob: ", 2);
        revivals();

        step(() -> {
            HurtTableCheck.keys(Map.of("balance", "ntm"));
            mode = "balance = ntm: ";
        });
        ntmMedicines("", 1);
        bonuses(60, 8, 8, 25, 25);
        inserts();
        killed();
        shield(true);
        struck(1);
        step(() -> {
            use(item("hbm:syringe_awesome"));
            MobEffectInstance has = target.getEffect(MobEffects.RESISTANCE);
            check("AWESOME is NTM's", has != null && has.getAmplifier() == 9 && has.getDuration() > 990, has);
        });
    }
}
