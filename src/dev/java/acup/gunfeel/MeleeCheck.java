package acup.gunfeel;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.hbm.extprop.PlayerState;
import com.hbm.handler.ArmorModHandler;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ArmorPAMeleeBase;
import com.hbm.items.armor.ArmorPAWeapons;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.tool.SwordAbilityPowerItem;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.GunAnimationActions;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// Blows between players (MeleeHits) on a dedicated server, with the real blades, fists and inserts: the balance's table,
// weak and strong blows, the stun, the health given back, the Ullapool Caber, the Shimmer tools, the owner's and the
// target's set with a shock and without: ./gradlew runCheckHurts -Pmelee -PnoAssets. PASS or FAIL a line. The RAW lines are
// what the same blows do with the switch at ntm: a tree without MeleeHits must give the very same ones, so this class names
// nothing of it.
public final class MeleeCheck {
    public static final String PROPERTY = "ntmgunfeel.checkMelee";
    private static final BlockPos O = new BlockPos(0, 120, 0);

    private MeleeCheck() {
    }

    private static final List<Runnable> STEPS = new ArrayList<>();
    private static final List<String> LINES = new ArrayList<>();
    private static final List<HurtDoorBase.Loss> LOSSES = new ArrayList<>();
    private static int fails;
    private static ServerLevel level;
    private static FakePlayer target;
    private static final FakePlayer[] BY = new FakePlayer[4];

    // of NTM's 100 health a power armour's fist hits two and a half times as hard
    private static final float BODY = 90F;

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
                        tick();
                        STEPS.get(at[0]++).run();
                        return;
                    }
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

    private static void check(String what, boolean ok, Object got) {
        if (!ok) fails++;
        LINES.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    private static void near(String what, double want, double got, double off) {
        check(what, Math.abs(want - got) <= off, String.format(Locale.ROOT, "want %.4f, got %.4f", want, got));
    }

    private static FakePlayer player(String name) {
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name)) {
            @Override
            public boolean canHarmPlayer(Player by) {
                return true;
            }
        };
        p.setGameMode(GameType.SURVIVAL);
        return p;
    }

    private static void setup() {
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        floor();
        target = player("meleeTarget");
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(BODY);
        level.addNewPlayer(target);
        target.connection.markClientLoaded();
        target.setInvulnerable(false);
        for (int i = 0; i < BY.length; i++) {
            BY[i] = player("meleeBy" + i);
            BY[i].getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            BY[i].setHealth(500F);
            BY[i].getFoodData().setFoodLevel(10);
        }
        HurtDoorBase.onLoss(loss -> {
            if (loss.target() == EntityBody.of(target)) LOSSES.add(loss);
        });
    }

    private static void floor() {
        for (int x = -6; x <= 6; x++) for (int z = -6; z <= 10; z++) {
            level.setBlockAndUpdate(O.offset(x, -1, z), Blocks.STONE.defaultBlockState());
            for (int y = 0; y < 3; y++) if (!level.getBlockState(O.offset(x, y, z)).isAir()) level.setBlockAndUpdate(O.offset(x, y, z), Blocks.AIR.defaultBlockState());
        }
    }

    // two blocks from the target, looking at the middle of its body
    private static void place() {
        for (FakePlayer p : BY) {
            p.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 2.5, 0F, (float) Math.toDegrees(Math.atan2(p.getEyeHeight() - 1.1, 2)));
            p.setYHeadRot(0F);
            p.setDeltaMovement(Vec3.ZERO);
            p.setOnGround(true);
            p.fallDistance = 0;
        }
        target.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 4.5, 180F, 0F);
        target.setDeltaMovement(Vec3.ZERO);
        target.setOnGround(true);
    }

    // nobody's connection ticks a FakePlayer: its hand's rest, its cooldowns, its half second after a hurt
    private static void tick() {
        for (FakePlayer p : BY) p.doTick();
        if (target.invulnerableTime > 0) target.invulnerableTime--;
        place();
    }

    // ---------------------------------------------------------------- the pieces of a step

    private static void step(Runnable r) {
        STEPS.add(r);
    }

    private static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) STEPS.add(() -> {
        });
    }

    private static void keys(String balance) {
        step(() -> HurtTableCheck.keys(balance.equals("arms") ? Map.of("balance", "arms", "balance.door", "true") : Map.of("balance", balance)));
    }

    private static HurtTableCheck.Kit kit(String name) {
        return switch (name) {
            case "fau" -> new HurtTableCheck.Kit("fau", ModItems.FAU_HELMET::get, ModItems.FAU_PLATE::get, ModItems.FAU_LEGS::get, ModItems.FAU_BOOTS::get, 0F, 0F, false);
            case "ncrpa" -> new HurtTableCheck.Kit("ncrpa", ModItems.NCRPA_HELMET::get, ModItems.NCRPA_PLATE::get, ModItems.NCRPA_LEGS::get, ModItems.NCRPA_BOOTS::get, 0F, 0F, false);
            default -> HurtTableCheck.kit(name);
        };
    }

    private static void wear(LivingEntity p, String kit, boolean charged) {
        for (EquipmentSlot slot : HurtTableCheck.WORN) {
            ItemStack stack = kit(kit).of(slot);
            HurtTableCheck.full(stack);
            if (!charged && stack.getItem() instanceof ModArmorItem armor && armor.isPowered()) armor.setCharge(stack, 0);
            p.setItemSlot(slot, stack);
        }
    }

    /** the target as new in {@code kit}, nothing of the last blow left on anybody */
    private static void fresh(String kit) {
        floor();
        place();
        SuitStates.clear();
        HurtDoorBase.forgetLedgers();
        target.removeAllEffects();
        target.clearFire();
        wear(target, kit, true);
        target.getFoodData().setFoodLevel(10);
        target.setHealth(BODY);
        target.setAbsorptionAmount(0F);
        target.invulnerableTime = 0;
        target.hurtMarked = false;
        PlayerState.getOrCreate(target).shield = 0F;
        BY[0].setHealth(500F);
        LOSSES.clear();
    }

    private static ItemStack item(String id) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id.indexOf(':') < 0 ? "hbm:" + id : id)));
        if (stack.isEmpty()) throw new IllegalStateException("no item " + id);
        if (stack.getItem() instanceof SwordAbilityPowerItem powered) powered.setCharge(stack, powered.getMaxCharge(stack));
        return stack;
    }

    /** {@code stack} in the hand and the hand at rest, whatever it struck last */
    private static void take(ItemStack stack) {
        step(() -> BY[0].setItemSlot(EquipmentSlot.MAINHAND, stack));
        rest(50);
    }

    private static float lost() {
        return BODY - target.getHealth();
    }

    private static double speed() {
        return target.getAttributeValue(Attributes.MOVEMENT_SPEED);
    }

    private static boolean slowed() {
        return target.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(Identifier.fromNamespaceAndPath("ntmgunfeel", "melee_stun")) != null;
    }

    private static void shock(Player p) {
        SuitStates.shock(p.getUUID(), HurtNumbers.get(), level.getGameTime());
    }

    // ---------------------------------------------------------------- the table

    // HP of a whole blow at a bare body, T-51b, RPA, FAU and DNS, counted by the balance's script
    private static final String TABLE = """
            minecraft:iron_sword 4.351 0.0947 0.0161 0.0040 0.0031
            minecraft:diamond_sword 4.975 0.1301 0.0222 0.0056 0.0043
            minecraft:iron_axe 9.536 0.3076 0.0524 0.0131 0.0101
            minecraft:netherite_sword 8.060 0.4076 0.0695 0.0174 0.0134
            minecraft:mace 30.961 4.4903 0.7653 0.1919 0.1481
            crowbar 5.036 0.1546 0.0264 0.0066 0.0051
            steel_sword 5.477 0.1633 0.0278 0.0070 0.0054
            cobalt_sword 6.472 0.2128 0.0363 0.0091 0.0070
            smashing_hammer 29.800 3.6153 0.6162 0.1545 0.1192
            desh_sword 15.588 1.9428 0.3311 0.0830 0.0641
            elec_sword 16.724 2.4765 0.4221 0.1058 0.0817
            chainsaw 29.267 2.6686 0.4548 0.1140 0.0880
            starmetal_sword 23.448 3.9932 0.9395 0.2355 0.1817
            bismuth_axe 42.156 7.1794 2.0032 0.5022 0.3875
            volcanic_axe 42.156 7.1794 2.0032 0.5022 0.3875
            meteorite_sword 25.631 4.3650 1.2435 0.3117 0.2406
            meteorite_sword_baleful 48.185 8.2061 2.3377 0.5861 0.4523
            cmb_sword 22.465 3.8258 1.1657 0.2922 0.2255
            schrabidium_sword 25.570 4.3547 1.3347 0.3346 0.2582
            dnt_sword 30.919 5.2656 2.4213 0.6070 0.4684
            schrabidium_hammer 78.050 13.2921 6.7722 3.0346 2.3418
            shimmer_sledge 68.293 11.6306 5.9257 2.0416 1.5755
            shimmer_axe 68.293 11.6306 5.9257 2.0416 1.5755
            """;
    private static final String[] KITS = {"bare", "t51", "rpa", "fau", "dns"};
    private static final double CAP = 17;

    private static void table() {
        for (String row : TABLE.strip().split("\n")) {
            String[] c = row.strip().split(" ");
            for (int i = 0; i < KITS.length; i++) {
                String kit = KITS[i];
                double want = Math.min(CAP, Double.parseDouble(c[i + 1]));
                take(item(c[0]));
                step(() -> {
                    fresh(kit);
                    BY[0].attack(target);
                    near(c[0] + " at " + kit, want, lost(), 0.02 * want + 0.0006);
                    if (LOSSES.size() != 1) check(c[0] + " at " + kit + ": one hurt", false, LOSSES);
                });
            }
        }
    }

    // ---------------------------------------------------------------- weak, strong, too soon

    private static void swings() {
        take(item("desh_sword"));
        step(() -> {
            fresh("t51");
            BY[0].attack(target);
            fresh("t51");
            double s = BY[0].getAttackStrengthScale(0.5F);
            BY[0].attack(target);
            near("a blow at once is a weak one", 1.9428 * (0.2 + 0.8 * s * s), lost(), 0.005);
        });
        take(item("desh_sword"));
        step(() -> {
            fresh("t51");
            BY[0].setOnGround(false);
            BY[0].fallDistance = 1;
            BY[0].attack(target);
            near("a critical is 1.2 of a blow", 1.9428 * 1.2, lost(), 0.01);
        });
        take(item("desh_sword"));
        step(() -> {
            fresh("t51");
            var sharpness = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS);
            BY[0].getMainHandItem().enchant(sharpness, 5);
            BY[0].addEffect(new MobEffectInstance(MobEffects.STRENGTH, 200, 1));
        });
        rest(30);
        step(() -> {
            fresh("t51");
            BY[0].setOnGround(false);
            BY[0].fallDistance = 1;
            BY[0].attack(target);
            near("Sharpness V, Strength II and a critical are 1.2 together", 1.9428 * 1.2, lost(), 0.01);
            BY[0].removeAllEffects();
        });

        // a hammer struck as often as a sword
        take(item("schrabidium_hammer"));
        float[] was = {0};
        step(() -> {
            fresh("fau");
            BY[0].attack(target);
            near("Schrabidium Hammer: the first blow", 3.0346, lost(), 0.03);
            check("Schrabidium Hammer shows its rest", BY[0].getCooldowns().isOnCooldown(BY[0].getMainHandItem()), "");
        });
        rest(12);
        step(() -> {
            was[0] = lost();
            BY[0].attack(target);
            near("Schrabidium Hammer after 13 ticks", 3.0346 * (0.2 + 0.8 * Math.pow(13.5 / 40, 2)), lost() - was[0], 0.03);
        });
        rest(39);
        step(() -> {
            was[0] = lost();
            check("Schrabidium Hammer's rest is over", !BY[0].getCooldowns().isOnCooldown(BY[0].getMainHandItem()), "");
            BY[0].attack(target);
            near("Schrabidium Hammer after its 40 ticks", 3.0346, lost() - was[0], 0.03);
        });

        // four with a sword each at one target
        step(() -> {
            for (FakePlayer p : BY) p.setItemSlot(EquipmentSlot.MAINHAND, item("desh_sword"));
        });
        rest(50);
        step(() -> fresh("t51"));
        for (int t = 0; t < 100; t++) {
            int now = t;
            step(() -> {
                for (int i = 0; i < BY.length; i++) if (now % 13 == i * 3) BY[i].attack(target);
            });
        }
        step(() -> {
            check("four swords strike no more than twice a second", LOSSES.size() >= 7 && LOSSES.size() <= 10, LOSSES.size() + " in five seconds");
            near("four swords: HP in five seconds", LOSSES.size() * 1.9428, lost(), 0.1);
        });
    }

    // ---------------------------------------------------------------- the stun and the drink

    private static void stuns() {
        double[] walk = {0};
        take(item("desh_sword"));
        step(() -> {
            fresh("t51");
            walk[0] = speed();
            BY[0].attack(target);
            near("a stun: speed x0.6", walk[0] * 0.6, speed(), 1e-6);
            check("a stun: no Slowness, no Weakness", !target.hasEffect(MobEffects.SLOWNESS) && !target.hasEffect(MobEffects.WEAKNESS), target.getActiveEffects());
        });
        rest(17);
        step(() -> check("a stun lasts most of a second", slowed(), speed()));
        rest(3);
        step(() -> near("a stun is over after a second", walk[0], speed(), 1e-6));
        rest(8);
        step(() -> {
            float was = lost();
            BY[0].attack(target);
            check("the next blow does not stun", !slowed() && lost() > was, speed());
        });
        rest(72);
        step(() -> {
            BY[0].attack(target);
            check("a blow five seconds after the first does", slowed(), speed());
        });
        for (String blade : new String[]{"dnt_sword", "shimmer_axe", "minecraft:netherite_sword"}) {
            take(item(blade));
            rest(60);
            step(() -> {
                fresh("t51");
                BY[0].attack(target);
                check(blade + " does not stun", !slowed(), speed());
            });
        }

        // a mob is struck as NTM has it
        take(item("desh_sword"));
        step(() -> {
            LivingEntity mob = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
            mob.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 4.5, 0F, 0F);
            BY[0].attack(mob);
            check("a mob has NTM's stun", mob.hasEffect(MobEffects.SLOWNESS) && mob.hasEffect(MobEffects.WEAKNESS), mob.getActiveEffects());
        });

        for (String blade : new String[]{"cmb_sword", "schrabidium_sword", "bismuth_axe"}) {
            take(item(blade));
            step(() -> {
                fresh("t51");
                BY[0].attack(target);
                near(blade + " gives back", 0.25, BY[0].getHealth() - 500F, 1e-3);
                fresh("fau");
            });
            rest(1);
            step(() -> {
                fresh("fau");
                BY[0].attack(target);
                float gone = lost();
                check(blade + ": a weak blow takes less than it could give back", gone > 0 && gone < 0.25, gone);
                near(blade + " gives back no more than it took", gone, BY[0].getHealth() - 500F, 1e-3);
            });
        }
        take(item("desh_sword"));
        step(() -> {
            fresh("t51");
            BY[0].attack(target);
            near("desh_sword gives nothing back", 0, BY[0].getHealth() - 500F, 0);
        });

        // the Electric Sword's charge
        take(item("elec_sword"));
        step(() -> {
            fresh("dns");
            BY[0].attack(target);
            check("a charged Electric Sword stuns and shocks", slowed() && SuitShock.on(target), "stun " + slowed() + ", shock " + SuitShock.on(target));
        });
        ItemStack empty = item("elec_sword");
        ((SwordAbilityPowerItem) empty.getItem()).setCharge(empty, 0);
        take(empty);
        rest(60);
        step(() -> {
            fresh("dns");
            BY[0].attack(target);
            check("an empty Electric Sword does not stun", !slowed(), "");
            LINES.add("INFO\tan empty Electric Sword shocks\t" + SuitShock.on(target) + ", took " + lost());
        });
    }

    // ---------------------------------------------------------------- the special ones

    private static String told() {
        StringBuilder s = new StringBuilder();
        for (var loss : LOSSES) s.append(loss.by()).append(' ').append(loss.what() == null ? "-" : loss.what().of() + " " + loss.what().name()).append(' ').append(loss.health()).append("; ");
        return s.toString();
    }

    private static void special() {
        // the row counts the swing's 7 and the blast's 106 together; the half second lets the greater one in
        for (String kit : new String[]{"bare", "t51", "rpa"}) {
            take(item("ullapool_caber"));
            step(() -> {
                fresh(kit);
                BY[0].attack(target);
                double want = Math.min(CAP, kit.equals("bare") ? 22.585 : kit.equals("t51") ? 0.7907 : 0.1348);
                check("ullapool_caber at " + kit, lost() >= want * 0.92 && lost() <= want * 1.02 + 1e-3, String.format(Locale.ROOT, "want %.4f, got %.4f: ", want, lost()) + told());
                check("ullapool_caber at " + kit + ": the blast has its name", !LOSSES.isEmpty() && LOSSES.stream().allMatch(l -> l.what() != null && l.what().name().equals("ullapool_caber") && l.capped()), told());
            });
        }

        for (float up : new float[]{0F, -45F}) {
            take(item("shimmer_sledge"));
            step(() -> {
                fresh("fau");
                BY[0].setXRot(up);
                BY[0].attack(target);
                Vec3 thrown = target.getDeltaMovement();
                check("Shimmer Sledge throws, looking up " + -up, target.hurtMarked && Math.abs(thrown.z - 5 * Math.cos(Math.toRadians(up))) < 0.05 && thrown.y <= 0.4 + 1e-6,
                        "marked " + target.hurtMarked + ", " + thrown);
            });
        }

        take(item("memespoon"));
        step(() -> {
            fresh("t51");
            BY[0].setOnGround(false);
            BY[0].fallDistance = 5;
            BY[0].attack(target);
            near("Memespoon from high up: one blow, a critical", 0.1546 * 1.2, lost(), 0.005);
        });

        // the fists: NTM's own hurt of a swing that has met the target
        for (String suit : new String[]{"rpa", "ncrpa"}) {
            for (boolean light : new boolean[]{true, false}) {
                step(() -> wear(BY[0], suit, true));
                take(new ItemStack(ModItems.GUN_PA_MELEE.get()));
                step(() -> {
                    fresh("t51");
                    fist(light);
                    near(suit + (light ? " light" : " heavy") + " fist", light ? 2.6915 : 7.6899, lost(), 0.06);
                });
            }
        }
        step(() -> wear(BY[0], "bare", true));

        take(new ItemStack(ModItems.GUN_HANGMAN.get()));
        step(() -> {
            fresh("t51");
            whip();
            near("the Hangman's grip", 1.4522, lost(), 0.02);
            check("the Hangman's grip has its name", told().contains("hangman_smack"), told());
        });

        // the gauntlet: a slug, a magnum, a click a tick
        gauntlet("slug", () -> new ItemStack(XFactory12ga.g12_slug.ammoItem.get(), 64), 1, 5.5781 * 0.97, 5.5781 * 1.03);
        gauntlet("magnum", () -> new ItemStack(XFactory12ga.g12_magnum.ammoItem.get(), 64), 1, 5.5781 * 0.4, 5.5781 * 1.03);
        gauntlet("slug, a click a tick for two seconds", () -> new ItemStack(XFactory12ga.g12_slug.ammoItem.get(), 64), 40, 5.5781 * 2, 5.5781 * 3.2);

        bolts("a bolt a tick for a second", 3, 3);
    }

    private static void gauntlet(String name, java.util.function.Supplier<ItemStack> shells, int clicks, double least, double most) {
        step(() -> {
            ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
            ArmorModHandler.applyMod(chest, new ItemStack(ModItems.BALLISTIC_GAUNTLET.get()));
            BY[0].setItemSlot(EquipmentSlot.CHEST, chest);
            BY[0].getInventory().setItem(9, shells.get());
        });
        take(ItemStack.EMPTY);
        step(() -> fresh("t51"));
        for (int i = 0; i < clicks; i++) step(() -> BY[0].attack(target));
        rest(5);
        step(() -> {
            if (least > 0) check("Ballistic Gauntlet, " + name, lost() >= least && lost() <= most, String.format(Locale.ROOT, "want %.3f to %.3f, got %.3f: ", least, most, lost()) + (clicks > 1 ? LOSSES.size() + " hurts" : told()));
            else raw("gauntlet " + name);
            BY[0].setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
            BY[0].getInventory().setItem(9, ItemStack.EMPTY);
        });
    }

    private static void bolts(String name, int least, int most) {
        step(() -> BY[0].getInventory().setItem(9, new ItemStack(ModItems.BOLT_SPIKE.get(), 64)));
        take(item("boltgun"));
        step(() -> fresh("t51"));
        for (int i = 0; i < 21; i++) step(() -> BY[0].attack(target));
        step(() -> {
            if (most > 0) check("boltgun, " + name, LOSSES.size() >= least && LOSSES.size() <= most, LOSSES.size() + " hurts, HP " + lost());
            else raw("boltgun " + name);
            BY[0].getInventory().setItem(9, ItemStack.EMPTY);
        });
    }

    private static void fist(boolean light) {
        hidden(ArmorPAMeleeBase.class, "hitEntity", false, ArmorPAWeapons.melee(BY[0]), new Class<?>[]{Player.class, LivingEntity.class, net.minecraft.world.entity.Entity.class, boolean.class},
                BY[0], BY[0], target, light);
    }

    private static void whip() {
        hidden(GunAnimationActions.class, "pistolWhip", true, null, new Class<?>[]{ItemStack.class, GunBaseNTItem.LambdaContext.class},
                BY[0].getMainHandItem(), new GunBaseNTItem.LambdaContext(null, BY[0], BY[0].getInventory(), 0));
    }

    /** calls NTM's private method. Not by reflection: that looks at every method of the class, and the client's have no types on a server */
    private static void hidden(Class<?> owner, String name, boolean ofClass, Object on, Class<?>[] takes, Object... with) {
        try {
            MethodHandles.Lookup in = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
            MethodType type = MethodType.methodType(void.class, takes);
            MethodHandle method = ofClass ? in.findStatic(owner, name, type) : in.findVirtual(owner, name, type).bindTo(on);
            method.invokeWithArguments(with);
        } catch (Throwable e) {
            throw new IllegalStateException(owner.getSimpleName() + "." + name, e);
        }
    }

    // ---------------------------------------------------------------- the sets

    private static void sets() {
        // whose sword: FAU gives a blade nothing, DNS takes a fifth of it, with a shock or an empty battery all the same
        for (String suit : new String[]{"fau", "dns"}) {
            double want = 15.588 * (suit.equals("dns") ? 0.8 : 1);
            for (int state = 0; state < 3; state++) {
                int now = state;
                step(() -> wear(BY[0], suit, now != 2));
                take(item("desh_sword"));
                step(() -> {
                    fresh("bare");
                    if (now == 1) shock(BY[0]);
                    BY[0].attack(target);
                    near("a sword of " + suit + (now == 0 ? "" : now == 1 ? " shocked" : " without a charge"), want, lost(), 0.05);
                });
            }
        }
        step(() -> wear(BY[0], "bare", true));
        // at whom
        String[] suits = {"fau", "dns"};
        double[][] want = {{0.6070, 1.3823, 2.9809}, {0.4684, 1.0666, 2.3002}};
        for (int i = 0; i < 2; i++) {
            for (int state = 0; state < 3; state++) {
                String suit = suits[i];
                double hp = want[i][state];
                int now = state;
                take(item("dnt_sword"));
                step(() -> {
                    fresh(suit);
                    if (now == 1) shock(target);
                    if (now == 2) wear(target, suit, false);
                    BY[0].attack(target);
                    near("a Dineutronium Sword at " + suit + (now == 0 ? "" : now == 1 ? " shocked" : " without a charge"), hp, lost(), 0.03);
                });
            }
        }
    }

    // ---------------------------------------------------------------- the switch at ntm

    /** all a blow has done, to the last digit: the same as without the mod's blows */
    private static void raw(String name) {
        Vec3 motion = target.getDeltaMovement();
        var effects = new java.util.TreeSet<String>();
        target.getActiveEffects().forEach(e -> effects.add(e.getEffect().getRegisteredName() + " " + e.getAmplifier() + " " + e.getDuration()));
        LINES.add(String.join("\t", "RAW", name, "lost " + lost(), "given " + (BY[0].getHealth() - 500F), "effects " + effects, "speed " + speed(),
                "motion " + motion.x + " " + motion.y + " " + motion.z, "marked " + target.hurtMarked, "waits " + BY[0].getCooldowns().isOnCooldown(BY[0].getMainHandItem()),
                "fire " + target.getRemainingFireTicks()));
    }

    private static void ntm() {
        for (String row : (TABLE + "ullapool_caber\nmemespoon").strip().split("\n")) {
            String blade = row.strip().split(" ")[0];
            for (String kit : new String[]{"bare", "t51", "fau"}) {
                take(item(blade));
                step(() -> {
                    fresh(kit);
                    if (blade.equals("memespoon")) {
                        BY[0].setOnGround(false);
                        BY[0].fallDistance = 5;
                    }
                    BY[0].attack(target);
                    raw(blade + " at " + kit);
                    check("ntm: nothing told of " + blade + " at " + kit, LOSSES.isEmpty() && !slowed(), LOSSES.size());
                });
                rest(6);
                step(() -> {
                    BY[0].attack(target);
                    raw(blade + " at " + kit + " soon after");
                });
            }
        }
        for (String suit : new String[]{"rpa", "ncrpa"}) {
            for (boolean light : new boolean[]{true, false}) {
                step(() -> wear(BY[0], suit, true));
                take(new ItemStack(ModItems.GUN_PA_MELEE.get()));
                step(() -> {
                    fresh("t51");
                    fist(light);
                    raw(suit + (light ? " light" : " heavy") + " fist");
                });
            }
        }
        for (String suit : new String[]{"fau", "dns"}) {
            for (boolean shocked : new boolean[]{false, true}) {
                step(() -> wear(BY[0], suit, true));
                take(item("desh_sword"));
                step(() -> {
                    fresh("t51");
                    if (shocked) shock(BY[0]);
                    BY[0].attack(target);
                    raw("a sword of " + suit + (shocked ? " shocked" : ""));
                });
            }
        }
        step(() -> wear(BY[0], "bare", true));
        take(new ItemStack(ModItems.GUN_HANGMAN.get()));
        step(() -> {
            fresh("t51");
            whip();
            raw("the Hangman's grip");
        });
        gauntlet("slug", () -> new ItemStack(XFactory12ga.g12_slug.ammoItem.get(), 64), 1, 0, 0);
        gauntlet("slug, five clicks", () -> new ItemStack(XFactory12ga.g12_slug.ammoItem.get(), 64), 5, 0, 0);
        bolts("a bolt a tick for a second", 0, 0);
    }

    private static void plan() {
        keys("arms");
        table();
        swings();
        stuns();
        special();
        sets();
        keys("ntm");
        ntm();
    }
}
