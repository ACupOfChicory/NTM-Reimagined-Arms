package acup.gunfeel;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Supplier;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.NtmBullets;
import acup.gunfeel.host.NtmGuns;

import com.hbm.entity.projectile.BulletBaseMK4Entity;
import com.hbm.entity.projectile.BulletBeamBaseEntity;
import com.hbm.entity.projectile.ProjectileEntity;
import com.hbm.handler.KeybindType;
import com.hbm.items.ModItems;
import com.hbm.items.armor.ModArmorItem;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.GunConfig;
import com.hbm.items.weapon.sedna.GunBaseNTItem;
import com.hbm.items.weapon.sedna.Receiver;
import com.hbm.items.weapon.sedna.factory.XFactory10ga;
import com.hbm.items.weapon.sedna.factory.XFactory12ga;
import com.hbm.items.weapon.sedna.factory.XFactory50;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

// The damage cap on a dedicated server (./gradlew runCheckCap -PnoAssets): a mannequin fires NTM's real guns (NTM's
// handleKeybind, as an AI bot does) at a player 4 blocks off, in HEV or bare, with the cap on and off:
//  - SPAS-12 slugs, the secondary's double shot, at HEV: one click does not kill; NTM's shield counts with health;
//  - the double barrel's DU, both barrels, at HEV: one click takes no more than 60 %;
//  - SPAS-12 explosive shells (the blast's path) at HEV;
//  - a minigun's DU every tick at a bare player: no death sooner than 14 ticks (0.7 s) after the first hit;
//  - AMAT .50 SM at a bare player: the head's 80 % with one click, no kill (the balance has no one-shots on the head);
//    head or body, the second click kills;
//  - a player's bullet whose hit its client decided (ClientHits, the head) on a husk with damageCapMobs on: the
//    head's 80 %; with it off the husk is NTM's.
// A tsv of the cases and OK/FAIL lines go to the file; the server stops (exit 1 if a check failed).
public final class DamageCapCheck {
    public static final String PROPERTY = "ntmgunfeel.checkCap";
    private static final BlockPos O = new BlockPos(0, 120, 0);
    private static final double DIST = 4;

    private DamageCapCheck() {
    }

    private static final List<Runnable> STEPS = new ArrayList<>();
    private static final List<String> LINES = new ArrayList<>();
    private static boolean ok = true;
    private static ServerLevel level;
    private static Mannequin shooter;
    private static FakePlayer target, player, gunner;
    private static Mob husk;

    // the case under way
    private static String name = "";
    private static LivingEntity victim;
    private static int bullets, hits, heads, explosive, firstHit = -1, deathAt = -1, tick;
    private static float lost, shieldStart;
    private static long cutAt;
    private static String last = "";

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            level = started.getServer().overworld();
            StandSprint.start(started.getServer());
            try {
                setup();
                plan();
            } catch (Throwable t) {
                LINES.add("FAIL\tsetup crashed: " + t);
                for (StackTraceElement s : t.getStackTrace()) LINES.add("    at " + s);
                BulletCheck.finish(file, LINES, 1);
            }
            int[] at = {0};
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                if (at[0] < 0) return;
                tick++;
                try {
                    if (target != null) target.invulnerableTime = 0;
                    if (husk != null) husk.invulnerableTime = 0;
                    if (at[0] < STEPS.size()) {
                        STEPS.get(at[0]++).run();
                        return;
                    }
                    at[0] = -1;
                    StandSprint.stop(level.getServer());
                    keys();
                    LINES.add(ok ? "ALL OK" : "SOME FAILED");
                    BulletCheck.finish(file, LINES, ok ? 0 : 1);
                } catch (Throwable t) {
                    at[0] = -1;
                    StandSprint.stop(level.getServer());
                    LINES.add("FAIL\tcrashed: " + t);
                    for (StackTraceElement s : t.getStackTrace()) LINES.add("    at " + s);
                    keys();
                    BulletCheck.finish(file, LINES, 1);
                }
            });
        });
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (!(e.getEntity() instanceof BulletBaseMK4Entity b) || e.getLevel().isClientSide()) return;
            if (b.getThrower() == shooter || b.getThrower() == gunner || (player != null && b.getThrower() == player)) bullets++;
            if (player != null && b.getThrower() == player && b instanceof ClientHits.Holder && husk != null) {
                // what a client's report would give: the hit on the husk's head, the path tested far ahead
                var s = ClientHits.state(b);
                s.client = true;
                s.shooter = player;
                s.start = Vecs.of(b.position());
                s.reach = 64;
                s.tested = 1000;
                s.claims.add(new HitReport.Claim(husk.getId(), 0F, new Vec3d(husk.getX(), husk.getEyeY(), husk.getZ() - 0.2), HitReportPayload.HEAD));
            }
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, false, LivingDamageEvent.Post.class, e -> {
            if (e.getEntity() != victim) return;
            hits++;
            if (e.getSource().is(DamageTypeTags.IS_EXPLOSION)) explosive++;
            lost += e.getInflictedDamage();
            if (firstHit < 0) firstHit = tick;
            if (deathAt < 0 && victim.getHealth() <= 0F) deathAt = tick;
            // the cap's note on this hit; none with the cap off
            last = DamageCap.last;
            DamageCap.last = "";
            if (last.contains("head=true")) heads++;
        });
    }

    // ---------------------------------------------------------------- the world

    private static void setup() {
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 10; z++) level.setBlockAndUpdate(O.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        shooter = EntityTypes.MANNEQUIN.create(level, EntitySpawnReason.COMMAND);
        shooter.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        shooter.setHealth(1000);
        shooter.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
        level.addFreshEntity(shooter);
        // a player another player may hurt (FakePlayer's own says no)
        target = new FakePlayer(level, new GameProfile(UUID.nameUUIDFromBytes("capTarget".getBytes()), "capTarget")) {
            @Override
            public boolean canHarmPlayer(net.minecraft.world.entity.player.Player other) {
                return true;
            }
        };
        target.setGameMode(GameType.SURVIVAL);
        target.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 0.5 + DIST, 180F, 0F);
        level.addNewPlayer(target);
        // a player whose client has not loaded takes no damage (ServerPlayer.isInvulnerableTo)
        target.connection.markClientLoaded();
        target.setInvulnerable(false);
        gunner = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes("capGunner".getBytes()), "capGunner"));
        gunner.setGameMode(GameType.SURVIVAL);
        gunner.snapTo(O.getX() + 0.5, O.getY(), O.getZ() - 1.5, 0F, 0F);
        level.addNewPlayer(gunner);
    }

    private static void wait(int ticks) {
        for (int i = 0; i < ticks; i++) STEPS.add(() -> {
        });
    }

    private static void plan() {
        STEPS.add(DamageCapCheck::ntmBullets);
        STEPS.add(DamageCapCheck::maxDelay);
        // the server's file is read once a second
        STEPS.add(() -> keys("damageCap", "true"));
        wait(30);
        spas("SPAS-12 slug ПКМ, HEV", true, XFactory12ga.g12_slug, 0F);
        spas("SPAS-12 slug ПКМ, HEV, щит 10", true, XFactory12ga.g12_slug, 10F);
        spas("SPAS-12 explosive ПКМ, HEV", true, XFactory12ga.g12_explosive, 0F);
        oneClick("двустволка DU, 2 ствола, HEV", true, ModItems.GUN_DOUBLE_BARREL::get, XFactory10ga.g10_du, KeybindType.GUN_PRIMARY, 0F);
        minigun("миниган DU, без брони", false);
        minigun("миниган DU, HEV", true);
        amat("AMAT SM в голову, без брони", false, true);
        amat("AMAT SM в тело, без брони", false, false);
        amat("AMAT SM в голову, HEV", true, true);
        amat("AMAT SM в тело, HEV", true, false);
        clientHit("клиентское попадание в голову, хаск, damageCapMobs", true);
        // and without the cap, for the numbers before it
        STEPS.add(() -> keys("damageCap", "false"));
        wait(30);
        spas("без потолка: SPAS-12 slug ПКМ, HEV", true, XFactory12ga.g12_slug, 0F);
        spas("без потолка: SPAS-12 explosive ПКМ, HEV", true, XFactory12ga.g12_explosive, 0F);
        oneClick("без потолка: двустволка DU, 2 ствола, HEV", true, ModItems.GUN_DOUBLE_BARREL::get, XFactory10ga.g10_du, KeybindType.GUN_PRIMARY, 0F);
        minigun("без потолка: миниган DU, без брони", false);
        amat("без потолка: AMAT SM в тело, без брони", false, false);
        STEPS.add(() -> keys("damageCap", "true"));
        wait(30);
        clientHit("клиентское попадание в голову, хаск, мобы без потолка", false);
    }

    // ---------------------------------------------------------------- the cases

    private static void ntmBullets() {
        NtmBullets port = CoreServices.load(NtmBullets.class, NtmBullets.MISSING);
        List<String> differences = new ArrayList<>();
        Entity other = EntityTypes.MARKER.create(level, EntitySpawnReason.COMMAND);
        Mob mob = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
        BulletBaseMK4Entity owned = new BulletBaseMK4Entity(shooter, XFactory12ga.g12_slug, 0F, 0F, 0D, 0D, 0D);
        BulletBaseMK4Entity unowned = new BulletBaseMK4Entity(level, XFactory12ga.g12_slug, 0F, 0F, 0F, 0F);
        BulletsBeam beam = new BulletsBeam(shooter);
        BulletsBeam emptyBeam = new BulletsBeam(null);
        BulletsThrown thrown = new BulletsThrown(shooter, shooter);
        BulletsThrown emptyThrown = new BulletsThrown((LivingEntity) null);
        BulletsThrown changedThrown = new BulletsThrown(shooter, gunner);
        BulletsThrown clearedThrown = new BulletsThrown(shooter, null);
        BulletsThrown fallbackThrown = new BulletsThrown((LivingEntity) null);
        ((Projectile) fallbackThrown).setOwner(mob);
        Arrow arrow = new Arrow(EntityTypes.ARROW, level);
        arrow.setOwner(mob);
        Arrow otherArrow = new Arrow(EntityTypes.ARROW, level);
        otherArrow.setOwner(other);
        Arrow emptyArrow = new Arrow(EntityTypes.ARROW, level);
        String[] names = {"null", "living mannequin", "non-projectile", "MK4 owner", "MK4 no owner",
                "beam thrower + owner", "beam null thrower + living owner", "throwable thrower", "throwable no thrower",
                "throwable A then B", "throwable A then null", "throwable null then living owner",
                "arrow mob owner", "arrow nonliving owner", "arrow no owner"};
        Entity[] entities = {null, shooter, other, owned, unowned, beam, emptyBeam, thrown, emptyThrown,
                changedThrown, clearedThrown, fallbackThrown, arrow, otherArrow, emptyArrow};
        int count = 0;
        for (int i = 0; i < entities.length; i++) {
            bulletsCase(port, names[i], entities[i], differences);
            count++;
        }
        owned.config = null;
        beam.config = null;
        bulletsCase(port, "MK4 null config", owned, differences);
        bulletsCase(port, "beam null config", beam, differences);
        count += 2;
        BulletConfig config = XFactory12ga.g12_slug;
        int before = config.projectilesMax;
        try {
            owned.config = config;
            beam.config = config;
            for (int max : new int[] {Integer.MIN_VALUE, 0, 1, 2, Integer.MAX_VALUE}) {
                config.projectilesMax = max;
                bulletsCase(port, "MK4 projectilesMax=" + max, owned, differences);
                bulletsCase(port, "beam projectilesMax=" + max, beam, differences);
                count += 2;
            }
        } finally {
            config.projectilesMax = before;
        }
        for (int i = 0; i < Math.min(3, differences.size()); i++) LINES.add("#\tNtmBullets: " + differences.get(i));
        check(differences.isEmpty(), "NtmBullets: " + count + " случаев, расхождений " + differences.size());
    }

    private static void bulletsCase(NtmBullets port, String name, Entity e, List<String> differences) {
        resetBulletReads(e);
        LivingEntity old = oldShooter(e);
        Body expected = old == null ? null : EntityBody.of(old);
        String reads = bulletReads(e);
        boolean pellet = oldPellet(e), capped = oldCapProjectile(e);
        resetBulletReads(e);
        Body actual = port.shooter(e);
        String actualReads = bulletReads(e);
        boolean actualPellet = port.pellet(e), actualCapped = port.capProjectile(e);
        resetBulletReads(e);
        LivingEntity facade = DamageCap.shooter(e);
        String facadeReads = bulletReads(e);
        if (expected != actual || old != facade || pellet != actualPellet || pellet != DamageCap.pellet(e)
                || capped != actualCapped || !reads.equals(actualReads) || !reads.equals(facadeReads)) {
            differences.add(name + ": shooter=" + old + "/" + EntityBody.entity(actual) + "/" + facade
                    + ", reads=" + reads + "/" + actualReads + "/" + facadeReads
                    + ", pellet=" + pellet + "/" + actualPellet + ", capProjectile=" + capped + "/" + actualCapped);
        }
    }

    private static void resetBulletReads(Entity e) {
        if (e instanceof BulletsThrown thrown) thrown.at = 0;
        if (e instanceof BulletsBeam beam) beam.throwerReads = beam.ownerReads = 0;
    }

    private static String bulletReads(Entity e) {
        if (e instanceof BulletsThrown thrown) return "thrower=" + thrown.at;
        if (e instanceof BulletsBeam beam) return "thrower=" + beam.throwerReads + ", owner=" + beam.ownerReads;
        return "";
    }

    // Real NTM entities with repeatable reads; none are added to the world.
    private static final class BulletsThrown extends BulletBaseMK4Entity {
        private final LivingEntity[] replies;
        private int at;

        BulletsThrown(LivingEntity... replies) {
            super(level, XFactory12ga.g12_slug, 0F, 0F, 0F, 0F);
            this.replies = replies;
        }

        // NTM's getThrower is the owner on 26.2, and final
        //? if >=26 {
        @Override public Entity getOwner() {
        //?} else {
        /*@Override public LivingEntity getThrower() {
        *///?}
            return replies[Math.min(at++, replies.length - 1)];
        }
    }

    static final class BulletsBeam extends BulletBeamBaseEntity {
        private final LivingEntity reply;
        private int throwerReads, ownerReads;

        BulletsBeam(LivingEntity reply) {
            super(shooter, XFactory12ga.g12_slug, 0F, 0F, 0D, 0D, 0D);
            this.reply = reply;
        }

        @Override protected void performHitscan() {}

        @Override public LivingEntity getThrower() {
            throwerReads++;
            return reply;
        }

        // Beams have no MC owner; this available owner must never be consulted.
        public Entity getOwner() {
            ownerReads++;
            return shooter;
        }
    }

    private static LivingEntity oldShooter(Entity e) {
        if (e == null) return null;
        if (e instanceof LivingEntity living) return living;
        if (e instanceof BulletBeamBaseEntity beam) return beam.getThrower();
        if (e instanceof ProjectileEntity thrown && thrown.getThrower() != null) return thrown.getThrower();
        if (e instanceof Projectile p && p.getOwner() instanceof LivingEntity owner) return owner;
        return null;
    }

    private static boolean oldPellet(Entity entity) {
        com.hbm.items.weapon.sedna.BulletConfig c = entity instanceof com.hbm.entity.projectile.BulletBaseMK4Entity b ? b.config
                : entity instanceof BulletBeamBaseEntity beam ? beam.config : null;
        return c != null && c.projectilesMax > 1;
    }

    private static boolean oldCapProjectile(Entity entity) {
        return entity instanceof Projectile || entity instanceof BulletBeamBaseEntity;
    }

    private static void maxDelay() {
        NtmGuns guns = CoreServices.load(NtmGuns.class, NtmGuns.NONE);
        ItemStack before = shooter.getMainHandItem();
        int count = 0, mismatches = 0;
        try {
            for (Item item : BuiltInRegistries.ITEM) {
                if (!(item instanceof GunBaseNTItem)) continue;
                count++;
                shooter.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
                String why = null;
                try {
                    int old = oldGunDelay(shooter);
                    int port = guns.maxDelay(EntityBody.of(shooter), Body.MAIN_HAND);
                    int facade = DamageCap.gunDelay(shooter);
                    if (old != port || old != facade) why = "old=" + old + ", port=" + port + ", facade=" + facade;
                } catch (RuntimeException e) {
                    why = e.toString();
                }
                if (why != null && ++mismatches <= 3) LINES.add("#\tmaxDelay: " + BuiltInRegistries.ITEM.getKey(item) + ": " + why);
            }
        } finally {
            shooter.setItemSlot(EquipmentSlot.MAINHAND, before);
        }
        check(count > 0 && mismatches == 0, "maxDelay: " + count + " ружей, расхождений " + mismatches);
    }

    private static int oldGunDelay(LivingEntity shooter) {
        int out = 0;
        ItemStack stack = shooter.getMainHandItem();
        if (!(stack.getItem() instanceof GunBaseNTItem gun)) return 0;
        for (int i = 0; i < gun.getConfigCount(); i++) {
            GunConfig config = gun.getConfig(stack, i);
            if (config == null) continue;
            for (Receiver r : NtmApi.receivers(config, stack)) out = Math.max(out, r.getDelayAfterFire(stack));
        }
        return out;
    }

    private static void spas(String n, boolean hev, BulletConfig ammo, float shield) {
        oneClick(n, hev, ModItems.GUN_SPAS12::get, ammo, KeybindType.GUN_SECONDARY, shield);
    }

    private static void oneClick(String n, boolean hev, Supplier<Item> gun, BulletConfig ammo, KeybindType key, float shield) {
        STEPS.add(() -> begin(n, hev, shield));
        STEPS.add(() -> fire(gun.get(), ammo, key, false));
        wait(40);
        STEPS.add(() -> {
            float shieldLost = shieldStart - NtmApi.player(target).shield;
            boolean capped = DamageCap.on();
            String why = row(shieldLost);
            if (capped) {
                check(bullets >= 1 && hits >= 1, n + ": попало (" + bullets + " пуль, " + hits + " ударов)");
                // a click with a pellet on the head has the head's cap
                float cap = (heads > 0 ? 0.8F : 0.6F) * 20F;
                check(lost + shieldLost <= cap + 0.01F && target.getHealth() > 0F, n + ": клик снял " + f(lost) + " HP + щит "
                        + f(shieldLost) + " ≤ " + f(cap) + " (в голову " + heads + "), жив" + why);
                if (ammo == XFactory12ga.g12_explosive) check(explosive >= 1, n + ": удар взрывом прошёл через потолок (" + explosive + ")");
            }
        });
    }

    private static void minigun(String n, boolean hev) {
        // held down: NTM's minigun spins up while its key is held and feeds its belt from the inventory, so a player
        // fires it (a fake one, its gun ticked here as a player's is)
        ItemStack[] held = new ItemStack[1];
        STEPS.add(() -> {
            begin(n, hev, 0F);
            for (int i = 1; i < 10; i++) {
                ItemStack ammo = XFactory762mm.r762_du.ammoStack().copy();
                ammo.setCount(ammo.getMaxStackSize());
                gunner.getInventory().setItem(i, ammo);
            }
            held[0] = loaded(ModItems.GUN_MINIGUN.get(), XFactory762mm.r762_du);
            gunner.getInventory().setSelectedSlot(0);
            gunner.setItemSlot(EquipmentSlot.MAINHAND, held[0]);
            aim(gunner, target, false);
            ((GunBaseNTItem) held[0].getItem()).handleKeybind(gunner, gunner.getInventory(), held[0], KeybindType.GUN_PRIMARY, true);
        });
        // HEV takes it to 0.43 HP a bullet, and a third of them hit
        for (int i = 0; i < 240; i++) STEPS.add(() -> {
            var gun = (GunBaseNTItem) held[0].getItem();
            if (target.getHealth() <= 0F && GunBaseNTItem.getPrimary(held[0], 0)) gun.handleKeybind(gunner, gunner.getInventory(), held[0], KeybindType.GUN_PRIMARY, false);
            aim(gunner, target, false);
            gun.inventoryTick(held[0], level, gunner, EquipmentSlot.MAINHAND);
        });
        STEPS.add(() -> ((GunBaseNTItem) held[0].getItem()).handleKeybind(gunner, gunner.getInventory(), held[0], KeybindType.GUN_PRIMARY, false));
        wait(20);
        STEPS.add(() -> {
            String why = row(0F);
            check(hits >= 2 && (bullets >= 10 || deathAt >= 0), n + ": стреляет очередью (" + bullets + " пуль, " + hits + " ударов)");
            if (DamageCap.on()) check(deathAt >= 0 && deathAt - firstHit >= 14, n + ": смерть через " + (deathAt - firstHit)
                    + " тиков после первого попадания (≥ 14)" + why);
        });
    }

    private static void amat(String n, boolean hev, boolean head) {
        STEPS.add(() -> begin(n, hev, 0F));
        STEPS.add(() -> fire(ModItems.GUN_AMAT.get(), XFactory50.bmg50_sm, KeybindType.GUN_PRIMARY, head));
        wait(30);
        float[] afterOne = new float[1];
        STEPS.add(() -> afterOne[0] = target.getHealth());
        STEPS.add(() -> {
            if (target.getHealth() > 0F) fire(ModItems.GUN_AMAT.get(), XFactory50.bmg50_sm, KeybindType.GUN_PRIMARY, head);
        });
        wait(30);
        STEPS.add(() -> {
            String why = row(0F) + ", после 1-го клика HP " + f(afterOne[0]) + ", " + DamageCap.last;
            if (!DamageCap.on() || hev) {
                LINES.add("#\t" + n + why);
                return;
            }
            if (head) check(heads > 0 && afterOne[0] >= 20F - 16F - 0.01F && afterOne[0] <= 20F - 12F && target.getHealth() <= 0F,
                    n + ": первый клик не больше 80 %, но больше, чем в тело; второй убивает" + why);
            else check(afterOne[0] > 0F && afterOne[0] >= 20F - 12F - 0.01F && target.getHealth() <= 0F, n + ": первый клик ≤ 60 %, второй убивает" + why);
        });
    }

    private static void clientHit(String n, boolean mobs) {
        STEPS.add(() -> {
            keys("damageCapMobs", mobs ? "true" : "false");
            if (player == null) {
                player = FakePlayerFactory.get(level, new GameProfile(UUID.nameUUIDFromBytes("capShooter".getBytes()), "capShooter"));
                player.setGameMode(GameType.SURVIVAL);
                player.snapTo(O.getX() + 2.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
                level.addNewPlayer(player);
            }
            if (husk == null) {
                husk = EntityTypes.HUSK.create(level, EntitySpawnReason.COMMAND);
                husk.setNoAi(true);
                husk.snapTo(O.getX() + 2.5, O.getY(), O.getZ() + 0.5 + DIST, 180F, 0F);
                level.addFreshEntity(husk);
            }
        });
        wait(30);
        long[] taken = new long[1];
        STEPS.add(() -> {
            begin(n, false, 0F);
            victim = husk;
            husk.setHealth(husk.getMaxHealth());
            taken[0] = ClientHitsBase.taken;
            ItemStack stack = loaded(ModItems.GUN_SPAS12.get(), XFactory12ga.g12_slug);
            player.setItemSlot(EquipmentSlot.MAINHAND, stack);
            aim(player, husk, true);
            ((GunBaseNTItem) stack.getItem()).handleKeybind(player, new SimpleContainer(1), stack, KeybindType.GUN_SECONDARY, true);
            ((GunBaseNTItem) stack.getItem()).handleKeybind(player, new SimpleContainer(1), stack, KeybindType.GUN_SECONDARY, false);
        });
        wait(30);
        STEPS.add(() -> {
            long t = ClientHitsBase.taken - taken[0];
            String why = "\tпуль " + bullets + ", ударов " + hits + ", клиентских " + t + ", снято " + f(lost) + " из " + f(husk.getMaxHealth()) + ", " + last;
            LINES.add("#\t" + n + why);
            check(t >= 1, n + ": удар решил клиент (" + t + ")");
            if (mobs) check(Math.abs(lost - 0.8F * husk.getMaxHealth()) < 0.01F && last.contains("head=true"), n + ": снято ровно 80 % (голова)" + why);
            else check(lost > 0.8F * husk.getMaxHealth() + 0.01F, n + ": снято больше 80 %, потолка нет" + why);
            husk.discard();
            husk = null;
        });
    }

    // ---------------------------------------------------------------- the parts

    private static void begin(String n, boolean hev, float shield) {
        name = n;
        victim = target;
        bullets = hits = heads = explosive = 0;
        firstHit = deathAt = -1;
        lost = 0;
        last = DamageCap.last = "";
        cutAt = DamageCap.cut;
        DamageCap.forget();
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET})
            target.setItemSlot(slot, hev ? hev(slot) : ItemStack.EMPTY);
        target.setHealth(target.getMaxHealth());
        target.setAbsorptionAmount(0);
        target.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 0.5 + DIST, 180F, 0F);
        target.setDeltaMovement(Vec3.ZERO);
        // the blasts of the case before threw the shooter off its place
        shooter.snapTo(O.getX() + 0.5, O.getY(), O.getZ() + 0.5, 0F, 0F);
        shooter.setDeltaMovement(Vec3.ZERO);
        shooter.setHealth(shooter.getMaxHealth());
        var props = NtmApi.player(target);
        props.maxShield = Math.max(props.maxShield, shield);
        props.shield = shield;
        shieldStart = shield;
    }

    private static ItemStack hev(EquipmentSlot slot) {
        Item item = switch (slot) {
            case HEAD -> ModItems.HEV_HELMET.get();
            case CHEST -> ModItems.HEV_PLATE.get();
            case LEGS -> ModItems.HEV_LEGS.get();
            default -> ModItems.HEV_BOOTS.get();
        };
        ItemStack stack = new ItemStack(item);
        if (item instanceof ModArmorItem armor && armor.isPowered()) armor.setCharge(stack, armor.maxPower(stack));
        return stack;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static ItemStack loaded(Item item, BulletConfig ammo) {
        ItemStack stack = new ItemStack(item);
        GunBaseNTItem gun = (GunBaseNTItem) stack.getItem();
        for (int i = 0; i < gun.getConfigCount(); i++) {
            for (var r : NtmApi.receivers(gun.getConfig(stack, i), stack)) {
                com.hbm.items.weapon.sedna.mags.Magazine magazine = r.getMagazine(stack);
                magazine.setType(stack, ammo);
                magazine.setAmount(stack, magazine instanceof com.hbm.items.weapon.sedna.mags.MagazineSingleTypeBase m ? m.capacity : 30);
            }
            GunBaseNTItem.setState(stack, i, GunBaseNTItem.GunState.IDLE);
            GunBaseNTItem.setTimer(stack, i, 0);
        }
        GunBaseNTItem.setIsDrawn(stack, true);
        GunBaseNTItem.setIsEquipped(stack, true);
        return stack;
    }

    /** the mannequin: a fresh loaded gun, aimed at the target's head or its chest, one click */
    private static void fire(Item item, BulletConfig ammo, KeybindType key, boolean head) {
        ItemStack stack = loaded(item, ammo);
        // through its sights if it has them: a miss is no word on the cap
        if (BalanceAim.key(stack) != BalanceAim.Key.NONE) GunBaseNTItem.setIsAiming(stack, true);
        shooter.setItemSlot(EquipmentSlot.MAINHAND, stack);
        aim(shooter, target, head);
        var gun = (GunBaseNTItem) stack.getItem();
        gun.handleKeybind(shooter, new SimpleContainer(1), stack, key, true);
        gun.handleKeybind(shooter, new SimpleContainer(1), stack, key, false);
    }

    private static void aim(LivingEntity from, LivingEntity at, boolean head) {
        Vec3 eye = from.getEyePosition();
        Vec3 to = new Vec3(at.getX(), head ? at.getEyeY() : at.getY() + 0.9, at.getZ());
        Vec3 d = to.subtract(eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
        from.snapTo(from.getX(), from.getY(), from.getZ(), yaw, pitch);
        from.setYHeadRot(yaw);
        from.setYBodyRot(yaw);
        // nothing moves the shooters: without this they shoot with the spread of one in a jump
        from.setOnGround(true);
    }

    private static String row(float shieldLost) {
        String r = "\tпуль " + bullets + ", ударов " + hits + " (в голову " + heads + ", взрыв " + explosive + "), снято " + f(lost) + " HP, щит " + f(shieldLost)
                + ", HP " + f(Math.max(0F, target.getHealth())) + (deathAt >= 0 ? ", смерть через " + (deathAt - firstHit) + " тиков ("
                + f((deathAt - firstHit) / 20F) + " с)" : ", жив") + ", урезано " + (DamageCap.cut - cutAt) + ", " + last;
        LINES.add("#\t" + name + r);
        return r;
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve(ReaimTimes.FILE);
    }

    private static final java.util.Map<String, String> KEYS = new java.util.TreeMap<>();

    /** the server's file with these keys; none: the file gone */
    private static void keys(String... kv) {
        for (int i = 0; i < kv.length; i += 2) KEYS.put(kv[i], kv[i + 1]);
        try {
            if (kv.length == 0) {
                Files.deleteIfExists(file());
                return;
            }
            StringBuilder s = new StringBuilder();
            KEYS.forEach((k, v) -> s.append(k).append(" = ").append(v).append('\n'));
            Files.writeString(file(), s);
            Files.setLastModifiedTime(file(), java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        } finally {
            // read now: the sprint's ticks go faster than the second ReaimTimes waits between two looks at the file
            ReaimTimes.reloadNow();
        }
    }

    private static String f(float v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static void check(boolean pass, String what) {
        if (!pass) ok = false;
        LINES.add((pass ? "OK" : "FAIL") + "\t" + what);
    }
}
