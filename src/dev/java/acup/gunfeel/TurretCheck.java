package acup.gunfeel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.hbm.blockentity.turret.TurretBaseNTBlockEntity;
import com.hbm.blocks.ModBlocks;
import com.hbm.entity.ModEntities;
import com.hbm.entity.projectile.ArtilleryRocketEntity;
import com.hbm.entity.projectile.ArtilleryShellEntity;
import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.items.ModItems;
import com.hbm.items.weapon.AmmoArtyItem.ArtilleryShellType;
import com.hbm.items.weapon.AmmoHIMARSItem.HIMARSRocketType;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory40mm;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory9mm;
import com.hbm.items.weapon.sedna.factory.XFactoryAccelerator;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;
import com.mojang.authlib.GameProfile;

import acup.gunfeel.HurtDoorBase.By;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// NTM's turrets on a dedicated server, placed, fired, hit, dug up and mended by the game's and NTM's own code: what each
// takes off a player and by whose name, the fights the balance was counted with, the hits each stands, what mends it, and
// that all of it is NTM's with the switch at ntm: ./gradlew runCheckHurts -Pturrets -PnoAssets. PASS or FAIL a line.
public final class TurretCheck {
    public static final String PROPERTY = "ntmgunfeel.checkTurrets";
    private static final BlockPos O = new BlockPos(0, 120, 0);
    private static final Map<String, String> DOOR = Map.of("balance", "arms", "balance.door", "true"), NTM = Map.of("balance", "ntm");

    private TurretCheck() {
    }

    private static final List<Runnable> STEPS = new ArrayList<>();
    private static final List<String> LINES = new ArrayList<>();
    private static final List<HurtDoorBase.Loss> LOSSES = new ArrayList<>();
    private static int fails;
    private static ServerLevel level;
    private static FakePlayer target, by;
    // the turrets at work and whom they are made to see: NTM's do not take a FakePlayer for a player
    private static final List<TurretBaseNTBlockEntity> FIRING = new ArrayList<>();
    private static @Nullable LivingEntity seen;
    // what a mob has lost in each tick
    private static @Nullable Mob mob;
    private static final List<Float> TICKS = new ArrayList<>();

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
            public boolean canHarmPlayer(Player other) {
                return true;
            }
        };
        p.setGameMode(GameType.SURVIVAL);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        return p;
    }

    private static void setup() {
        level.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        HurtTableCheck.keys(DOOR);
        target = player("turretTarget");
        by = player("turretBy");
        HurtTableCheck.level = level;
        // whose gun HurtTableCheck.shoot fires
        HurtTableCheck.gunner = by;
        floor();
        stand();
        level.addNewPlayer(target);
        target.connection.markClientLoaded();
        target.setInvulnerable(false);
        HurtDoorBase.onLoss(LOSSES::add);
    }

    private static void floor() {
        BlockPos.betweenClosed(O.offset(-12, -1, -6), O.offset(12, -1, 26)).forEach(p -> level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState()));
        // whatever the last piece has left: turrets, walls, fires. A turret's cells go with its block
        BlockPos.betweenClosed(O.offset(-12, 0, -6), O.offset(12, 4, 26)).forEach(p -> {
            if (!level.getBlockState(p).isAir()) level.removeBlock(p, false);
        });
    }

    private static void stand() {
        target.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
        target.setDeltaMovement(Vec3.ZERO);
        target.setOnGround(true);
    }

    private static void tick() {
        by.doTick();
        // nobody ticks a FakePlayer
        if (target.invulnerableTime > 0) target.invulnerableTime--;
        stand();
        for (var turret : FIRING) {
            turret.isOn = true;
            turret.setPower(turret.getMaxPower());
            turret.target = seen;
        }
        if (mob != null) {
            TICKS.add(mob.getMaxHealth() - mob.getHealth());
            mob.setHealth(mob.getMaxHealth());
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

    /** an empty stand, a sound target, nothing owed */
    private static void clear() {
        FIRING.clear();
        seen = null;
        if (mob != null) mob.discard();
        mob = null;
        TICKS.clear();
        for (Entity e : level.getEntitiesOfClass(Entity.class, new AABB(O).inflate(64), e -> !(e instanceof Player))) e.discard();
        floor();
        for (EquipmentSlot slot : HurtTableCheck.WORN) target.setItemSlot(slot, ItemStack.EMPTY);
        whole();
        by.getInventory().clearContent();
        by.snapTo(O.getX() + 6.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
        by.setHealth(1000F);
    }

    /** the target is sound again, and the cap owes nothing */
    private static void whole() {
        SuitStates.clear();
        acup.gunfeel.shock.ShockServer.clear();
        HurtDoorBase.forgetLedgers();
        target.removeAllEffects();
        target.clearFire();
        target.invulnerableTime = 0;
        target.setHealth(1000F);
        for (EquipmentSlot slot : HurtTableCheck.WORN) HurtTableCheck.full(target.getItemBySlot(slot));
        LOSSES.clear();
    }

    private static double lost() {
        return 1000 - target.getHealth();
    }

    private static @Nullable TurretBaseNTBlockEntity turret(BlockPos near) {
        for (BlockPos p : BlockPos.betweenClosed(near.offset(-2, 0, -2), near.offset(2, 0, 2)))
            if (level.getBlockEntity(p) instanceof TurretBaseNTBlockEntity turret) return turret;
        return null;
    }

    /** put down by hand from {@code stack}, {@code z} blocks from the target */
    private static TurretBaseNTBlockEntity place(ItemStack stack, int x, int z) {
        by.snapTo(O.getX() + x + 0.5, O.getY(), O.getZ() + z - 3.5, 0F, 0F);
        by.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos under = O.offset(x, -1, z);
        stack.useOn(new UseOnContext(level, by, InteractionHand.MAIN_HAND, stack, new BlockHitResult(Vec3.atCenterOf(under).add(0, 0.5, 0), Direction.UP, under, false)));
        by.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var turret = turret(O.offset(x, 0, z));
        if (turret == null) throw new IllegalStateException(stack + " is not placed");
        return turret;
    }

    private static TurretBaseNTBlockEntity place(Block block, int x, int z) {
        return place(new ItemStack(block), x, z);
    }

    /** it has its first round (a Maxwell no upgrades) and shoots at {@code at} */
    private static void fires(TurretBaseNTBlockEntity turret, LivingEntity at) {
        if (!TurretNames.plain(TurretHits.name(turret)).equals("maxwell") && !turret.getAmmoTypesForDisplay().isEmpty())
            for (int slot = 1; slot <= 8; slot++) turret.setItem(slot, turret.getAmmoTypesForDisplay().getFirst().copyWithCount(16));
        seen = at;
        FIRING.add(turret);
    }

    private static double wear(BlockEntity turret) {
        return TurretWear.of(turret).lost();
    }

    private static String told() {
        var out = new LinkedHashMap<String, Float>();
        for (var l : LOSSES) out.merge((l.what() == null ? "nameless" : l.what().name() + "." + l.what().ammo()) + " " + l.by() + (l.capped() ? "" : " uncapped"), l.health(), Float::sum);
        return out.toString();
    }

    // ---------------------------------------------------------------- what they do to a player

    private static final Map<String, Block> TURRETS = new LinkedHashMap<>();

    /** each by its own name, no hit over its line in the table */
    private static void shoots(String name, Block block) {
        // out of its own shell's blast, that takes of a Jeremy as of any other turret
        int away = name.equals("jeremy") ? 24 : 12;
        TurretBaseNTBlockEntity[] t = {null};
        step(() -> {
            clear();
            fires(t[0] = place(block, 0, away), target);
        });
        rest(200);
        step(() -> {
            String plain = TurretNames.plain(name);
            var hit = HurtNumbers.get().turret(plain, LOSSES.isEmpty() || LOSSES.getFirst().what() == null ? "-" : LOSSES.getFirst().what().ammo(), null);
            check(name + " hurts by its own name", !LOSSES.isEmpty() && LOSSES.stream().allMatch(l -> l.what() != null && l.what().name().equals(plain) && l.by() == By.TURRET && l.capped()), told());
            double most = LOSSES.stream().mapToDouble(HurtDoorBase.Loss::health).max().orElse(0);
            // NTM rolls these by themselves: 2 or 3 of a Howard's 2.5, a Tauon's up to a third more, 7/6 of it the line's
            double roll = plain.equals("howard") ? 3 / 2.5 : plain.equals("tauon") ? 8 / 7.0 : 1;
            double line = Math.min(17, roll * (hit.hit() == null ? 0 : hit.hit().hp()) + roll * (hit.blast() == null ? 0 : hit.blast().hp()));
            check(name + ": no hit over its line", most > 0 && most <= line * 1.01 + 0.01, String.format(Locale.ROOT, "%.3f of %.3f", most, line));
            check(name + " does not hurt itself", wear(t[0]) == 0, wear(t[0]));
        });
    }

    /** the fight the table was counted with: a Chekhov's Gun on one who stands in {@code kit} */
    private static void fight(HurtTableCheck.Kit kit, double seconds) {
        step(() -> {
            clear();
            fires(place(ModBlocks.TURRET_CHEKHOV.get(), 0, 12), target);
            SuitCheck.wear(target, kit, true);
        });
        // it turns and spins up
        rest(80);
        step(TurretCheck::whole);
        rest(200);
        step(() -> near("a Chekhov kills in " + kit.name() + ", seconds", seconds, 20 / (lost() / 10), seconds * 0.12));
    }

    private static void together() {
        List<Block> four = List.of(ModBlocks.TURRET_CHEKHOV.get(), ModBlocks.TURRET_JEREMY.get(), ModBlocks.TURRET_FRITZ.get(), ModBlocks.TURRET_HOWARD.get());
        step(() -> {
            clear();
            for (int i = 0; i < 4; i++) fires(place(four.get(i), i * 5 - 8, 18), target);
        });
        rest(80);
        step(TurretCheck::whole);
        rest(200);
        step(() -> check("four turrets take 17 HP a second at the most", lost() <= 17 * 11 && lost() > 17 * 5, lost() + " in 10 s, " + told()));
    }

    // the same loss, tick by tick, that NTM's own turret brings
    private static void mobs(String name, Block block) {
        float[] usual = {0, 0};
        for (int mode = 0; mode < 2; mode++) {
            int m = mode;
            step(() -> {
                clear();
                HurtTableCheck.keys(m == 0 ? NTM : DOOR);
                mob = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                mob.setNoAi(true);
                mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
                mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
                mob.setHealth(1000F);
                mob.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 2.5, 0F, 0F);
                level.addFreshEntity(mob);
                fires(place(block, 0, 14), mob);
            });
            rest(150);
            step(() -> {
                var count = new java.util.HashMap<Float, Integer>();
                for (float f : TICKS) if (f > 0) count.merge(Math.round(f * 1000) / 1000F, 1, Integer::sum);
                usual[m] = count.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(0F);
            });
        }
        step(() -> check(name + " hurts a mob as at ntm", usual[0] > 0 && Math.abs(usual[0] - usual[1]) < 0.002, usual[0] + " and " + usual[1]));
    }

    // ---------------------------------------------------------------- what they stand

    /** a bullet of a turret's making, from beside straight at the point; its damage */
    private static float bullet(Vec3 to, BulletConfig round, float damage) {
        Vec3 from = to.add(-5, 0, 0);
        var shot = new BulletBaseMK4Entity(level, round, damage, 0F, (float) -Math.atan2(to.x - from.x, to.z - from.z), 0F);
        shot.snapTo(from.x, from.y, from.z, shot.getYRot(), shot.getXRot());
        level.addFreshEntity(shot);
        return shot.damage;
    }

    private static Vec3 gun(BlockEntity turret) {
        TurretBody body = TurretHulls.body(level, turret);
        return new Vec3((body.x0() + body.x1()) / 2, (body.y0() + body.y1()) / 2, (body.z0() + body.z1()) / 2);
    }

    /** the gun over the plate takes as many bullets as the table says, the last one breaks it */
    private static void stands(String name, Block block) {
        TurretBaseNTBlockEntity[] t = {null};
        int[] hits = {0};
        double[] each = {0};
        BlockPos[] at = {null};
        step(() -> {
            clear();
            t[0] = place(block, 0, 10);
            at[0] = t[0].getBlockPos();
            t[0].setItem(1, new ItemStack(Items.DIAMOND, 3));
        });
        rest(3);
        step(() -> {
            each[0] = TurretHealth.taken(TurretHealth.How.SHOT, bullet(gun(t[0]), XFactory50.bmg50_sp, 20F));
            hits[0] = (int) Math.ceil(TurretHits.whole(t[0]) / each[0]);
        });
        rest(6);
        step(() -> {
            near(name + ": a bullet at its gun", each[0], wear(t[0]), 1e-3);
            for (int i = 0; i < hits[0] - 2; i++) bullet(gun(t[0]), XFactory50.bmg50_sp, 20F);
        });
        rest(6);
        step(() -> {
            check(name + " stands " + (hits[0] - 1) + " hits", !t[0].isRemoved() && Math.abs(wear(t[0]) - each[0] * (hits[0] - 1)) < 1e-2, wear(t[0]) + " of " + TurretHits.whole(t[0]));
            if (!t[0].isRemoved()) bullet(gun(t[0]), XFactory50.bmg50_sp, 20F);
        });
        rest(6);
        step(() -> {
            var drops = items();
            check(name + " breaks at the next, cells and all", t[0].isRemoved() && turret(at[0]) == null && level.getBlockState(at[0]).isAir(), level.getBlockState(at[0]));
            check(name + ": what was in it falls out, itself it does not", drops.stream().anyMatch(s -> s.is(Items.DIAMOND) && s.getCount() == 3)
                    && drops.stream().noneMatch(s -> s.is(block.asItem())), drops);
        });
    }

    private static List<ItemStack> items() {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(O).inflate(40)).stream().map(ItemEntity::getItem).toList();
    }

    /** a shot of a person's gun takes {@code want} of a Chekhov's Gun */
    private static void taken(String name, HurtTableCheck.Gun gun, double want) {
        TurretBaseNTBlockEntity[] t = {null};
        step(() -> {
            clear();
            t[0] = place(ModBlocks.TURRET_CHEKHOV.get(), 0, 10);
        });
        rest(3);
        step(() -> {
            Vec3 at = gun(t[0]);
            by.snapTo(at.x, O.getY(), at.z - 6, 0F, (float) Math.toDegrees(Math.atan2(O.getY() + by.getEyeHeight() - at.y, 6)));
            by.setYHeadRot(0F);
            by.setYBodyRot(0F);
            HurtTableCheck.shoot(gun);
        });
        rest(30);
        step(() -> near(name + " at a Chekhov", want, t[0].isRemoved() ? -1 : wear(t[0]), want * 0.03 + 0.02));
    }

    private static void blasts() {
        TurretBaseNTBlockEntity[] t = {null};
        for (boolean wall : new boolean[]{false, true}) {
            step(() -> {
                clear();
                t[0] = place(ModBlocks.TURRET_CHEKHOV.get(), 0, 10);
            });
            rest(3);
            step(() -> {
                Vec3 at = gun(t[0]).add(-4, 0, 0);
                if (wall) BlockPos.betweenClosed(BlockPos.containing(at.x + 1.5, O.getY(), at.z - 6), BlockPos.containing(at.x + 1.5, O.getY() + 4, at.z + 6))
                        .forEach(p -> level.setBlockAndUpdate(p, Blocks.OBSIDIAN.defaultBlockState()));
                level.explode(null, at.x, at.y, at.z, 3F, Level.ExplosionInteraction.NONE);
                // its plate is nearer than its gun: a block to each side of its middle, and lower
                double want = TurretBody.plainBlast(Math.hypot(3, at.y - TurretHulls.body(level, t[0]).y0()), 6);
                check(wall ? "a wall shields from a blast" : "the game's blast beside it", wall ? wear(t[0]) == 0
                        : Math.abs(wear(t[0]) - want) < 0.05, wear(t[0]) + " of " + want);
            });
        }
    }

    /** without power it is hurt as well, and what it has lost is saved with it, dug up with it and put down with it */
    private static void kept(boolean cell) {
        TurretBaseNTBlockEntity[] t = {null};
        ItemStack[] dug = {ItemStack.EMPTY};
        double[] lost = {0};
        String name = cell ? "dug by its plate's cell" : "dug up";
        step(() -> {
            clear();
            t[0] = place(ModBlocks.TURRET_CHEKHOV.get(), 0, 10);
        });
        rest(3);
        step(() -> {
            t[0].setPower(0);
            bullet(gun(t[0]), XFactory50.bmg50_sp, 40F);
        });
        rest(6);
        step(() -> {
            lost[0] = wear(t[0]);
            check("a turret without power is hurt", lost[0] > 0 && !t[0].isRemoved(), lost[0]);
            var saved = t[0].saveWithFullMetadata(level.registryAccess());
            var read = BlockEntity.loadStatic(t[0].getBlockPos(), t[0].getBlockState(), saved, level.registryAccess());
            near("read from the world again", lost[0], read == null ? -1 : wear(read), 1e-9);
            by.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
            BlockPos at = t[0].getBlockPos();
            if (cell) for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos c = t[0].getBlockPos().relative(d);
                if (t[0].getBlockPos().equals(Cells.core(level, c, level.getBlockState(c)))) at = c;
            }
            check(name + ": there is such a block", cell != at.equals(t[0].getBlockPos()), at);
            by.gameMode.destroyBlock(at);
        });
        rest(3);
        step(() -> {
            Block block = ModBlocks.TURRET_CHEKHOV.get();
            dug[0] = items().stream().filter(s -> s.is(block.asItem())).findFirst().orElse(ItemStack.EMPTY).copy();
            check(name + ": it is one item that remembers", dug[0].getCount() == 1 && dug[0].has(TurretWear.ITEM.get()) && dug[0].get(TurretWear.ITEM.get()).lost() == lost[0],
                    items() + " " + dug[0].get(TurretWear.ITEM.get()));
            clear();
            if (!dug[0].isEmpty()) near(name + ": put down as it was", lost[0], wear(place(dug[0], 0, 10)), 1e-9);
        });
    }

    // ---------------------------------------------------------------- mending

    private static void torch(BlockEntity turret) {
        BlockPos at = turret.getBlockPos();
        by.snapTo(at.getX() + 0.5, at.getY(), at.getZ() - 2, 0F, 0F);
        by.gameMode.useItemOn(by, level, by.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false));
    }

    private static ItemStack plates(int count) {
        return TurretMending.cost().getFirst().extractForCyclingDisplay(0, 20).copyWithCount(count);
    }

    private static int platesLeft() {
        return by.getInventory().countItem(plates(1).getItem());
    }

    private static void mends(String name, Block block, boolean can) {
        TurretBaseNTBlockEntity[] t = {null};
        double[] lost = {0};
        step(() -> {
            clear();
            t[0] = place(block, 0, 10);
        });
        rest(3);
        step(() -> bullet(gun(t[0]), XFactory50.bmg50_sp, 40F));
        rest(6);
        step(() -> {
            lost[0] = wear(t[0]);
            by.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.BLOWTORCH.get()));
            by.getInventory().setItem(20, plates(6));
            torch(t[0]);
            check(name + ": not mended right after a hit", lost[0] > 0 && wear(t[0]) == lost[0] && platesLeft() == 6, wear(t[0]) + " of " + lost[0] + ", plates " + platesLeft());
            if (can) check(name + ": its window stays shut", by.containerMenu == by.inventoryMenu, by.containerMenu);
        });
        rest(180);
        step(() -> {
            torch(t[0]);
            check(name + ": nor before ten seconds", wear(t[0]) == lost[0] && platesLeft() == 6, wear(t[0]));
        });
        rest(20);
        step(() -> {
            torch(t[0]);
            if (can) near(name + ": a quarter is mended", Math.max(0, lost[0] - TurretHits.whole(t[0]) / 4), wear(t[0]), 1e-6);
            else check(name + " is not mended", wear(t[0]) == lost[0], wear(t[0]));
            check(name + ": the plates", platesLeft() == (can ? 2 : 6), platesLeft());
            if (!can) return;
            bullet(gun(t[0]), XFactory50.bmg50_sp, 40F);
        });
        if (!can) return;
        rest(210);
        step(() -> {
            lost[0] = wear(t[0]);
            torch(t[0]);
            check(name + ": two plates are too few", lost[0] > 0 && wear(t[0]) == lost[0] && platesLeft() == 2, wear(t[0]) + ", plates " + platesLeft());
        });
    }

    // ---------------------------------------------------------------- the switch at ntm

    private static void ntm() {
        TurretBaseNTBlockEntity[] t = {null};
        step(() -> {
            clear();
            HurtTableCheck.keys(NTM);
            t[0] = place(ModBlocks.TURRET_SENTRY.get(), 0, 10);
        });
        rest(3);
        step(() -> {
            Vec3 at = Vec3.atCenterOf(t[0].getBlockPos());
            for (int i = 0; i < 60; i++) {
                bullet(at, XFactory50.bmg50_sp, 20F);
                bullet(at.add(0, 0.9, 0), XFactory50.bmg50_sp, 20F);
            }
            level.explode(null, at.x - 3, at.y, at.z, 3F, Level.ExplosionInteraction.NONE);
        });
        rest(6);
        step(() -> {
            check("at ntm a turret has no health", !t[0].isRemoved() && wear(t[0]) == 0 && TurretHits.health(t[0]) == null, wear(t[0]));
            check("at ntm nothing is over the block", TurretHulls.first(level, Vec3.atCenterOf(t[0].getBlockPos()).add(-5, 0.9, 0), Vec3.atCenterOf(t[0].getBlockPos()).add(5, 0.9, 0)) == null, "");
            HurtTableCheck.keys(DOOR);
        });
    }

    // ---------------------------------------------------------------- the siege turrets

    private static void shell(ArtilleryShellType type, boolean opens) {
        var shell = new ArtilleryShellEntity(ModEntities.ARTILLERY_SHELL.get(), level).setType(type.ordinal());
        shell.snapTo(target.getX(), target.getY() + 6, target.getZ(), 0F, 0F);
        shell.setDeltaMovement(0, -2, 0);
        shell.setTarget(target.getX(), target.getY(), target.getZ());
        shell.setWhistle(opens);
        level.addFreshEntity(shell);
    }

    private static void rocket(HIMARSRocketType type) {
        var rocket = new ArtilleryRocketEntity(ModEntities.HIMARS.get(), level).setType(type.ordinal());
        rocket.snapTo(target.getX(), target.getY() + 5, target.getZ(), 0F, 0F);
        rocket.setDeltaMovement(0, -4, 0);
        rocket.setTarget(target.getX(), target.getY(), target.getZ());
        level.addFreshEntity(rocket);
    }

    /** it lands on the target: all its blast takes is {@code turret}'s with {@code ammo}, as much as the cap lets through; null: nothing is a siege turret's */
    private static void lands(String name, String turret, @Nullable String ammo, Runnable falls) {
        step(() -> {
            clear();
            falls.run();
        });
        rest(12);
        step(() -> {
            boolean named = LOSSES.stream().anyMatch(l -> l.what() != null && l.what().name().equals(turret));
            if (ammo == null) {
                check(name + " is not the turret's", !named, told());
                return;
            }
            // the acid of the chlorine's cloud is nobody's, as every gas; its shell's blast is the turret's
            if (name.endsWith("chlorine")) LOSSES.removeIf(l -> l.what() != null && l.what().name().equals("hbm:acid"));
            check(name + " is " + turret + "." + ammo, !LOSSES.isEmpty() && LOSSES.stream().allMatch(l -> l.what() != null && l.what().name().equals(turret)
                    && l.what().ammo().equals(ammo) && l.by() == By.TURRET && l.capped()), told());
            near(name + ": HP", Math.min(17, HurtNumbers.get().turret(turret, ammo, null).blast().hp()), LOSSES.stream().mapToDouble(HurtDoorBase.Loss::health).sum(), 0.35);
        });
        rest(10);
    }

    // ---------------------------------------------------------------- the plan

    private static HurtTableCheck.Kit fau() {
        return new HurtTableCheck.Kit("fau", ModItems.FAU_HELMET::get, ModItems.FAU_PLATE::get, ModItems.FAU_LEGS::get, ModItems.FAU_BOOTS::get, 0F, 0F, false);
    }

    private static void plan() {
        TURRETS.put("sentry", ModBlocks.TURRET_SENTRY.get());
        TURRETS.put("friendly", ModBlocks.TURRET_FRIENDLY.get());
        TURRETS.put("chekhov", ModBlocks.TURRET_CHEKHOV.get());
        TURRETS.put("jeremy", ModBlocks.TURRET_JEREMY.get());
        TURRETS.put("richard", ModBlocks.TURRET_RICHARD.get());
        TURRETS.put("fritz", ModBlocks.TURRET_FRITZ.get());
        TURRETS.put("howard", ModBlocks.TURRET_HOWARD.get());
        TURRETS.put("tauon", ModBlocks.TURRET_TAUON.get());
        TURRETS.put("maxwell", ModBlocks.TURRET_MAXWELL.get());
        TURRETS.put("sentry_damaged", ModBlocks.TURRET_SENTRY_DAMAGED.get());
        TURRETS.put("howard_damaged", ModBlocks.TURRET_HOWARD_DAMAGED.get());
        rest(20);
        TURRETS.forEach(TurretCheck::shoots);
        fight(HurtTableCheck.kit("t51"), 9.2);
        fight(fau(), 485.2);
        together();
        for (String name : List.of("sentry", "friendly", "chekhov", "maxwell")) mobs(name, TURRETS.get(name));

        TURRETS.forEach(TurretCheck::stands);
        taken("an AMAT's AP", new HurtTableCheck.Gun("", ModItems.GUN_AMAT::get, () -> XFactory50.bmg50_ap), 28.4);
        taken("an Uzi's SP", new HurtTableCheck.Gun("", ModItems.GUN_UZI::get, () -> XFactory9mm.p9_sp), 0.8);
        taken("a Tau Cannon", new HurtTableCheck.Gun("", ModItems.GUN_TAU::get, () -> XFactoryAccelerator.tau_uranium), 18.4);
        taken("a Congo Lake's HE", new HurtTableCheck.Gun("", ModItems.GUN_CONGOLAKE::get, () -> XFactory40mm.g40_he), 20);
        // 10 of the blast and the jet's 30
        taken("a Congo Lake's HEAT", new HurtTableCheck.Gun("", ModItems.GUN_CONGOLAKE::get, () -> XFactory40mm.g40_heat), 32.4);
        taken("a Panzerschreck's HEAT", new HurtTableCheck.Gun("", ModItems.GUN_PANZERSCHRECK::get, () -> XFactoryRocket.rocket_rpzb[1]), 40.9);
        blasts();
        kept(false);
        kept(true);
        mends("a Chekhov", ModBlocks.TURRET_CHEKHOV.get(), true);
        mends("a Sentry", ModBlocks.TURRET_SENTRY.get(), true);
        mends("a damaged Howard", ModBlocks.TURRET_HOWARD_DAMAGED.get(), false);
        ntm();

        for (ArtilleryShellType type : ArtilleryShellType.VALUES) {
            if (type == ArtilleryShellType.NUKE) continue;
            String ammo = type == ArtilleryShellType.CARGO ? null : type.name.substring("ammo_".length()).replace("_multi", "");
            lands(type.name, "arty", ammo, () -> shell(type, false));
            if (type.name.endsWith("_multi")) lands(type.name + " opened", "arty", ammo, () -> shell(type, true));
        }
        for (HIMARSRocketType type : HIMARSRocketType.VALUES) lands("himars_" + type.name, "himars", "himars_" + type.name, () -> rocket(type));
        // the last: nothing of the stand is left after it. Its wave hurts for it, a person once
        lands("ammo_arty_nuke", "arty", "arty_nuke", () -> shell(ArtilleryShellType.NUKE, false));
    }
}
