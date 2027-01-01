package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blockentity.turret.TurretHowardBlockEntity;
import com.hbm.blockentity.turret.TurretSentryBlockEntity;
import com.hbm.blocks.ModBlocks;
import com.hbm.entity.grenade.GrenadeUniversalEntity;
import com.hbm.entity.mob.HunterChopperEntity;
import com.hbm.entity.mob.RADBeastEntity;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.grenade.GrenadeFillingItem.EnumGrenadeFilling;
import com.hbm.items.weapon.grenade.GrenadeFuzeItem.EnumGrenadeFuze;
import com.hbm.items.weapon.grenade.GrenadeShellItem.EnumGrenadeShell;
import com.hbm.items.weapon.grenade.GrenadeUniversalItem;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory40mm;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.items.weapon.sedna.factory.XFactoryAccelerator;
import com.hbm.items.weapon.sedna.factory.XFactoryEnergy;
import com.hbm.items.weapon.sedna.factory.XFactoryFlamer;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;
import com.hbm.items.weapon.sedna.impl.GunStingerItem;
import com.hbm.lib.ModDamageTypes;
import com.mojang.authlib.GameProfile;

import acup.ntmarms.ai.MobBots;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// The one balance's mobs (MobHurts, MobHealth) on a real server with the real NTM: what their blows take off a player in
// iron and in T-51b, what gets through to them, the bosses' health with one player near and with two, through a change of
// the switch and through a save, the RAD Beast through a wall; and that at ntm all of it is NTM's. PASS or FAIL a line.
// The players, the armour and the guns are HurtTableCheck's.
public final class MobCheck {
    public static final String PROPERTY = "ntmarms.checkMobBalance";
    private static final BlockPos O = new BlockPos(0, 120, 0);

    private MobCheck() {
    }

    private static final List<Runnable> STEPS = new ArrayList<>();
    private static final List<String> OUT = new ArrayList<>();
    private static int fails;
    private static ServerLevel level;
    private static FakePlayer target, gunner, second;
    /** the damage of the last hurt of each side as it came, before anybody's hand in it */
    private static float onPlayer, onMob;
    /** a hurt of the mob: what it is, whether a player's, as it came and what it took */
    private record MobHurt(String type, boolean players, float came, float lost) {
    }

    private static final List<MobHurt> MOB_HURTS = new ArrayList<>();
    private static final Map<String, List<MobHurt>> HURTS_AT_NTM = new java.util.HashMap<>();
    /** the multiplier of the part of the mob it hit, taken after the armour (HeadDamage) */
    private static float part = 1F;
    /** the same of a person and of the mob AI's fighter, who is hurt as a person is: by the balance's own numbers */
    private static double personPart = 1, fighterPart = 1;
    private static final Map<String, Double> OFF_A_PERSON = new java.util.HashMap<>();

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingIncomingDamageEvent.class, e -> {
            if (e.getEntity() == target) {
                onPlayer = e.getAmount();
                personPart = HurtNumbers.get().part(HeadDamage.part(target));
            }
            else {
                onMob = e.getAmount();
                if (e.getEntity() == chopper) {
                    LET_IN.add(String.format(Locale.ROOT, "%s %.2f", e.getSource().getMsgId(), e.getAmount()));
                    //? if >=26 {
                    letIn += e.getAmount();
                    //?} else {
                    /*// one that comes while the last one's still counts is asked again as the two together
                    letIn = Math.max(letIn, e.getAmount());
                    *///?}
                }
                part = HeadDamage.part(e.getEntity()) == HurtNumbers.Part.HEAD ? ModelHeads.multiplier(true, false) : 1F;
                fighterPart = HurtNumbers.get().part(HeadDamage.part(e.getEntity()));
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, e -> {
            if (e.getEntity() != target) MOB_HURTS.add(new MobHurt(e.getSource().getMsgId(), e.getSource().getEntity() == gunner, onMob, taken(e)));
        });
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
                        STEPS.get(at[0]++).run();
                        return;
                    }
                    StandSprint.stop(level.getServer());
                    HurtTableCheck.keys(Map.of());
                    BulletCheck.finish(file, OUT, fails == 0 ? 0 : 1);
                } catch (Throwable t) {
                    crashed(file, t);
                }
            });
        });
    }

    private static float taken(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post e) {
        //? if >=26 {
        return e.getInflictedDamage();
        //?} else {
        /*return e.getNewDamage();
        *///?}
    }

    private static void crashed(String file, Throwable t) {
        OUT.add("FAIL\tcrashed: " + t);
        for (StackTraceElement s : t.getStackTrace()) OUT.add("    at " + s);
        BulletCheck.finish(file, OUT, 1);
    }

    private static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    private static void near(String what, double want, double got) {
        check(what, Math.abs(want - got) <= 0.01 * Math.abs(want) + 0.01, String.format(Locale.ROOT, "want %.3f, got %.3f", want, got));
    }

    private static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) STEPS.add(() -> {
        });
    }

    private static FakePlayer player(String name) {
        var p = HurtStandGame.target(level, new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()), name));
        p.setGameMode(GameType.SURVIVAL);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        p.setHealth(100F);
        HurtStandGame.move(p, O.getX() + 0.5, O.getY(), O.getZ() + 4.5, 180F, 0F);
        level.addNewPlayer(p);
        HurtStandGame.loaded(p);
        p.setInvulnerable(false);
        return p;
    }

    private static void setup() {
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) level.setChunkForced(x, z, true);
        target = player("mobsTarget");
        second = player("mobsSecond");
        gunner = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes("mobsGunner".getBytes()), "mobsGunner"));
        gunner.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        HurtTableCheck.level = level;
        HurtTableCheck.target = target;
        HurtTableCheck.gunner = gunner;
        away(second);
    }

    /** out of any boss's hundred blocks */
    private static void away(FakePlayer p) {
        HurtStandGame.move(p, O.getX() + 0.5, O.getY(), O.getZ() + 160.5, 0F, 0F);
    }

    /** thirty blocks from where the mobs are */
    private static void aside(FakePlayer p) {
        HurtStandGame.move(p, O.getX() + 0.5, O.getY(), O.getZ() + 34.5, 0F, 0F);
        p.setHealth(p.getMaxHealth());
    }

    private static void wear(LivingEntity who, HurtTableCheck.Kit kit) {
        for (EquipmentSlot slot : HurtTableCheck.WORN) {
            var stack = kit.of(slot);
            HurtTableCheck.full(stack);
            who.setItemSlot(slot, stack);
        }
    }

    private static LivingEntity make(String id) {
        //? if >=26 {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(id));
        //?} else {
        /*EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(Identifier.parse(id));
        *///?}
        return (LivingEntity) HurtStandGame.make(type, level);
    }

    private static LivingEntity mob(String id, double x, double z, boolean still) {
        LivingEntity mob = make(id);
        HurtStandGame.move(mob, O.getX() + x, O.getY(), O.getZ() + z, 0F, 0F);
        if (still && mob instanceof Mob m) m.setNoAi(true);
        level.addFreshEntity(mob);
        return mob;
    }

    private static void clear() {
        var all = new ArrayList<Entity>();
        level.getAllEntities().forEach(all::add);
        for (Entity e : all) if (e != null && !(e instanceof net.minecraft.world.entity.player.Player)) e.discard();
    }

    private static DamageSource source(ResourceKey<DamageType> type, Entity direct, Entity by) {
        var holder = level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type);
        return by == null ? new DamageSource(holder) : new DamageSource(holder, direct, by);
    }

    private static void keys(String mode) {
        STEPS.add(() -> HurtTableCheck.keys(mode.equals("ntm") ? Map.of("balance", "ntm") : Map.of("balance", "arms", "balance.door", "true")));
        rest(3);
    }

    // ---------------------------------------------------------------- a mob strikes a player

    /** what the table makes of a blow of {@code came} on somebody in {@code kit}: the numbers are the file's, whatever they are now */
    private static double table(String type, double came, HurtKind kind, String kit) {
        HurtNumbers n = HurtNumbers.get();
        return HurtDoorBase.capped(n, null, HurtRule.hurt(n, n.mob(type).force(came, kind), 1, kit.equals("bare") ? HurtNumbers.BARE : n.set(kit, null), true, false, false, 1));
    }

    private static void blow(String id, String kit) {
        STEPS.add(() -> {
            clear();
            wear(target, HurtTableCheck.kit(kit));
        });
        // the armour's points come with the wearer's tick
        rest(5);
        STEPS.add(() -> {
            HurtDoorBase.forgetLedgers();
            HurtTableCheck.begin(HurtTableCheck.kit(kit));
            LivingEntity mob = mob(id, 0.5, 3.5, true);
            HurtStandGame.strike((Mob) mob, level, target);
            near(id + " on " + kit + " (" + onPlayer + " came)", table(MobHurts.type(mob), onPlayer, HurtKind.MELEE, kit), 100 - target.getHealth());
            check(id + " strikes at all", onPlayer > 0, "" + onPlayer);
        });
        rest(20);
    }

    /** a creeper that goes off by itself, a block and a half from the player: the table's shares of what comes */
    private static void creeper(String kit) {
        STEPS.add(() -> {
            clear();
            wear(target, HurtTableCheck.kit(kit));
        });
        rest(5);
        STEPS.add(() -> {
            HurtDoorBase.forgetLedgers();
            HurtTableCheck.begin(HurtTableCheck.kit(kit));
            onPlayer = 0;
            ((Creeper) mob("minecraft:creeper", 0.5, 2.5, true)).ignite();
        });
        rest(35);
        STEPS.add(() -> {
            check("the creeper went off at " + kit, onPlayer > 10, "" + onPlayer);
            near("creeper on " + kit + " (" + onPlayer + " came)", table("creeper", onPlayer, HurtKind.BLAST, kit), 100 - target.getHealth());
        });
        rest(20);
    }

    /**
     * A nuclear creeper goes off twenty blocks away in the open, no block broken: the table's share of its wave, once the
     * door knows whose the wave is. NTM's wave has no name: till the door gives it one the line waits, neither PASS nor FAIL.
     */
    private static void nuclearCreeper(String kit) {
        List<String> names = new ArrayList<>();
        List<Float> came = new ArrayList<>();
        java.util.function.Consumer<LivingIncomingDamageEvent> ear = e -> {
            if (e.getEntity() != target) return;
            var what = HurtWhat.of(new HurtDoor.Source(e.getSource(), e.getAmount()), HurtDoorBase.strikeNow());
            names.add(what.of() + " " + what.name());
            came.add(e.getAmount());
        };
        STEPS.add(() -> {
            clear();
            HurtStandGame.griefing(level, false);
            wear(target, HurtTableCheck.kit(kit));
            HurtStandGame.move(target, 8.5, -60, 8.5, 0F, 0F);
        });
        rest(5);
        STEPS.add(() -> {
            HurtDoorBase.forgetLedgers();
            target.setHealth(100F);
            target.invulnerableTime = 0;
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingIncomingDamageEvent.class, ear);
            LivingEntity creeper = mob("hbm:entity_mob_nuclear_creeper", 0, 0, true);
            HurtStandGame.move(creeper, 8.5, -60, 28.5, 0F, 0F);
            //? if >=26 {
            ((com.hbm.entity.mob.CreeperNuclearEntity) creeper).detonate(level);
            //?} else {
            /*try {
                var goes = com.hbm.entity.mob.CreeperNuclearEntity.class.getDeclaredMethod("detonate", ServerLevel.class);
                goes.setAccessible(true);
                goes.invoke(creeper, level);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            *///?}
        });
        rest(20);
        STEPS.add(() -> {
            NeoForge.EVENT_BUS.unregister(ear);
            double lost = 100 - target.getHealth(), want = 0;
            for (float c : came) want += table("entity_mob_nuclear_creeper", c, HurtKind.BLAST, kit);
            want = HurtDoorBase.capped(HurtNumbers.get(), null, want);
            String got = came + " came as " + names + ", " + lost + " lost, the table's " + want;
            check("a nuclear creeper's wave reaches the player in " + kit, !came.isEmpty(), got);
            check("the door names a nuclear creeper's wave in " + kit, names.stream().allMatch("MOB entity_mob_nuclear_creeper"::equals), got);
            near("a nuclear creeper on " + kit, want, lost);
            clear();
            RadiationSystemNT.setRadForCoord(level, target.blockPosition(), 0);
            HurtStandGame.griefing(level, true);
        });
        rest(5);
    }

    // ---------------------------------------------------------------- the RAD Beast

    private static Goal pulse(LivingEntity beast) {
        try {
            var type = Class.forName(RADBeastEntity.class.getName() + "$RadiationAttackGoal");
            var made = type.getDeclaredConstructor(RADBeastEntity.class);
            made.setAccessible(true);
            return (Goal) made.newInstance(beast);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void wall(boolean there) {
        for (int x = -4; x <= 4; x++) for (int y = 0; y < 8; y++) level.setBlockAndUpdate(O.offset(x, y, 1), (there ? Blocks.STONE : Blocks.AIR).defaultBlockState());
    }

    private static void beasts(String mode, String kit, boolean wall) {
        STEPS.add(() -> {
            clear();
            wear(target, HurtTableCheck.kit(kit));
        });
        rest(5);
        STEPS.add(() -> {
            HurtDoorBase.forgetLedgers();
            HurtTableCheck.begin(HurtTableCheck.kit(kit));
            wall(wall);
            var beast = (Mob) mob("hbm:entity_radiation_blaze", 0.5, -2.5, true);
            beast.setTarget(target);
            pulse(beast).tick();
            boolean arms = mode.equals("arms");
            near(mode + ": a RAD Beast's pulse" + (wall ? " through a wall" : ""), arms && wall ? 16 / 3.0 : 16, onPlayer);
            near(mode + ": RAD Beast on " + kit + (wall ? " through a wall" : "") + " (" + onPlayer + " came)",
                    arms ? table("entity_radiation_blaze", onPlayer, HurtKind.BULLET, kit) : 16, 100 - target.getHealth());
            wall(false);
        });
        rest(20);
    }

    /** six of them beat for ten seconds in a closed room: the most radiation there was */
    private static void radiation(String mode, Consumer<Double> then) {
        double[] most = {0};
        BlockPos at = O.offset(0, 0, -2);
        STEPS.add(() -> {
            clear();
            HurtTableCheck.begin(HurtTableCheck.kit("bare"));
            RadiationSystemNT.setRadForCoord(level, at, 0);
            for (int i = 0; i < 6; i++) ((Mob) mob("hbm:entity_radiation_blaze", 0.5, -1.5, true)).setTarget(target);
        });
        rest(25);
        for (int t = 0; t < 200; t++) {
            boolean beats = t % 20 == 0;
            STEPS.add(() -> {
                target.setHealth(100F);
                if (beats) for (var beast : level.getEntitiesOfClass(RADBeastEntity.class, new net.minecraft.world.phys.AABB(O).inflate(20))) {
                    beast.setTarget(target);
                    pulse(beast).tick();
                }
                most[0] = Math.max(most[0], RadiationSystemNT.getRadForCoord(level, at));
            });
        }
        STEPS.add(() -> then.accept(most[0]));
        STEPS.add(() -> RadiationSystemNT.setRadForCoord(level, at, 0));
        rest(5);
    }

    // ---------------------------------------------------------------- health

    private static LivingEntity boss;

    private static void healthIs(String what, double most, double health) {
        STEPS.add(() -> {
            near(what + ": the most", most, boss.getMaxHealth());
            near(what + ": now", health, boss.getHealth());
        });
    }

    private static void reload() {
        STEPS.add(() -> {
            LivingEntity read = (LivingEntity) HurtStandGame.make(boss.getType(), level);
            //? if >=26 {
            var nobody = net.minecraft.util.ProblemReporter.DISCARDING;
            var out = net.minecraft.world.level.storage.TagValueOutput.createWithContext(nobody, level.registryAccess());
            boss.saveWithoutId(out);
            boss.discard();
            read.load(net.minecraft.world.level.storage.TagValueInput.create(nobody, level.registryAccess(), out.buildResult()));
            //?} else {
            /*var out = boss.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            boss.discard();
            read.load(out);
            *///?}
            boss = read;
        });
        rest(2);
        STEPS.add(() -> level.addFreshEntity(boss));
        rest(25);
    }

    /** {@code base}: NTM's or the game's own, over the game's limit of 1024 or not */
    private static void health(String id, double base, boolean crowd) {
        double ntm = Math.min(1024, base), ours = base * HurtNumbers.get().mob(id.substring(id.indexOf(':') + 1)).health(), more = 1 + HurtNumbers.get().row("rule", "MOB_CROWD")[0];
        STEPS.add(() -> {
            clear();
            wear(target, HurtTableCheck.kit("bare"));
            aside(target);
            away(second);
        });
        rest(2);
        STEPS.add(() -> boss = mob(id, 0.5, 0.5, true));
        rest(25);
        healthIs(id + ", one player", ours, ours);
        STEPS.add(() -> {
            boss.setHealth(boss.getMaxHealth() / 2);
            aside(second);
        });
        rest(25);
        double two = crowd ? ours * more : ours;
        healthIs(id + " at half, two players", two, two / 2);
        STEPS.add(() -> second.setGameMode(GameType.CREATIVE));
        rest(25);
        healthIs(id + ", the second in creative", ours, ours / 2);
        STEPS.add(() -> second.setGameMode(GameType.SURVIVAL));
        rest(25);
        reload();
        healthIs(id + " saved and read, two players", two, two / 2);
        keys("ntm");
        rest(25);
        healthIs(id + " at ntm", ntm, ntm / 2);
        reload();
        healthIs(id + " at ntm, saved and read", ntm, ntm / 2);
        keys("arms");
        rest(25);
        healthIs(id + " at arms again", two, two / 2);
    }

    private static void summoned(String mode, double most) {
        STEPS.add(() -> {
            clear();
            aside(target);
            away(second);
            // it neither sees nor breaks anything while it fills up
            WitherBoss wither = (WitherBoss) make("minecraft:wither");
            HurtStandGame.move(wither, O.getX() + 0.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
            wither.makeInvulnerable();
            level.addFreshEntity(wither);
            boss = wither;
        });
        rest(2);
        STEPS.add(() -> near(mode + ": a summoned Wither starts at a third", most / 3, boss.getHealth()));
        int[] left = {0};
        rest(210);
        STEPS.add(() -> left[0] = ((WitherBoss) boss).getInvulnerableTicks());
        STEPS.add(() -> check(mode + ": it fills up by the end", left[0] > 0 && left[0] < 12 && boss.getHealth() >= most * 0.97, left[0] + " ticks left, " + boss.getHealth()));
        STEPS.add(MobCheck::clear);
        rest(3);
    }

    // ---------------------------------------------------------------- a mob is hurt

    /** a round at an iron golem and at the floor a block before it: the share of what struck it that its blast alone takes off it;
     *  far: a launcher's, from where it is armed */
    private static void beside(String name, HurtTableCheck.Gun gun, boolean far, double least, double most) {
        double z = far ? 8.5 : 4.5;
        float[] lost = {0, 0};
        LivingEntity[] m = {null};
        for (int i = 0; i < 2; i++) {
            boolean floor = i == 1;
            STEPS.add(() -> {
                clear();
                HurtTableCheck.begin(HurtTableCheck.kit("bare"));
                aside(target);
                m[0] = mob("minecraft:iron_golem", 0.5, z, true);
                HurtStandGame.move(gunner, O.getX() + 0.5, O.getY(), O.getZ() - (far ? 3.5 : 1.5), 0F, 0F);
            });
            rest(25);
            STEPS.add(() -> {
                m[0].getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
                m[0].setHealth(500F);
                m[0].invulnerableTime = 0;
                aim(floor ? new Vec3(O.getX() + 0.5, O.getY(), O.getZ() + z - 1.7) : m[0].getBoundingBox().getCenter());
                HurtTableCheck.shoot(gun);
            });
            rest(far ? 30 : 8);
            STEPS.add(() -> lost[floor ? 1 : 0] = 500F - m[0].getHealth());
        }
        STEPS.add(() -> check(name + " a block from an iron golem", lost[1] >= least * lost[0] && lost[1] <= most * lost[0] && lost[0] > 0,
                lost[1] + " of " + lost[0] + " when it is struck"));
        rest(3);
    }

    private interface Strike {
        void on(LivingEntity mob);
    }

    private static final Map<String, Float> AT_NTM = new java.util.HashMap<>();

    /** the same hurt at ntm and at arms: {@code floor}: at arms never less than a fifth of what came */
    /** the fire's ticks fall differently from one time to the next: each of its hurts against NTM's own of the same kind */
    private static void fire(String what) {
        var ntm = HURTS_AT_NTM.get(what);
        double least = HurtNumbers.get().row("rule", "MOB_MIN")[0];
        var wrong = MOB_HURTS.stream().filter(h -> ntm.stream().noneMatch(n -> n.type().equals(h.type()) && Math.abs(n.came() - h.came()) < 0.01
                && Math.abs(h.lost() - Math.max(n.lost(), h.players() ? least * h.came() : 0)) < 0.02)).toList();
        check(what + ": each hurt as at ntm", wrong.isEmpty() && Math.abs(ntm.size() - MOB_HURTS.size()) <= 1, "at ntm " + ntm + ", at arms " + MOB_HURTS);
    }

    private static void hurt(String mode, String name, String id, Consumer<LivingEntity> ready, int wait, boolean floor, Strike strike) {
        float[] before = {0};
        LivingEntity[] m = {null};
        STEPS.add(() -> {
            clear();
            HurtTableCheck.begin(HurtTableCheck.kit("bare"));
            aside(target);
            m[0] = mob(id, 0.5, 4.5, true);
            ready.accept(m[0]);
        });
        rest(25);
        STEPS.add(() -> {
            // the same health in both: what counts is the hurt
            m[0].getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
            m[0].setHealth(m[0].getMaxHealth());
            m[0].invulnerableTime = 0;
            before[0] = m[0].getHealth();
            onMob = 0;
            fighterPart = 1;
            MOB_HURTS.clear();
            strike.on(m[0]);
        });
        rest(wait);
        STEPS.add(() -> {
            float lost = before[0] - m[0].getHealth();
            String what = name + " on " + id;
            boolean fire = name.startsWith("a flame");
            if (fire) OUT.add("fire\t" + mode + "\t" + what + "\t" + MOB_HURTS);
            if (mode.equals("ntm")) {
                HURTS_AT_NTM.put(what, List.copyOf(MOB_HURTS));
                AT_NTM.put(what, lost);
                OUT.add("ntm\t" + what + "\t" + onMob + " came, " + lost + " lost");
                return;
            }
            if (fire) {
                fire(what);
                return;
            }
            Double person = OFF_A_PERSON.get(name);
            if (person != null) {
                //? if <26 {
                /*// DE looks at one by lines, and the ground hides the feet from a shell: of a mob a line or two fewer or more than of a person
                if (name.startsWith("a 40 mm shell") && Math.abs(lost / (person * fighterPart) - 1) <= 0.05) lost = (float) (person * fighterPart);
                *///?}
                near(what + " as off a person (" + onMob + " came)", person * fighterPart, lost);
                return;
            }
            double want = Math.max(AT_NTM.get(what), floor ? HurtNumbers.get().row("rule", "MOB_MIN")[0] * onMob * part : 0);
            near(what + " (" + onMob + " came, at ntm " + AT_NTM.get(what) + ")", want, lost);
        });
        rest(3);
    }

    /** what the same takes off a person in the same, for {@link #hurt} of the same name */
    private static void person(String name, HurtTableCheck.Kit kit, int wait, Strike strike) {
        STEPS.add(() -> {
            clear();
            wear(target, kit);
            HurtTableCheck.begin(kit);
        });
        rest(25);
        STEPS.add(() -> {
            HurtTableCheck.begin(kit);
            personPart = 1;
            strike.on(target);
        });
        rest(wait);
        STEPS.add(() -> {
            double lost = (100F - target.getHealth()) / personPart;
            check(name + " on a person", lost > 0, lost + " lost of the body");
            OFF_A_PERSON.put(name, lost);
            wear(target, HurtTableCheck.kit("bare"));
        });
        rest(3);
    }

    private static final HurtTableCheck.Gun PISTOL = new HurtTableCheck.Gun("", ModItems.GUN_GREASEGUN::get, () -> XFactory9mm.p9_fmj);
    private static final HurtTableCheck.Gun SHELL = new HurtTableCheck.Gun("", ModItems.GUN_CONGOLAKE::get, () -> XFactory40mm.g40_he);
    private static final HurtTableCheck.Gun FLAME = new HurtTableCheck.Gun("", ModItems.GUN_FLAMER::get, () -> XFactoryFlamer.flame_diesel);

    private static void hurts(String mode) {
        Consumer<LivingEntity> bare = m -> {
        };
        for (String id : List.of("hbm:entity_glyphid_behemoth", "hbm:entity_glyphid_brenda", "minecraft:iron_golem", "minecraft:zombie")) {
            for (float damage : new float[] {2F, 10F, 60F})
                hurt(mode, "a player's " + damage, id, bare, 1, true, m -> HurtStandGame.hurt(m, level, source(ModDamageTypes.PHYSICAL, gunner, gunner), damage));
            hurt(mode, "nobody's 10", id, bare, 1, false, m -> HurtStandGame.hurt(m, level, source(ModDamageTypes.PHYSICAL, null, null), 10F));
            hurt(mode, "a pistol", id, bare, 5, true, m -> HurtTableCheck.shoot(PISTOL));
        }
        hurt(mode, "a zombie's 10", "hbm:entity_glyphid_behemoth", bare, 1, false, m -> {
            var zombie = mob("minecraft:zombie", 0.5, 7.5, true);
            HurtStandGame.hurt(m, level, source(DamageTypes.MOB_ATTACK, zombie, zombie), 10F);
        });
        // fighters of the authors' files
        for (String id : List.of("minecraft:zombie", "minecraft:skeleton")) for (boolean in : new boolean[] {false, true}) {
            Consumer<LivingEntity> taken = m -> {
                MobBots.take(m);
                if (in) wear(m, HurtTableCheck.kit("t51"));
            };
            String who = in ? ", a fighter in T-51b" : ", a fighter";
            if (mode.equals("arms") && id.equals("minecraft:zombie")) {
                var kit = HurtTableCheck.kit(in ? "t51" : "bare");
                person("a pistol" + who, kit, 5, m -> HurtTableCheck.shoot(PISTOL));
                person("a player's 2" + who, kit, 1, m -> HurtStandGame.hurt(m, level, source(ModDamageTypes.PHYSICAL, gunner, gunner), 2F));
                person("a 40 mm shell" + who, kit, 6, m -> HurtTableCheck.shoot(SHELL));
            }
            hurt(mode, "a pistol" + who, id, taken, 5, true, m -> HurtTableCheck.shoot(PISTOL));
            hurt(mode, "a player's 2" + who, id, taken, 1, true, m -> HurtStandGame.hurt(m, level, source(ModDamageTypes.PHYSICAL, gunner, gunner), 2F));
            hurt(mode, "a 40 mm shell" + who, id, taken, 6, true, m -> HurtTableCheck.shoot(SHELL));
        }
        // a set of the balance's table on a mob is NTM's too
        var t51 = HurtTableCheck.kit("t51");
        for (String id : List.of("hbm:entity_fbi", "minecraft:zombie")) {
            Consumer<LivingEntity> dressed = m -> {
                if (id.endsWith("zombie")) wear(m, t51);
                else {
                    // one in five of them comes in it
                    m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ModItems.SECURITY_HELMET.get()));
                    m.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ModItems.SECURITY_PLATE.get()));
                    m.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ModItems.SECURITY_LEGS.get()));
                    m.setItemSlot(EquipmentSlot.FEET, new ItemStack(ModItems.SECURITY_BOOTS.get()));
                }
            };
            String in = id.endsWith("zombie") ? " in T-51b" : " in Security";
            hurt(mode, "a pistol, one" + in, id, dressed, 5, true, m -> HurtTableCheck.shoot(PISTOL));
            hurt(mode, "a 40 mm shell, one" + in, id, dressed, 6, true, m -> HurtTableCheck.shoot(SHELL));
            hurt(mode, "a flame and its fire, one" + in, id, dressed, 60, false, m -> HurtTableCheck.shoot(FLAME));
            hurt(mode, "a sword's 12, one" + in, id, dressed, 1, true, m -> HurtStandGame.hurt(m, level, source(DamageTypes.PLAYER_ATTACK, gunner, gunner), 12F));
        }
    }

    /** the owner's set, by how much more the same shot takes off a golem, which has no armour */
    private static void boost(String mode, String set, double times) {
        float[] lost = new float[2];
        for (int i = 0; i < 2; i++) {
            int n = i;
            LivingEntity[] m = {null};
            STEPS.add(() -> {
                clear();
                HurtTableCheck.begin(HurtTableCheck.kit("bare"));
                aside(target);
                wear(gunner, HurtTableCheck.kit(n == 0 ? "bare" : set));
                m[0] = mob("minecraft:iron_golem", 0.5, 4.5, true);
            });
            rest(25);
            STEPS.add(() -> HurtTableCheck.shoot(PISTOL));
            rest(5);
            STEPS.add(() -> lost[n] = m[0].getMaxHealth() - m[0].getHealth());
        }
        STEPS.add(() -> {
            near(mode + ": a pistol of one in " + set + " on a golem, times", times, lost[1] / lost[0]);
            wear(gunner, HurtTableCheck.kit("bare"));
        });
    }

    private static final java.util.Set<String> UFO_HURTS = new java.util.TreeSet<>();

    /** what NTM's UFO shoots is a UFO's blow to the door, with the table's share of its damage */
    private static void ufo(String attack) {
        LivingEntity[] it = {null};
        int[] hits = {0}, wrong = {0};
        java.util.function.Consumer<LivingIncomingDamageEvent> ear = e -> {
            if (e.getEntity() == target && it[0] != null) {
                var what = HurtWhat.of(new HurtDoor.Source(e.getSource(), e.getAmount()), HurtDoorBase.strikeNow());
                UFO_HURTS.add(what.of() + " " + what.name());
            }
        };
        STEPS.add(() -> {
            clear();
            UFO_HURTS.clear();
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingIncomingDamageEvent.class, ear);
            wear(target, HurtTableCheck.kit("bare"));
            it[0] = mob("hbm:entity_ufo", 0, 0, true);
            HurtStandGame.move(it[0], 28.5, -40, 8.5, 0F, 0F);
        });
        rest(5);
        for (int i = 0; i < 12; i++) {
            STEPS.add(() -> {
                HurtDoorBase.forgetLedgers();
                HurtStandGame.move(target, 8.5, -60, 8.5, 0F, 0F);
                target.setHealth(100F);
                target.invulnerableTime = 0;
                onPlayer = 0;
                try {
                    var shoot = it[0].getClass().getDeclaredMethod(attack, Entity.class);
                    shoot.setAccessible(true);
                    shoot.invoke(it[0], target);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            });
            rest(40);
            STEPS.add(() -> {
                if (!(onPlayer > 0)) return;
                hits[0]++;
                double want = table("entity_ufo", onPlayer, HurtKind.MELEE, "bare"), lost = 100 - target.getHealth();
                OUT.add("ufo\t" + attack + "\t" + onPlayer + " came, " + lost + " lost, the table's " + want);
                if (Math.abs(want - lost) > 0.02) wrong[0]++;
            });
        }
        STEPS.add(() -> {
            NeoForge.EVENT_BUS.unregister(ear);
            check("arms: a UFO's " + attack + " hits and is a UFO's blow", hits[0] > 0 && UFO_HURTS.equals(java.util.Set.of("MOB entity_ufo")), hits[0] + " of 12, " + UFO_HURTS);
            check("arms: and takes the table's share", hits[0] > 0 && wrong[0] == 0, wrong[0] + " wrong of " + hits[0]);
            clear();
        });
        rest(3);
    }

    // ---------------------------------------------------------------- the Hunter Chopper: what takes it

    private static final String CHOPPER = "hbm:entity_mob_hunter_chopper";
    private static HunterChopperEntity chopper;
    /** the hurts the helicopter has let in of the last strike, before the armour */
    private static final List<String> LET_IN = new ArrayList<>();
    private static float letIn;
    /** its rounds hit by chance: ten of forty ticks once, five the next time */
    private static final String HOWARD = "a Howard's 40 ticks";
    /** what each strike took off it at ntm */
    private static final Map<String, Float> CHOPPER_AT_NTM = new java.util.HashMap<>();

    private static void chopperStands() {
        clear();
        HurtTableCheck.begin(HurtTableCheck.kit("bare"));
        aside(target);
        chopper = (HunterChopperEntity) mob(CHOPPER, 0.5, 9.5, true);
        HurtStandGame.move(chopper, O.getX() + 0.5, O.getY() + 3, O.getZ() + 9.5, 0F, 0F);
        HurtStandGame.move(gunner, O.getX() + 0.5, O.getY(), O.getZ() - 3.5, 0F, 0F);
    }

    private static Vec3 middle() {
        return chopper.getBoundingBox().getCenter();
    }

    private static void aim(Vec3 at) {
        Vec3 d = at.subtract(gunner.getEyePosition());
        HurtStandGame.move(gunner, gunner.getX(), gunner.getY(), gunner.getZ(), (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.asin(d.y / d.length())));
        gunner.setYHeadRot(gunner.getYRot());
        gunner.setYBodyRot(gunner.getYRot());
    }

    // NTM: DE names the shooter as a blast's direct source too, and its helicopter takes nothing that has one: of a gun's
    // rockets and shells neither. NTM NEXT's names nobody there
    //? if >=26 {
    private static final boolean BLASTS_IGNORED = false;
    //?} else {
    /*private static final boolean BLASTS_IGNORED = true;
    *///?}

    /** nothing: what NTM says of it by its code is that it takes nothing (true), something (false), or it is not known (null) */
    private static void chopper(String mode, String name, int wait, Boolean nothing, Runnable strike) {
        STEPS.add(MobCheck::chopperStands);
        rest(5);
        STEPS.add(() -> {
            LET_IN.clear();
            letIn = 0;
            strike.run();
        });
        rest(wait);
        STEPS.add(() -> {
            float lost = chopper.getMaxHealth() - chopper.getHealth();
            OUT.add("chopper\t" + mode + "\t" + name + "\t" + String.format(Locale.ROOT, "%.2f HP off", lost) + "\t" + LET_IN);
            if (nothing != null) check(mode + ": the Hunter Chopper takes " + (nothing ? "nothing" : "something") + " of " + name, nothing == (lost == 0), "" + lost);
            if (name.equals(HOWARD)) check(mode + ": what hits the Hunter Chopper of " + name + " comes off it whole", lost > 0 && Math.abs(letIn - lost) <= 0.01, letIn + " and " + lost);
            else if (mode.equals("ntm")) CHOPPER_AT_NTM.put(name, lost);
            else {
                // what flies by chance is not the same twice
                float was = CHOPPER_AT_NTM.get(name);
                check("arms: as at ntm, " + name, Math.abs(was - lost) <= 0.25 * was + 0.01, was + " and " + lost);
            }
        });
        rest(3);
    }

    private static HurtTableCheck.Gun gun(java.util.function.Supplier<net.minecraft.world.item.Item> gun, java.util.function.Supplier<BulletConfig> round) {
        return new HurtTableCheck.Gun("", gun, round);
    }

    private static void shootAt(HurtTableCheck.Gun gun, boolean near) {
        // near: the floor before it, a block short of it
        aim(near ? new Vec3(O.getX() + 0.5, O.getY(), O.getZ() + 4.5) : middle());
        HurtTableCheck.shoot(gun);
    }

    /** the Stinger fires locked on alone: the lock as three seconds of aiming give it, on what NTM's own search finds */
    private static void stinger(int round) {
        aim(middle());
        int found = GunStingerItem.getLockonTarget(gunner, 150, 10);
        check("the Stinger's lock finds the Hunter Chopper", found == chopper.getId(), "entity " + found);
        HurtTableCheck.shoot(gun(ModItems.GUN_STINGER::get, () -> XFactoryRocket.rocket_rpzb[round]), stack -> {
            GunBaseNTItem.setLockonTarget(stack, found);
            GunBaseNTItem.setIsLockedOn(stack, true);
        });
    }

    /** whom it locks on: a lone zombie as well as a boss */
    private static void stingerLock() {
        clear();
        HurtTableCheck.begin(HurtTableCheck.kit("bare"));
        aside(target);
        var zombie = mob("minecraft:zombie", 0.5, 9.5, true);
        HurtStandGame.move(gunner, O.getX() + 0.5, O.getY(), O.getZ() - 3.5, 0F, 0F);
        aim(zombie.getBoundingBox().getCenter());
        int found = GunStingerItem.getLockonTarget(gunner, 150, 10);
        check("the Stinger's lock finds a lone zombie", found == zombie.getId(), "entity " + found);
    }

    private static java.lang.reflect.Field turretField(Class<?> of, String name) throws NoSuchFieldException {
        for (Class<?> c = of; c != null; c = c.getSuperclass()) {
            for (var f : c.getDeclaredFields()) if (f.getName().equals(name)) {
                f.setAccessible(true);
                return f;
            }
        }
        throw new NoSuchFieldException(name);
    }

    /** NTM's own turret, aimed at the helicopter, its firing ticks run */
    private static void turret(TurretBaseNTBlockEntity t, int ticks) {
        try {
            t.setLevel(level);
            Vec3 d = middle().subtract(t.getTurretPos());
            turretField(t.getClass(), "rotationYaw").setDouble(t, -Math.atan2(d.x, d.z));
            turretField(t.getClass(), "rotationPitch").setDouble(t, Math.asin(d.y / d.length()));
            t.target = chopper;
            turretField(t.getClass(), "tPos").set(t, middle());
            if (t instanceof TurretHowardBlockEntity) turretField(t.getClass(), "loaded").setInt(t, 100);
            else t.setItem(1, XFactory9mm.p9_fmj.ammoStack().copyWithCount(64));
            for (int i = 0; i < ticks; i++) t.updateFiringTick();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void chopper(String mode) {
        BlockPos at = O.offset(0, 0, -3);
        var quadro = gun(ModItems.GUN_QUADRO::get, () -> XFactoryRocket.rocket_qd[0]);
        var panzer = gun(ModItems.GUN_PANZERSCHRECK::get, () -> XFactoryRocket.rocket_rpzb[0]);
        chopper(mode, "carbine r762_fmj", 8, true, () -> shootAt(gun(ModItems.GUN_CARBINE::get, () -> XFactory762mm.r762_fmj), false));
        chopper(mode, "spas12 g12", 8, true, () -> shootAt(gun(ModItems.GUN_SPAS12::get, () -> XFactory12ga.g12), false));
        chopper(mode, "a sword's 12", 2, true, () -> HurtStandGame.hurt(chopper, level, source(DamageTypes.PLAYER_ATTACK, gunner, gunner), 12F));
        chopper(mode, "a rocket's own hit of 40", 2, true, () -> HurtStandGame.hurt(chopper, level, source(ModDamageTypes.EXPLOSIVE, gunner, gunner), 40F));
        chopper(mode, "a player's blast of 40", 2, false, () -> HurtStandGame.hurt(chopper, level, source(ModDamageTypes.EXPLOSIVE, null, gunner), 40F));
        chopper(mode, "panzerschreck rocket_rpzb_he", 30, BLASTS_IGNORED, () -> shootAt(panzer, false));
        chopper(mode, "panzerschreck rocket_rpzb_he on the floor near", 30, null, () -> shootAt(panzer, true));
        chopper(mode, "quadro rocket_qd_he", 30, BLASTS_IGNORED, () -> shootAt(quadro, false));
        chopper(mode, "quadro rocket_qd_he on the floor near", 30, null, () -> shootAt(quadro, true));
        for (int r : new int[] {0, 1}) chopper(mode, "stinger rocket " + r + ", locked on", 60, BLASTS_IGNORED, () -> stinger(r));
        chopper(mode, "congolake g40_he", 30, BLASTS_IGNORED, () -> shootAt(SHELL, false));
        chopper(mode, "congolake g40_he on the floor near", 30, null, () -> shootAt(SHELL, true));
        chopper(mode, "tau tau_uranium", 5, null, () -> shootAt(gun(ModItems.GUN_TAU::get, () -> XFactoryAccelerator.tau_uranium), false));
        chopper(mode, "lasrifle capacitor", 5, null, () -> shootAt(gun(ModItems.GUN_LASRIFLE::get, () -> XFactoryEnergy.energy_las), false));
        chopper(mode, "a hand grenade HE a block under it", 5, null, () -> {
            var grenade = new GrenadeUniversalEntity(level, GrenadeUniversalItem.make(EnumGrenadeShell.STICK,
                    EnumGrenadeFilling.HE, EnumGrenadeFuze.IMPACT));
            grenade.setThrower(gunner);
            grenade.setPos(chopper.getX(), chopper.getY() - 1, chopper.getZ());
            grenade.explode();
        });
        chopper(mode, "a Sentry's round p9_fmj", 10, null, () -> turret(new TurretSentryBlockEntity(at, ModBlocks.TURRET_SENTRY.get().defaultBlockState()), 10));
        chopper(mode, HOWARD, 3, null, () -> turret(new TurretHowardBlockEntity(at, ModBlocks.TURRET_HOWARD.get().defaultBlockState()), 40));

        // the whole fight
        int[] shots = {0};
        STEPS.add(MobCheck::chopperStands);
        rest(5);
        STEPS.add(() -> near(mode + ": the Hunter Chopper's health", 750 * (mode.equals("ntm") ? 1 : HurtNumbers.get().mob("entity_mob_hunter_chopper").health()), chopper.getHealth()));
        for (int i = 0; i < 40; i++) {
            STEPS.add(() -> {
                if (chopper.isDying()) return;
                shots[0]++;
                if (BLASTS_IGNORED) HurtStandGame.hurt(chopper, level, source(ModDamageTypes.EXPLOSIVE, null, gunner), 40F);
                else shootAt(quadro, false);
            });
            rest(24);
        }
        STEPS.add(() -> {
            check(mode + (BLASTS_IGNORED ? ": blasts of 40" : ": rockets of the Quadro") + " bring the Hunter Chopper down", chopper.isDying(), shots[0] + " of them, " + chopper.getHealth() + " HP left");
            HurtStandGame.move(gunner, O.getX() + 0.5, O.getY(), O.getZ() + 60.5, 0F, 0F);
            // the blasts' push, which it has not moved by while it was held still, would throw it out of the loaded chunks
            chopper.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            chopper.setNoAi(false);
        });
        // 180 blocks to the ground, and it falls by 0.9 a tick at most
        rest(300);
        STEPS.add(() -> check(mode + ": it falls and is gone", chopper.isRemoved(), "at " + chopper.position()));
        STEPS.add(MobCheck::clear);
        rest(3);
    }

    private record Shot(String what, float came, float lost) {
    }

    private static final List<Shot> SHOTS = new ArrayList<>();
    private static LivingEntity fighter;
    private static String shotWith = "";
    private static float shotBefore;

    static {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingIncomingDamageEvent.class, e -> {
            if (e.getEntity() != target || fighter == null || e.getSource().getEntity() != fighter) return;
            shotWith = HurtWhat.of(new HurtDoor.Source(e.getSource(), e.getAmount()), HurtDoorBase.strikeNow()).toString();
            shotBefore = e.getAmount();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.living.LivingDamageEvent.Post.class, e -> {
            if (e.getEntity() == target && fighter != null && e.getSource().getEntity() == fighter) SHOTS.add(new Shot(shotWith, shotBefore, taken(e)));
        });
    }

    /** NTM's agent and a mob taken by the authors' files, each with its G3 against a player in {@code kit}: what their rounds are to the door and take */
    private static void fight(String kit) {
        Map<String, List<Shot>> all = new java.util.LinkedHashMap<>();
        for (String id : List.of("hbm:entity_fbi", "minecraft:zombie", "minecraft:skeleton")) {
            STEPS.add(() -> {
                clear();
                StandSprint.stop(level.getServer());
                wear(target, HurtTableCheck.kit(kit));
                HurtTableCheck.begin(HurtTableCheck.kit(kit));
                HurtStandGame.move(target, 8.5, -60, 8.5, 0F, 0F);
                SHOTS.clear();
                fighter = mob(id, 8, 18, false);
                HurtStandGame.move(fighter, 8.5, -60, 18.5, 180F, 0F);
                // it sees where its head looks, and snapTo turns the body alone: a head left the other way never finds him
                fighter.setYHeadRot(180F);
                fighter.setYBodyRot(180F);
                // by day a zombie burns before it has shot enough
                level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "time set midnight");
                MobBots.take(fighter);
            });
            for (int t = 0; t < 600; t++) {
                boolean say = t % 150 == 100;
                STEPS.add(() -> {
                    if (SHOTS.size() < 12) target.setHealth(100F);
                    else fighter.discard();
                    if (say && !fighter.isRemoved()) OUT.add("fighter\t" + id + "\t" + kit + "\t" + SHOTS.size() + " hits, " + MobBots.state(fighter));
                });
            }
            STEPS.add(() -> {
                all.put(id, List.copyOf(SHOTS));
                for (Shot s : SHOTS) OUT.add("shot\t" + id + "\t" + kit + "\t" + s);
                fighter = null;
                StandSprint.start(level.getServer());
            });
        }
        STEPS.add(() -> {
            var kinds = all.values().stream().map(l -> l.stream().map(Shot::what).distinct().toList()).toList();
            check("the fighters' rounds are the agent's to the door, on " + kit, kinds.stream().allMatch(k -> k.size() == 1) && kinds.stream().distinct().count() == 1, kinds.toString());
            // by parts of the body: the same few shares of what came
            var shares = all.values().stream().map(l -> l.stream().map(s -> Math.round(100 * s.lost() / s.came())).sorted().distinct().toList()).toList();
            OUT.add("shares\t" + kit + "\t" + shares);
            aside(target);
        });
        rest(20);
    }
    private static void plan() {
        keys("arms");
        fight("bare");
        fight("iron");
        fight("t51");
        for (String id : List.of("minecraft:zombie", "hbm:entity_glyphid_brawler", "hbm:entity_glyphid_blaster", "hbm:entity_glyphid_digger", "hbm:entity_glyphid_behemoth", "hbm:entity_glyphid_brenda",
                "hbm:entity_glyphid_nuclear")) for (String kit : List.of("bare", "iron", "t51")) blow(id, kit);
        for (String kit : List.of("bare", "iron", "t51")) creeper(kit);
        for (String kit : List.of("bare", "iron", "t51")) beasts("arms", kit, false);
        beasts("arms", "bare", true);
        beasts("arms", "t51", true);
        double[] rad = {0};
        radiation("arms", most -> {
            rad[0] = most;
            check("arms: six RAD Beasts leave some radiation, 100 at most", most > 1 && most <= 100.01, "" + most);
        });
        keys("ntm");
        radiation("ntm", most -> check("ntm: they leave more", most > 100 && most > rad[0], "" + most));
        beasts("ntm", "bare", true);
        keys("arms");

        health("minecraft:wither", 300, true);
        health("hbm:entity_mob_mask_man", 1000, true);
        health("minecraft:warden", 500, true);
        health("minecraft:ender_dragon", 200, true);
        health("hbm:entity_radiation_blaze", 120, false);
        health("hbm:entity_glyphid_behemoth", 125, true);
        health("hbm:entity_glyphid_brenda", 250, true);
        health("hbm:entity_glyphid_nuclear", 100, false);
        health("hbm:entity_glyphid_digger", 50, false);
        health("hbm:entity_mob_hunter_chopper", 750, true);
        health("hbm:entity_balls_o_tron", 15000, true);
        health("hbm:entity_ufo", 20000, false);
        health("minecraft:ravager", 100, false);
        health("minecraft:zombie", 20, false);
        summoned("arms", 300 * HurtNumbers.get().mob("wither").health());
        STEPS.add(() -> {
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(5000);
            near("arms: a player's health has the game's limit", 1024, target.getMaxHealth());
            target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        });
        keys("ntm");
        summoned("ntm", 300);

        hurts("ntm");
        boost("ntm", "dns", 1);
        keys("arms");
        hurts("arms");
        // the blast is whole for a mob the round did not strike
        beside("an explosive shell", gun(ModItems.GUN_MARESLEG::get, () -> XFactory12ga.g12_explosive), false, 0.45, 0.9);
        beside("a 40 mm shell", SHELL, true, 0.45, 0.95);
        beside("a rocket", gun(ModItems.GUN_PANZERSCHRECK::get, () -> XFactoryRocket.rocket_rpzb[0]), true, 0.45, 0.95);
        // it drops on its way and lands 1.8 blocks off: 45 x (1 - 1.8 / 3), where the strike itself is 52
        beside("the GL-54's grenade", gun(acup.ntmarms.gl54.Gl54Items.GUN::get, acup.ntmarms.gl54.Gl54Ammo::he), true, 0.3, 0.95);
        boost("arms", "dns", HurtNumbers.get().set("dns", null).apex().hit());
        ufo("laserAttack");
        ufo("rocketAttack");
        for (String kit : List.of("bare", "t51")) nuclearCreeper(kit);
        // last: it breaks the floor as it falls
        keys("ntm");
        STEPS.add(MobCheck::stingerLock);
        chopper("ntm");
        keys("arms");
        chopper("arms");
    }
}
