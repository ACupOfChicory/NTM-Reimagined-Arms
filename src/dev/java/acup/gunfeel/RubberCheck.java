package acup.gunfeel;

import java.util.ArrayDeque;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BiConsumer;

import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.mojang.authlib.GameProfile;

import acup.gunfeel.ai.AiAdapter;
import acup.gunfeel.ai.AiLeanBase;
import acup.gunfeel.ai.Stance;
import acup.gunfeel.ammo.RubberRule;
import acup.gunfeel.ammo.RubberServer;
import acup.gunfeel.ammo.RubberSlug;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * The rubber slug on a dedicated server (the last part of TurretBlastCheck's run, both versions), on the ground of its
 * flat world: how far it pushes, whom it dazes, frightens off and throws down and for how long, that the frightened
 * forget, what becomes of a gun in hand, and that a quick gun holds no one on the ground.
 */
final class RubberCheck {
    /** a player whom the level ticks as its own: its pose, and the mod's own tick of it */
    static class Dummy extends FakePlayer {
        Dummy(ServerLevel level, String name) {
            super(level, new GameProfile(UUID.randomUUID(), name));
            // NeoForge's own takes no harm
            setInvulnerable(false);
            //? if <26 {
            /*// and a player is safe for three seconds after it joins, counted by the tick this one has not
            try {
                var safe = net.minecraft.server.level.ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
                safe.setAccessible(true);
                safe.setInt(this, 0);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
            *///?}
        }

        @Override
        public void tick() {
            invulnerableTime = 0;
            updatePlayerPose();
            NeoForge.EVENT_BUS.post(new PlayerTickEvent.Post(this));
        }

        @Override
        public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {
            return true;
        }

        //? if <26 {
        /*@Override
        public boolean isInvulnerableTo(net.minecraft.world.damagesource.DamageSource source) {
            return false;
        }
        *///?}
    }

    /** {@code run} once, then {@code each} every tick with the ticks since, for so many */
    private record Step(Runnable run, int ticks, java.util.function.IntConsumer each) {
    }

    private static final ArrayDeque<Step> STEPS = new ArrayDeque<>();
    private static ServerLevel level;
    private static BiConsumer<Boolean, String> judge;
    private static Dummy shooter;
    private static Step now;
    private static int since;
    private static boolean begun;

    private RubberCheck() {
    }

    /** a tick of it; true: all is done */
    static boolean step(ServerLevel where, BiConsumer<Boolean, String> to) {
        if (!begun) {
            begun = true;
            level = where;
            judge = to;
            for (int x = -7; x <= 7; x++) for (int z = -7; z <= 7; z++) level.setChunkForced(x, z, true);
            // no sun on the undead
            command("time set midnight");
            // nor anyone to walk into a shot's way: 26.2 spawns them whatever server.properties says
            //? if >=26 {
            command("gamerule spawn_mobs false");
            //?} else {
            /*command("gamerule doMobSpawning false");
            *///?}
            var strays = new java.util.ArrayList<Mob>();
            for (var e : level.getAllEntities()) if (e instanceof Mob m) strays.add(m);
            strays.forEach(Mob::discard);
            plan();
        }
        if (now == null) {
            now = STEPS.poll();
            if (now == null) return true;
            since = 0;
            now.run.run();
            return false;
        }
        now.each.accept(++since);
        trace();
        if (since >= now.ticks) now = null;
        return false;
    }

    private static void command(String line) {
        level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), line);
    }

    private static void then(Runnable run, int ticks, java.util.function.IntConsumer each) {
        STEPS.add(new Step(run, ticks, each));
    }

    private static void check(boolean ok, String what) {
        judge.accept(ok, "rubber: " + what);
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    // ------------------------------------------------------------------ who

    private static Vec3 ground(double x, double z) {
        return new Vec3(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z)), z);
    }

    private static Dummy player(String name, double x, double z) {
        Dummy p = new Dummy(level, name);
        p.setGameMode(GameType.SURVIVAL);
        TurretBlastCheck.move(p, ground(x, z), 0, 0);
        level.addNewPlayer(p);
        p.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        p.setHealth(1000);
        p.setOnGround(true);
        //? if >=26 {
        p.connection.markClientLoaded();
        //?}
        return p;
    }

    private static Mob mob(String id, double x, double z, double health) {
        Identifier of = Identifier.parse(id);
        //? if >=26 {
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(of);
        Mob m = (Mob) type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        //?} else {
        /*EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(of);
        Mob m = (Mob) type.create(level);
        *///?}
        TurretBlastCheck.move(m, ground(x, z), 0, 0);
        m.setPersistenceRequired();
        if (health > 0) m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        level.addFreshEntity(m);
        m.setHealth(m.getMaxHealth());
        return m;
    }

    private static ItemStack gun() {
        Identifier id = Identifier.fromNamespaceAndPath("hbm", "gun_spas12");
        //? if >=26 {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(id));
        //?} else {
        /*return new ItemStack(BuiltInRegistries.ITEM.get(id));
        *///?}
    }

    /** the shooter {@code away} south of it, a slug from its eyes at {@code height} of the target over its feet */
    /** the SPAS-12's damage */
    private static final float GUN = 32F;

    private static void shoot(LivingEntity at, double away, double height) {
        // at a leg, not between the two
        Vec3 from = ground(at.getX() + (height < 0.5 ? 0.12 : 0), at.getZ() + away);
        TurretBlastCheck.move(shooter, from, 180, 0);
        Vec3 eye = shooter.getEyePosition();
        double down = eye.y - (at.getY() + height);
        float pitch = (float) Math.toDegrees(Math.atan2(down, away));
        var b = TurretBlastCheck.bullet(null, RubberSlug.config(), eye, 180F, pitch);
        b.damage = GUN * RubberSlug.config().damageMult;
        b.setThrower(shooter);
        level.addFreshEntity(b);
        shot = b;
        shotAt = at;
        had = at.getHealth();
        path.setLength(0);
    }

    private static com.hbm.entity.projectile.BulletBaseMK4Entity shot;
    private static LivingEntity shotAt;
    private static float had;
    private static final StringBuilder path = new StringBuilder();

    /** the last shot's way and what it did, to the log once it is gone */
    private static void trace() {
        if (shot == null) return;
        path.append(String.format(Locale.ROOT, " (%.2f %.2f %.2f)", shot.getX(), shot.getY(), shot.getZ()));
        if (!shot.isRemoved() && shot.tickCount < 40) return;
        DebugLog.LOGGER.info("[rubber] shot at {} standing at {}: it lost {}, part {}, the way{}, by its end {}", shotAt.getType(), shotAt.position(), had - shotAt.getHealth(),
                HeadDamage.last(shot, shotAt, shot.position()), path,
                level.getEntitiesOfClass(LivingEntity.class, shot.getBoundingBox().inflate(1.5), e -> e != shooter).stream()
                        .map(e -> e.getType() + "#" + e.getId()).toList());
        shot = null;
    }

    private static boolean slowed(LivingEntity e) {
        return e.getAttribute(Attributes.MOVEMENT_SPEED).getModifier(RubberServer.SLOW_ID) != null;
    }

    private static boolean lies(LivingEntity e) {
        return Prone.lying(e) && Math.abs(e.getBbHeight() - Stance.PRONE_HEIGHT) < 1e-3;
    }

    // ------------------------------------------------------------------ what

    private static void plan() {
        then(() -> { }, 100, t -> { });
        then(() -> shooter = player("rubberShooter", 0.5, 60.5), 5, t -> { });
        push(5, 4, 6);
        push(25, 1.8, 3.2);
        floor();
        attacker();
        undead("zombie", 40.5);
        undead("zombified_piglin", -40.5);
        boss();
        aPlayer();
        quick();
        for (boolean known : new boolean[] {false, true}) bot(known);
    }

    private static void push(double away, double least, double most) {
        Mob[] villager = new Mob[1];
        Vec3[] at = new Vec3[2];
        then(() -> villager[0] = mob("minecraft:villager", 0.5, 40.5, 1000), 20, t -> { });
        int[] hit = {-1};
        then(() -> {
            at[0] = villager[0].position();
            shoot(villager[0], away, 0.8);
        }, 45, t -> {
            Mob c = villager[0];
            if (hit[0] < 0 && c.getHealth() < c.getMaxHealth()) {
                hit[0] = t;
                check(Math.abs(c.getMaxHealth() - c.getHealth() - GUN * RubberRule.OF_GUN) < 0.01, "a villager loses " + f(c.getMaxHealth() - c.getHealth()));
                check(RubberServer.dazed(c), "a villager is dazed");
            }
            if (hit[0] < 0) return;
            if (t == hit[0] + 18) at[1] = c.position();
            if (t == hit[0] + RubberRule.DAZE_TICKS - 2) {
                double d = at[0].z - c.getZ();
                check(d >= least && d <= most, "from " + f(away) + " blocks a villager is pushed " + f(d) + ", " + f(least) + " to " + f(most));
                check(c.position().distanceTo(at[1]) < 0.05, "and stands where it came to, no step in the daze");
            }
            if (t == hit[0] + RubberRule.DAZE_TICKS + 1) check(!RubberServer.dazed(c), "its daze is over in a second and a half");
        });
        then(() -> {
            check(hit[0] >= 0, "the slug from " + f(away) + " met the villager");
            villager[0].discard();
        }, 2, t -> { });
    }

    private static void floor() {
        Mob[] it = new Mob[1];
        then(() -> it[0] = mob("minecraft:villager", 0.5, 40.5, 18), 20, t -> { });
        for (int i = 0; i < 2; i++) {
            String when = i == 0 ? "the first" : "the second";
            then(() -> shoot(it[0], 5, 0.8), 45, t -> {
                if (t == 45) check(Math.abs(it[0].getHealth() - RubberRule.FLOOR) < 0.01, when + " slug leaves " + f(it[0].getHealth()) + " of 18");
            });
        }
        then(() -> it[0].discard(), 2, t -> { });
    }

    // a vindicator at arm's length of a player: no blow in its daze, and one after it
    private static void attacker() {
        Mob[] it = new Mob[1];
        Dummy[] prey = new Dummy[1];
        int[] hit = {-1, -1};
        String[] by = {""};
        float[] had = new float[1];
        then(() -> {
            it[0] = mob("minecraft:vindicator", 0.5, 40.5, 1000);
            it[0].getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            it[0].setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.IRON_AXE));
            prey[0] = player("rubberPrey", 0.5, 39.1);
            it[0].setTarget(prey[0]);
        }, 60, t -> {
            if (t == 60) check(prey[0].getHealth() < 1000, "a vindicator strikes a player it stands by");
        });
        then(() -> shoot(it[0], 5, 1.0), 90, t -> {
            // it would go for the shooter now
            it[0].setLastHurtByMob(null);
            it[0].setTarget(prey[0]);
            if (hit[0] < 0 && RubberServer.dazed(it[0])) {
                hit[0] = t;
                had[0] = prey[0].getHealth();
            }
            if (hit[0] >= 0 && hit[1] < 0 && prey[0].getHealth() < had[0]) {
                hit[1] = t;
                by[0] = prey[0].getLastDamageSource() + " " + (had[0] - prey[0].getHealth());
            }
        });
        then(() -> {
            check(hit[0] >= 0 && hit[1] - hit[0] >= RubberRule.DAZE_TICKS - 1, "dazed it strikes no more for " + (hit[1] - hit[0]) + " ticks, then does: " + by[0]);
            it[0].discard();
            prey[0].discard();
        }, 2, t -> { });
    }

    private static void undead(String id, double x) {
        Mob[] it = new Mob[1];
        int[] hit = {-1, 0, 0};
        double[] far = {Double.MAX_VALUE, 0};
        then(() -> {
            it[0] = mob("minecraft:" + id, x, 40.5, 1000);
            TurretBlastCheck.move(shooter, ground(x, 48.5), 180, 0);
        }, 20, t -> { });
        then(() -> {
            it[0].setTarget(shooter);
            it[0].setLastHurtByMob(shooter);
            shoot(it[0], 6, 1.0);
        }, RubberRule.FEAR_TICKS + 20, t -> {
            Mob m = it[0];
            boolean afraid = RubberServer.afraid(m);
            if (hit[0] < 0 && afraid) hit[0] = t;
            if (hit[0] < 0) return;
            int gone = t - hit[0];
            double d = m.distanceTo(shooter);
            if (afraid) {
                hit[1]++;
                if (m.getTarget() != null) hit[2]++;
                if (gone > 100) far[0] = Math.min(far[0], d);
                far[1] = Math.max(far[1], d);
            }
            // the shooter goes after it: it is to run from where they are now
            if (gone == 300) TurretBlastCheck.move(shooter, m.position().add(0, 0, -6), 0, 0);
            if (gone == 299) check(d > 15, id + ": in 15 seconds " + f(d) + " blocks off");
            if (gone == 400) check(d > 9, id + ": the shooter having got ahead of it to 6 blocks, it is " + f(d) + " off");
            if (gone == 500) TurretBlastCheck.move(shooter, ground(0.5, 100.5), 0, 0);
            if (gone == RubberRule.FEAR_TICKS + 1) {
                check(!afraid && Math.abs(hit[1] - RubberRule.FEAR_TICKS) <= 1, id + ": the fear lasted " + hit[1] + " ticks");
                check(hit[2] == 0, id + ": had a target for " + hit[2] + " ticks of them");
                check(m.getTarget() == null && m.getLastHurtByMob() == null && !(m instanceof NeutralMob n && n.isAngry()), id + ": then has forgotten whom it was after");
            }
        });
        // no peace for good: seen anew
        then(() -> {
            check(hit[0] >= 0, id + ": took fright");
            TurretBlastCheck.move(shooter, it[0].position().add(4, 0, 0), 90, 0);
        }, 160, t -> {
            if (t < 160) return;
            boolean after = it[0].getTarget() == shooter;
            check(after == id.equals("zombie"), id + ": the shooter come back to it, " + (after ? "it is after them again" : "it lets them be"));
        });
        then(() -> it[0].discard(), 2, t -> { });
    }

    private static void boss() {
        Mob[] it = new Mob[1];
        then(() -> {
            it[0] = mob("minecraft:wither", 0.5, 40.5, 300);
            it[0].setNoAi(true);
        }, 10, t -> { });
        then(() -> shoot(it[0], 8, 1.5), 30, t -> {
            if (t < 30) return;
            check(it[0].getHealth() < it[0].getMaxHealth(), "the wither is hit, " + f(it[0].getMaxHealth() - it[0].getHealth()));
            check(!RubberServer.afraid(it[0]) && !RubberServer.dazed(it[0]), "a boss neither fears nor is dazed");
        });
        then(() -> it[0].discard(), 2, t -> { });
    }

    /** the ticks it lay in, one string: l lying, . up */
    private static void watch(StringBuilder to, LivingEntity e) {
        to.append(lies(e) ? 'l' : Prone.lying(e) || e.getBbHeight() < 1 ? '?' : '.');
    }

    private static int count(StringBuilder s, char c) {
        return (int) s.chars().filter(x -> x == c).count();
    }

    private static void aPlayer() {
        Dummy[] it = new Dummy[1];
        int[] rounds = new int[1];
        StringBuilder body = new StringBuilder(), leg = new StringBuilder(), again = new StringBuilder(), late = new StringBuilder();
        then(() -> {
            it[0] = player("rubberTarget", 0.5, 40.5);
            ItemStack gun = gun();
            it[0].setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, gun);
            var g = (GunBaseNTItem) gun.getItem();
            GunBaseNTItem.setIsAiming(gun, true);
            GunBaseNTItem.setState(gun, 0, GunBaseNTItem.GunState.RELOADING);
            GunBaseNTItem.setTimer(gun, 0, 1000);
            rounds[0] = NtmApi.receivers(g.getConfig(gun, 0), gun)[0].getMagazine(gun).getAmount(gun, it[0].getInventory());
        }, 5, t -> { });
        then(() -> shoot(it[0], 6, 1.1), 60, t -> {
            Dummy p = it[0];
            watch(body, p);
            if (t == 20) {
                ItemStack gun = p.getMainHandItem();
                var g = (GunBaseNTItem) gun.getItem();
                check(slowed(p), "a player is slowed");
                check(!GunBaseNTItem.getIsAiming(gun), "its aim is broken off");
                check(GunBaseNTItem.getState(gun, 0) != GunBaseNTItem.GunState.RELOADING, "its reload is broken off: " + GunBaseNTItem.getState(gun, 0));
                int left = NtmApi.receivers(g.getConfig(gun, 0), gun)[0].getMagazine(gun).getAmount(gun, p.getInventory());
                check(left == rounds[0], "the rounds in it as before, " + left);
            }
            if (t == 60) {
                check(!slowed(p), "slowed no longer in three seconds");
                check(count(body, '.') == 60, "hit in the body it stands: " + body);
            }
        });
        then(() -> shoot(it[0], 6, 0.3), 60, t -> {
            watch(leg, it[0]);
            // asked to get up and to lie down again meanwhile
            if (lies(it[0]) && t % 5 == 0) Prone.receive(it[0], t % 2 == 0);
            if (t == 60) check(Math.abs(count(leg, 'l') - RubberRule.DOWN_TICKS) <= 1 && count(leg, '?') == 0 && leg.charAt(59) == '.', "hit in the leg it lies a second, whatever it asks: " + leg);
        });
        then(() -> shoot(it[0], 6, 0.3), 80, t -> {
            watch(again, it[0]);
            if (t == 80) check(count(again, '.') == 80, "within four seconds of getting up a leg does not throw it down: " + again);
        });
        then(() -> shoot(it[0], 6, 0.3), 40, t -> {
            watch(late, it[0]);
            if (t == 40) check(count(late, 'l') > 15, "after them it does: " + late);
        });
        then(() -> it[0].discard(), 2, t -> { });
    }

    // the Sexy's pace: a shot every fourth tick at the legs, for twenty seconds
    private static void quick() {
        Dummy[] it = new Dummy[1];
        StringBuilder all = new StringBuilder();
        then(() -> it[0] = player("rubberHeld", 0.5, 40.5), 5, t -> { });
        then(() -> { }, 400, t -> {
            if (t % 4 == 0) shoot(it[0], 6, 0.3);
            watch(all, it[0]);
            if (t < 400) return;
            int falls = all.toString().split("\\.l", -1).length - 1, lay = count(all, 'l');
            check(falls >= 3 && falls <= 5 && lay <= 100, "shot at every fourth tick for 20 seconds it falls " + falls + " times and lies " + lay + " ticks of 400");
        });
        then(() -> it[0].discard(), 2, t -> { });
    }

    /** {@code known}: the server knows where its limbs are, as with a client that draws it */
    private static void bot(boolean known) {
        String who = known ? "a bot whose pose is known" : "a bot of no known pose";
        Mob[] it = new Mob[1];
        StringBuilder body = new StringBuilder(), leg = new StringBuilder();
        float[] most = new float[1];
        Runnable pose = () -> {
            if (known) ModelHits.put(level, it[0], 0, AiLeanBase.boxes(Stance.STAND, false, 0F, 0));
        };
        then(() -> {
            it[0] = mob("hbm:entity_fbi", 0.5, 40.5, 1000);
            AiAdapter.adapt(it[0]);
            TurretBlastCheck.move(shooter, ground(0.5, 100.5), 0, 0);
        }, 5, t -> { });
        for (boolean low : new boolean[] {false, true}) {
            StringBuilder s = low ? leg : body;
            then(() -> {
                // where it stands, turned as its pose is
                TurretBlastCheck.move(it[0], ground(0.5, 40.5), 0, 0);
                it[0].setDeltaMovement(Vec3.ZERO);
                it[0].setYBodyRot(0);
                it[0].setYHeadRot(0);
                pose.run();
                shoot(it[0], 6, low ? 0.3 : 1.1);
            }, 60, t -> {
                watch(s, it[0]);
                for (float d : RubberServer.drift(it[0])) most[0] = Math.max(most[0], Math.abs(d));
                if (t < 60) return;
                if (low) check(Math.abs(count(s, 'l') - RubberRule.DOWN_TICKS) <= 2 && s.charAt(59) == '.', who + " hit in the leg lies a second: " + s);
                else {
                    check(it[0].getHealth() < it[0].getMaxHealth() && count(s, '.') == 60, who + " hit in the body stands: " + s);
                    check(most[0] > 1F, who + ": its aim swings by " + f(most[0]));
                }
            });
        }
        then(() -> it[0].discard(), 2, t -> { });
    }
}
