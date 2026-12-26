package acup.gunfeel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.blockentity.turret.BlockEntityTurretRichard;
import com.hbm.blocks.ModBlocks;
import com.hbm.entity.ModEntities;
import com.hbm.entity.mob.EntityFBI;
import com.hbm.entity.mob.EntityMass;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory357;
import com.hbm.items.weapon.sedna.factory.XFactoryRocket;

import acup.gunfeel.ai.AiLeanBase;
import acup.gunfeel.ai.Stance;
import acup.gunfeel.hitmarker.HitMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Hits on mobs that 1.21.1 takes through files of its own, on a dedicated server with no client (a dev run only:
 * ./gradlew :1.21.1-de:runCheckMobHits; its folder takes eula.txt and server.properties from who starts it).
 * -Dntmgunfeel.checkMobHits=file.
 * <ol>
 * <li>A player's bullet on MASS, which leaves the world at a player's first hurt and tells of no damage: its shooter is
 * sent one hit marker.</li>
 * <li>The Richard turret's rocket going off on the ground by an FBI agent: a turret's blast on a mob is not split into
 * the contact's and the blast's shares, so the parts' multiplier (BlastParts) is on all of it, as on 26.2. The
 * multiplier dealt is the damage after HeadDamage over the damage before it, the wanted one is counted again from the
 * parts the blast has found.</li>
 * </ol>
 * Exit 1 if something is not so.
 */
public final class MobHitsCheck {
    public static final String PROPERTY = "ntmgunfeel.checkMobHits";
    private static final int Y = 150;
    private static final Vec3 AGENT = new Vec3(4.5, Y, 4.5);
    private static final List<String> OUT = new ArrayList<>();
    private static boolean failed;
    private static int tick;
    private static EntityFBI agent;
    private static float before = Float.NaN, after = Float.NaN;

    private MobHitsCheck() {
    }

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, LivingDamageEvent.Pre.class, e -> {
            if (e.getEntity() == agent) before = e.getNewDamage();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, LivingDamageEvent.Pre.class, e -> {
            if (e.getEntity() == agent) after = e.getNewDamage();
        });
        NeoForge.EVENT_BUS.addListener(ServerStartedEvent.class, started -> {
            ServerLevel level = started.getServer().overworld();
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(x, z, true);
            NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, e -> {
                try {
                    if (!step(level)) return;
                } catch (Throwable ex) {
                    failed = true;
                    OUT.add("FAIL\tcrashed: " + ex);
                    for (StackTraceElement s : ex.getStackTrace()) OUT.add("    at " + s);
                }
                OUT.add(failed ? "SOME FAILED" : "ALL OK");
                finish(file, failed ? 1 : 0);
            });
        });
    }

    private static void finish(String file, int code) {
        try {
            Path f = Path.of(file);
            Files.createDirectories(f.getParent());
            Files.write(f, OUT);
        } catch (IOException ex) {
            ex.printStackTrace();
            code = 1;
        }
        OUT.forEach(System.out::println);
        Runtime.getRuntime().halt(code);
    }

    private static void judge(boolean ok, String what) {
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what);
        if (!ok) failed = true;
    }

    /** true: all is done */
    private static boolean step(ServerLevel level) {
        tick++;
        // the chunks and their entities are loaded
        if (tick < 100) return false;
        if (tick == 100) {
            for (int x = -4; x <= 12; x++) for (int z = -4; z <= 12; z++) level.setBlock(new BlockPos(x, Y - 1, z), Blocks.STONE.defaultBlockState(), 2);
            mass(level);
            agent = new EntityFBI(ModEntities.FBI.get(), level);
            agent.setNoAi(true);
            agent.moveTo(AGENT.x, AGENT.y, AGENT.z, 0, 0);
            agent.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
            agent.setHealth(1000);
            level.addFreshEntity(agent);
            return false;
        }
        // no client draws it: its pose is put here, as a leaning bot's is
        ModelHits.put(level, agent, agent.yBodyRot, AiLeanBase.boxes(Stance.STAND, false, 0F, agent.yBodyRot));
        if (tick == 120) {
            BlastParts.stand = true;
            rocket(level);
        }
        if (tick < 120 || Float.isNaN(after) && tick < 200) return false;
        blast();
        return true;
    }

    private static void mass(ServerLevel level) {
        var mass = new EntityMass(ModEntities.MASS.get(), level);
        mass.moveTo(-1.5, Y, -1.5, 0, 0);
        level.addFreshEntity(mass);
        judge(NtmApi.shapeless(mass), "MASS has no body to hit by parts (NtmApi.shapeless)");
        var player = FakePlayerFactory.getMinecraft(level);
        Vec3 from = mass.position().add(0, 1, -5), at = mass.getBoundingBox().getCenter();
        BulletConfig round = XFactory357.m357_bp;
        var bullet = new EntityBulletBaseMK4(level, player, round, 10F, 0F, from.x, from.y, from.z, 0, 0, 1);
        int sent = HitMarkers.sent;
        round.onEntityHit.accept(bullet, new EntityHitResult(mass, at));
        judge(mass.isRemoved(), "MASS is gone at the first hit");
        judge(HitMarkers.sent - sent == 1, "its shooter is sent one hit marker: " + (HitMarkers.sent - sent));
    }

    private static void rocket(ServerLevel level) {
        BulletConfig round = null;
        for (BulletConfig c : XFactoryRocket.rocket_ml) if (round == null && c.onImpact == XFactoryRocket.LAMBDA_STANDARD_EXPLODE) round = c;
        if (round == null) throw new IllegalStateException("no rocket that only blows up");
        var turret = new BlockEntityTurretRichard(new BlockPos(0, Y + 20, 0), ModBlocks.TURRET_RICHARD.get().defaultBlockState());
        var rocket = new EntityBulletBaseMK4(level, round, 30F, 0F, 0F, 90F);
        rocket.moveTo(AGENT.x, Y + 8, AGENT.z + 1.2, rocket.getYRot(), rocket.getXRot());
        BalanceFinal.turretFired(turret, rocket);
        level.addFreshEntity(rocket);
    }

    private static void blast() {
        var parts = BlastParts.standParts;
        double raw = 0, weighted = 0, mean = 0;
        for (var p : parts) {
            raw += p.share() * p.raw();
            weighted += p.share() * p.raw() * p.multiplier();
            mean += p.share() * p.multiplier();
        }
        double want = weighted / raw / (BlastPartsBase.even() ? mean : 1), got = after / before;
        judge(parts.size() == 10, "the blast has found the agent's parts: " + parts.size());
        // within the check's own error a multiplier near 1 would tell nothing
        judge(Math.abs(want - 1) > 0.01, String.format(Locale.ROOT, "the parts' multiplier is far enough from 1: %.4f", want));
        judge(Math.abs(got - want) < 0.001, String.format(Locale.ROOT, "a turret's blast on a mob, the multiplier on all of it: %.4f of %.4f (%.3f before, %.3f after)",
                got, want, before, after));
    }
}
