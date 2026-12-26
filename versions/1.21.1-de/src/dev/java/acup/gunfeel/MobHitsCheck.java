package acup.gunfeel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.hbm.entity.ModEntities;
import com.hbm.entity.mob.EntityMass;
import com.hbm.entity.projectile.EntityBulletBaseMK4;
import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory357;

import acup.gunfeel.hitmarker.HitMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Hits on mobs that 1.21.1 takes through files of its own, on a dedicated server with no client (a dev run only:
 * ./gradlew :1.21.1-de:runCheckMobHits; its folder takes eula.txt and server.properties from who starts it).
 * -Dntmgunfeel.checkMobHits=file.
 * A player's bullet on MASS, which leaves the world at a player's first hurt and tells of no damage: its shooter is
 * sent one hit marker.
 * Exit 1 if something is not so.
 */
public final class MobHitsCheck {
    public static final String PROPERTY = "ntmgunfeel.checkMobHits";
    private static final int Y = 150;
    private static final List<String> OUT = new ArrayList<>();
    private static boolean failed;
    private static int tick;

    private MobHitsCheck() {
    }

    public static void registerIfAsked() {
        String file = System.getProperty(PROPERTY);
        if (file == null || file.isBlank()) return;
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
        mass(level);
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
}
