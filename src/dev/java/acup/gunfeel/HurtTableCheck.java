package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.hbm.entity.effect.FireLingeringEntity;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory40mm;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory556mm;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.hbm.lib.ModDamageTypes;
import com.hbm.handler.KeybindType;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// What every kind of hurt takes off a player on a dedicated server (./gradlew runCheckHurts -PnoAssets): a tsv, a line a
// hit, with the switch at arms, at ntm, and at arms with the one door open (balance.door). It names nothing of the door,
// so the table's part runs on a tree without it (SuitCheck and BlastCheck, after it, do not), and the two tables are compared
// line by line: whatever leaves NTM's numbers or today's changed shows there. The player has 100 HP, so a hit over the cap shows whole.
public final class HurtTableCheck {
    public static final String PROPERTY = "ntmgunfeel.checkHurts";
    private static final BlockPos O = new BlockPos(0, 120, 0);
    static final EquipmentSlot[] WORN = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private HurtTableCheck() {
    }

    private static final List<Runnable> STEPS = new ArrayList<>();
    private static final List<String> LINES = new ArrayList<>();
    private static int leaks;
    static ServerLevel level;
    private static LivingEntity shooter;
    static FakePlayer target, gunner;

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            level = started.getServer().overworld();
            StandSprint.start(started.getServer());
            int[] at = {0};
            try {
                // the parts write their own files beside the table before it is written: on a clean build nothing has made the folder
                Files.createDirectories(Path.of(file).toAbsolutePath().getParent());
                setup();
                plan();
                SuitCheck.plan(STEPS);
                TipCheck.plan(STEPS);
                WearCheck.plan(STEPS, file);
                BlastCheck.plan(STEPS);
                HurtPartsCheck.plan(STEPS);
                NameCheck.plan(STEPS);
                //? if <26 {
                /*OwnGunsCheck.plan(STEPS);
                *///?}
            } catch (Throwable t) {
                crashed(file, t);
            }
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                try {
                    if (at[0] < STEPS.size()) {
                        STEPS.get(at[0]++).run();
                        return;
                    }
                    StandSprint.stop(level.getServer());
                    keys(Map.of());
                    int fails = leaks + SuitCheck.write(file) + BlastCheck.write(file) + HurtPartsCheck.write(file);
                    fails += TipCheck.write(file) + NameCheck.write(file);
                    //? if <26 {
                    /*fails += OwnGunsCheck.write(file);
                    *///?}
                    BulletCheck.finish(file, LINES, fails == 0 ? 0 : 1);
                } catch (Throwable t) {
                    crashed(file, t);
                }
            });
        });
    }

    private static void crashed(String file, Throwable t) {
        LINES.add("FAIL\tcrashed: " + t);
        try {
            // what the sets' part has told before it
            SuitCheck.write(file);
            TipCheck.write(file);
            BlastCheck.write(file);
            HurtPartsCheck.write(file);
            NameCheck.write(file);
        } catch (java.io.IOException e) {
            LINES.add("    the sets' lines are lost: " + e);
        }
        for (StackTraceElement s : t.getStackTrace()) LINES.add("    at " + s);
        BulletCheck.finish(file, LINES, 1);
    }

    private static void setup() {
        // on Easy a living one's hit is halved before anything else
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        floor();
        shooter = HurtStandGame.shooter(level);
        shooter.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        shooter.setHealth(1000);
        HurtStandGame.move(shooter, O.getX() + 0.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
        level.addFreshEntity(shooter);
        gunner = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes("hurtGunner".getBytes()), "hurtGunner"));
        gunner.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        target = HurtStandGame.target(level, new GameProfile(UUID.nameUUIDFromBytes("hurtTarget".getBytes()), "hurtTarget"));
        target.setGameMode(GameType.SURVIVAL);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        place();
        level.addNewPlayer(target);
        HurtStandGame.loaded(target);
        target.setInvulnerable(false);
    }

    private static void floor() {
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 10; z++) level.setBlockAndUpdate(O.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        // a roof: rain puts NTM's fire out
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 10; z++) level.setBlockAndUpdate(O.offset(x, 8, z), Blocks.STONE.defaultBlockState());
    }

    private static void place() {
        HurtStandGame.move(target, O.getX() + 0.5, O.getY(), O.getZ() + 4.5, 180F, 0F);
        target.setDeltaMovement(Vec3.ZERO);
    }

    // ---------------------------------------------------------------- what is worn

    record Kit(String name, Supplier<Item> head, Supplier<Item> chest, Supplier<Item> legs, Supplier<Item> feet, float shield, float yellow, boolean resistance) {
        ItemStack of(EquipmentSlot slot) {
            var item = switch (slot) {
                case HEAD -> head;
                case CHEST -> chest;
                case LEGS -> legs;
                default -> feet;
            };
            return item == null ? ItemStack.EMPTY : new ItemStack(item.get());
        }
    }

    private static final List<Kit> KITS = List.of(
            new Kit("bare", null, null, null, null, 0F, 0F, false),
            new Kit("bare+shield5+yellow4", null, null, null, null, 5F, 4F, false),
            new Kit("iron", () -> Items.IRON_HELMET, () -> Items.IRON_CHESTPLATE, () -> Items.IRON_LEGGINGS, () -> Items.IRON_BOOTS, 0F, 0F, false),
            new Kit("iron+resistance2", () -> Items.IRON_HELMET, () -> Items.IRON_CHESTPLATE, () -> Items.IRON_LEGGINGS, () -> Items.IRON_BOOTS, 0F, 0F, true),
            new Kit("t51", ModItems.T51_HELMET::get, ModItems.T51_PLATE::get, ModItems.T51_LEGS::get, ModItems.T51_BOOTS::get, 0F, 0F, false),
            new Kit("hev", ModItems.HEV_HELMET::get, ModItems.HEV_PLATE::get, ModItems.HEV_LEGS::get, ModItems.HEV_BOOTS::get, 0F, 0F, false),
            new Kit("rpa", ModItems.RPA_HELMET::get, ModItems.RPA_PLATE::get, ModItems.RPA_LEGS::get, ModItems.RPA_BOOTS::get, 0F, 0F, false),
            new Kit("dns", ModItems.DNS_HELMET::get, ModItems.DNS_PLATE::get, ModItems.DNS_LEGS::get, ModItems.DNS_BOOTS::get, 0F, 0F, false),
            new Kit("euphemium", ModItems.EUPHEMIUM_HELMET::get, ModItems.EUPHEMIUM_PLATE::get, ModItems.EUPHEMIUM_LEGS::get, ModItems.EUPHEMIUM_BOOTS::get, 0F, 0F, false));

    static Kit kit(String name) {
        return KITS.stream().filter(k -> k.name().equals(name)).findFirst().orElseThrow();
    }

    /** a blow of the shooter's */
    static void mobHit(float damage) {
        HurtStandGame.hurt(target, level, source(new Hit("", DamageTypes.MOB_ATTACK, 1, damage, 1F)), damage);
    }

    static void full(ItemStack stack) {
        if (stack.isEmpty()) return;
        if (stack.isDamageableItem()) stack.setDamageValue(0);
        if (stack.getItem() instanceof ModArmorItem armor && armor.isPowered()) armor.setCharge(stack, armor.maxPower(stack));
    }

    // ---------------------------------------------------------------- the hurts

    /** who: 0 nobody, 1 the shooter at arm's length, 2 the shooter by an arrow, 3 the target itself */
    private record Hit(String name, ResourceKey<DamageType> type, int who, float damage, float part) {
    }

    private static final List<Hit> HITS = List.of(
            new Hit("player_attack", DamageTypes.PLAYER_ATTACK, 1, 8F, 1F),
            new Hit("mob_attack", DamageTypes.MOB_ATTACK, 1, 30F, 1F),
            new Hit("arrow", DamageTypes.ARROW, 2, 9F, 1F),
            new Hit("trident", DamageTypes.TRIDENT, 2, 9F, 1F),
            new Hit("thorns", DamageTypes.THORNS, 1, 3F, 1F),
            new Hit("indirect_magic", DamageTypes.INDIRECT_MAGIC, 2, 12F, 1F),
            new Hit("sonic_boom", DamageTypes.SONIC_BOOM, 1, 10F, 1F),
            new Hit("fall", DamageTypes.FALL, 0, 60F, 1F),
            new Hit("falling_anvil", DamageTypes.FALLING_ANVIL, 0, 40F, 1F),
            new Hit("lava", DamageTypes.LAVA, 0, 4F, 1F),
            new Hit("on_fire", DamageTypes.ON_FIRE, 0, 1F, 1F),
            new Hit("magic", DamageTypes.MAGIC, 0, 6F, 1F),
            new Hit("wither", DamageTypes.WITHER, 0, 1F, 1F),
            new Hit("cactus", DamageTypes.CACTUS, 0, 1F, 1F),
            new Hit("lightning_bolt", DamageTypes.LIGHTNING_BOLT, 0, 5F, 1F),
            new Hit("starve", DamageTypes.STARVE, 0, 2F, 1F),
            new Hit("drown", DamageTypes.DROWN, 0, 2F, 1F),
            new Hit("out_of_world", DamageTypes.FELL_OUT_OF_WORLD, 0, 4F, 1F),
            new Hit("hbm:physical", ModDamageTypes.PHYSICAL, 2, 12F, 1F),
            new Hit("hbm:physical head", ModDamageTypes.PHYSICAL, 2, 12F, 1.75F),
            new Hit("hbm:physical limb", ModDamageTypes.PHYSICAL, 2, 12F, 0.5F),
            new Hit("hbm:physical by oneself", ModDamageTypes.PHYSICAL, 3, 50F, 1F),
            new Hit("hbm:fire", ModDamageTypes.FIRE, 2, 6F, 1F),
            new Hit("hbm:explosive", ModDamageTypes.EXPLOSIVE, 2, 40F, 1F),
            new Hit("hbm:explosive nobody's", ModDamageTypes.EXPLOSIVE, 0, 40F, 1F),
            new Hit("hbm:electric", ModDamageTypes.ELECTRIC, 2, 10F, 1F),
            new Hit("hbm:plasma", ModDamageTypes.PLASMA, 2, 10F, 1F),
            new Hit("hbm:laser", ModDamageTypes.LASER, 2, 10F, 1F),
            new Hit("hbm:subatomic", ModDamageTypes.SUBATOMIC, 2, 10F, 1F),
            new Hit("hbm:nuclear_blast", ModDamageTypes.NUCLEAR_BLAST, 0, 50F, 1F),
            new Hit("hbm:acid", ModDamageTypes.ACID, 0, 5F, 1F),
            new Hit("hbm:meteorite", ModDamageTypes.METEORITE, 0, 30F, 1F),
            new Hit("hbm:blender", ModDamageTypes.BLENDER, 0, 30F, 1F),
            new Hit("hbm:cloud", ModDamageTypes.CLOUD, 0, 5F, 1F),
            new Hit("hbm:radiation", ModDamageTypes.RADIATION, 0, 5F, 1F),
            new Hit("hbm:lead", ModDamageTypes.LEAD, 0, 5F, 1F),
            new Hit("hbm:bang", ModDamageTypes.BANG, 0, 50F, 1F));

    private static DamageSource source(Hit h) {
        var type = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(h.type());
        return switch (h.who()) {
            case 0 -> new DamageSource(type);
            case 1 -> new DamageSource(type, shooter, shooter);
            case 2 -> new DamageSource(type, arrow(), shooter);
            default -> new DamageSource(type, target, target);
        };
    }

    private static Entity arrow() {
        Arrow a = new Arrow(level, shooter, new ItemStack(Items.ARROW), null);
        a.setPos(target.getX(), target.getEyeY(), target.getZ() - 0.5);
        return a;
    }

    private static void plan() {
        LINES.add("switch\tworn\thit\tdamage\tpart\thealth\tyellow\tshield\twear\tcharge\thurt\tpool");
        Map<String, Map<String, String>> modes = new LinkedHashMap<>();
        modes.put("arms", Map.of("balance", "arms"));
        modes.put("ntm", Map.of("balance", "ntm"));
        modes.put("door", Map.of("balance", "arms", "balance.door", "true"));
        modes.forEach((mode, keys) -> {
            STEPS.add(() -> keys(keys));
            for (Kit kit : KITS) {
                STEPS.add(() -> {
                    for (EquipmentSlot slot : WORN) {
                        ItemStack stack = kit.of(slot);
                        full(stack);
                        target.setItemSlot(slot, stack);
                    }
                });
                // the armour's points come with the wearer's tick
                rest(5);
                for (Hit h : HITS) {
                    STEPS.add(() -> hit(mode, kit, h.name(), h.damage(), h.part(), () -> {
                        DamageSource s = source(h);
                        return h.part() == 1F ? HurtStandGame.hurt(target, level, s, h.damage())
                                : HeadDamage.attack(target, h.damage(), h.part(), d -> HurtStandGame.hurt(target, level, s, d));
                    }));
                    rest(25);
                }
                STEPS.add(() -> hit(mode, kit, "explosion 2 by the shooter", 0F, 1F, () -> {
                    level.explode(shooter, target.getX(), target.getY(), target.getZ() - 2, 2F, false, Level.ExplosionInteraction.NONE);
                    return true;
                }));
                rest(25);
                // four at once: today a cap a shooter, by the door one for all
                STEPS.add(() -> hit(mode, kit, "four by 15 in a tick", 15F, 1F, () -> {
                    boolean any = false;
                    for (int i = 0; i < 4; i++) {
                        target.invulnerableTime = 0;
                        any |= HurtStandGame.hurt(target, level, source(new Hit("", DamageTypes.MOB_ATTACK, 1, 15F, 1F)), 15F);
                    }
                    return any;
                }));
                rest(25);
                armed(mode, kit);
            }
        });
    }

    // ---------------------------------------------------------------- armed: NTM's own guns, a blade, a mob, a burning

    record Gun(String name, Supplier<Item> gun, Supplier<BulletConfig> round) {
    }

    static final List<Gun> GUNS = List.of(
            new Gun("g3.r556_ap", ModItems.GUN_G3::get, () -> XFactory556mm.r556_ap),
            new Gun("greasegun.p9_fmj", ModItems.GUN_GREASEGUN::get, () -> XFactory9mm.p9_fmj),
            new Gun("spas12.g12", ModItems.GUN_SPAS12::get, () -> XFactory12ga.g12),
            new Gun("amat_subtlety.bmg50_sm", ModItems.GUN_AMAT_SUBTLETY::get, () -> XFactory50.bmg50_sm),
            new Gun("laser_pistol.capacitor", ModItems.GUN_LASER_PISTOL::get, () -> XFactoryEnergy.energy_las),
            new Gun("tesla_cannon.capacitor", ModItems.GUN_TESLA_CANNON::get, () -> XFactoryEnergy.energy_tesla),
            new Gun("congolake.g40_he", ModItems.GUN_CONGOLAKE::get, () -> XFactory40mm.g40_he),
            new Gun("flamer.flame_diesel", ModItems.GUN_FLAMER::get, () -> XFactoryFlamer.flame_diesel),
            new Gun("flamer_topaz.flame_diesel", ModItems.GUN_FLAMER_TOPAZ::get, () -> XFactoryFlamer.flame_topaz_diesel),
            new Gun("flamer_daybreaker.flame_diesel", ModItems.GUN_FLAMER_DAYBREAKER::get, () -> XFactoryFlamer.flame_daybreaker_diesel));

    private static float health, yellow, shield;
    private static long charge;

    static void begin(Kit kit) {
        floor();
        place();
        target.removeAllEffects();
        if (kit.resistance()) target.addEffect(new MobEffectInstance(HurtStandGame.RESISTANCE, 100, 1));
        target.clearFire();
        var burns = NtmApi.hazards(target);
        burns.fire = burns.phosphorus = burns.balefire = burns.blackFire = 0;
        // whoever has it is hurt half as much again by everything at ntm
        //? if >=26 {
        burns.anthrax = 0;
        //?} else {
        /*while (com.hbm.extprop.HbmLivingProps.hasAnthrax(target)) com.hbm.extprop.HbmLivingProps.decrementAnthrax(target);
        *///?}
        target.setHealth(100F);
        target.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(kit.yellow());
        target.setAbsorptionAmount(kit.yellow());
        target.invulnerableTime = 0;
        // nobody moves it down: a set that flies would be in the air
        target.setOnGround(true);
        NtmApi.player(target).shield = kit.shield();
        for (EquipmentSlot slot : WORN) full(target.getItemBySlot(slot));
        health = target.getHealth();
        yellow = target.getAbsorptionAmount();
        shield = kit.shield();
        charge = charge();
        gunner.setGameMode(GameType.SURVIVAL);
        gunner.setHealth(1000F);
        // two blocks from the target, looking at the middle of its body
        HurtStandGame.move(gunner, O.getX() + 0.5, O.getY(), O.getZ() + 2.5, 0F, (float) Math.toDegrees(Math.atan2(gunner.getEyeHeight() - 1.1, 2)));
        gunner.setYHeadRot(0F);
        gunner.setYBodyRot(0F);
        gunner.setOnGround(true);
    }

    private static void end(String mode, Kit kit, String name) {
        String left = pool(kit);
        // the set calls every hit off while its pool holds, a blast and a beam too
        if (left.startsWith("POOL") && health - target.getHealth() > 0.001F) {
            leaks++;
            LINES.add("FAIL\t" + name + " goes through euphemium with its pool full, " + mode);
        }
        LINES.add(String.join("\t", mode, kit.name(), name, "0.0", "1.0", n(health - target.getHealth()), n(yellow - target.getAbsorptionAmount()),
                n(shield - NtmApi.player(target).shield), String.valueOf(wear()), String.valueOf(charge - charge()), health > target.getHealth() ? "yes" : "no", pool(kit)));
    }

    private static List<FireLingeringEntity> puddles() {
        return level.getEntitiesOfClass(FireLingeringEntity.class, new net.minecraft.world.phys.AABB(O).inflate(16));
    }

    /** the flame at the floor with nobody there, then the target steps into what it has left burning */
    private static void puddle(String mode, Kit kit, Gun g) {
        rest(20);
        STEPS.add(() -> {
            begin(kit);
            HurtStandGame.move(target, target.getX() + 3.5, target.getY(), target.getZ() - 2, target.getYRot(), target.getXRot());
            gunner.setXRot((float) Math.toDegrees(Math.atan2(gunner.getEyeHeight(), 2)));
            shoot(g);
        });
        rest(8);
        STEPS.add(() -> {
            if (puddles().isEmpty()) LINES.add("FAIL\tno puddle of " + g.name() + ", " + mode + ", " + kit.name());
            begin(kit);
        });
        rest(2);
        STEPS.add(() -> {
            puddles().forEach(Entity::discard);
            burnOnce();
            end(mode, kit, "puddle of " + g.name());
        });
    }

    /** one period of NTM's fire: one tick of damage, whatever the age it starts at (nothing else ages the target) */
    static void burnOnce() {
        target.invulnerableTime = 0;
        for (int i = 0; i < 40; i++) {
            target.tickCount++;
            com.hbm.handler.EntityEffectHandler.onUpdate(target);
        }
    }

    /** the losses are counted from here */
    private static void count() {
        health = target.getHealth();
        yellow = target.getAbsorptionAmount();
        shield = NtmApi.player(target).shield;
        charge = charge();
    }

    private static void armed(String mode, Kit kit) {
        for (Gun g : GUNS) {
            STEPS.add(() -> {
                begin(kit);
                shoot(g);
            });
            rest(6);
            STEPS.add(() -> {
                end(mode, kit, "gun " + g.name());
                if (!g.name().startsWith("flamer")) return;
                // what the flame has set alight burns by itself
                count();
                burnOnce();
                end(mode, kit, "burn after " + g.name());
                puddles().forEach(Entity::discard);
            });
            if (g.name().startsWith("flamer")) puddle(mode, kit, g);
            // a shocked set takes the next shot otherwise, for as long as a shock and its rest last
            rest(g.name().startsWith("tesla") ? 230 : 20);
        }
        STEPS.add(() -> {
            gunner.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(ModItems.DESH_SWORD.get()));
            // the hand's rest: a FakePlayer has no ticks of its own
            for (int i = 0; i < 40; i++) gunner.doTick();
            begin(kit);
            gunner.attack(target);
            end(mode, kit, "blade desh_sword");
        });
        rest(25);
        STEPS.add(() -> {
            begin(kit);
            gunner.attack(target);
            end(mode, kit, "blade desh_sword at once");
        });
        rest(25);
        STEPS.add(() -> {
            begin(kit);
            var zombie = HurtStandGame.zombie(level);
            HurtStandGame.move(zombie, O.getX() + 0.5, O.getY(), O.getZ() + 3.5, 0F, 0F);
            HurtStandGame.strike(zombie, level, target);
            end(mode, kit, "mob zombie");
        });
        rest(25);
        // NTM's fire: a hurt in 40 ticks
        STEPS.add(() -> {
            begin(kit);
            NtmApi.hazards(target).fire = 40;
            burnOnce();
            end(mode, kit, "burn fire");
        });
        rest(25);
    }

    /** one round of it in the gunner's hand, ready; {@code made}: what is done to the gun first */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static ItemStack loaded(Gun g, java.util.function.Consumer<ItemStack> made) {
        BulletConfig round = g.round().get();
        ItemStack stack = StandNtm.bound(new ItemStack(g.gun().get()));
        made.accept(stack);
        GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
        for (int i = 0; i < gun.getConfigCount(); i++) {
            for (var receiver : NtmApi.receivers(gun.getConfig(stack, i), stack)) {
                com.hbm.items.weapon.sedna.mags.Magazine magazine = receiver.getMagazine(stack);
                magazine.setType(stack, round);
                magazine.setAmount(stack, 1);
            }
            GunBaseNTItem.setState(stack, i, GunBaseNTItem.GunState.IDLE);
            GunBaseNTItem.setTimer(stack, i, 0);
        }
        GunBaseNTItem.setIsDrawn(stack, true);
        GunBaseNTItem.setIsEquipped(stack, true);
        if (BalanceAim.key(stack) != BalanceAim.Key.NONE) GunBaseNTItem.setIsAiming(stack, true);
        gunner.setItemSlot(EquipmentSlot.MAINHAND, stack);
        return stack;
    }

    static ItemStack loaded(Gun g) {
        return loaded(g, stack -> {
        });
    }

    static void shoot(Gun g) {
        shoot(g, stack -> {
        });
    }

    static void shoot(Gun g, java.util.function.Consumer<ItemStack> made) {
        BulletConfig round = g.round().get();
        ItemStack stack = loaded(g, made);
        GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
        var inv = new net.minecraft.world.SimpleContainer(1);
        if (round.ammoItem != null) inv.setItem(0, new ItemStack(round.ammoItem.get(), 64));
        gun.handleKeybind(gunner, inv, stack, KeybindType.GUN_PRIMARY, true);
        gun.handleKeybind(gunner, inv, stack, KeybindType.GUN_PRIMARY, false);
    }

    private static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) STEPS.add(() -> {
        });
    }

    private static void hit(String mode, Kit kit, String name, float damage, float part, java.util.function.BooleanSupplier hurt) {
        place();
        target.removeAllEffects();
        if (kit.resistance()) target.addEffect(new MobEffectInstance(HurtStandGame.RESISTANCE, 100, 1));
        target.clearFire();
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        target.setHealth(100F);
        target.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(kit.yellow());
        target.setAbsorptionAmount(kit.yellow());
        target.invulnerableTime = 0;
        NtmApi.player(target).shield = kit.shield();
        for (EquipmentSlot slot : WORN) full(target.getItemBySlot(slot));
        float health = target.getHealth(), yellow = target.getAbsorptionAmount();
        long charge = charge();
        boolean was = hurt.getAsBoolean();
        LINES.add(String.join("\t", mode, kit.name(), name, n(damage), n(part), n(health - target.getHealth()), n(yellow - target.getAbsorptionAmount()),
                n(kit.shield() - NtmApi.player(target).shield), String.valueOf(wear()), String.valueOf(charge - charge()), was ? "yes" : "no", pool(kit)));
    }

    /** what is left of euphemium's pool: a hit it has let through is read by it */
    private static String pool(Kit kit) {
        return kit.name().equals("euphemium") ? EuphImmunity.describe(target) : "-";
    }

    private static int wear() {
        int out = 0;
        for (EquipmentSlot slot : WORN) out += target.getItemBySlot(slot).getDamageValue();
        return out;
    }

    private static long charge() {
        long out = 0;
        for (EquipmentSlot slot : WORN) {
            ItemStack stack = target.getItemBySlot(slot);
            if (stack.getItem() instanceof ModArmorItem armor && armor.isPowered()) out += armor.getCharge(stack);
        }
        return out;
    }

    // to the last digit of the float: "unchanged" means the same bits
    private static String n(float v) {
        return Float.toString(v);
    }

    static void keys(Map<String, String> keys) {
        Path file = net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get().resolve(ReaimTimes.FILE);
        try {
            if (keys.isEmpty()) {
                Files.deleteIfExists(file);
            } else {
                StringBuilder s = new StringBuilder();
                keys.forEach((k, v) -> s.append(k).append(" = ").append(v).append('\n'));
                Files.writeString(file, s);
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } finally {
            // read now: the sprint's ticks go faster than the second ReaimTimes waits between two looks at the file
            ReaimTimes.reloadNow();
        }
    }
}
