package acup.ntmarms;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.factory.XFactory762mm;

import acup.ntmarms.gas.GasKind;
import acup.ntmarms.gl54.GrenadeKind;
import acup.ntmarms.gl54.frag.FragFx;
import acup.ntmarms.gl54.frag.FragPayload;
import acup.ntmarms.smoke.SmokeClouds;
import acup.ntmarms.smoke.SmokeKind;
import acup.ntmarms.smoke.client.SmokeClient;
import acup.ntmarms.water.WaterFx;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * FrameStand's scenes ql-minimal to ql-realism: one place with all that the quality setting thins out, the same events
 * of the same seeds at every step, the step chosen as in game ({@link Quality#choose}). From the left of the picture:
 * smoke with chlorine before it, a fire, holes in a slab with the tracers of the shots that make them, a pool shot at, casings on the floor
 * near and far, a GL-54 airburst over the floor, a white phosphorus grenade's cloud with its sparks. What there was of
 * each on the picture's frame goes to [dir]/quality.tsv.
 */
final class QualityFrames {
    private static final int Y = FrameStand.Y, HALF = 24, NEAR = -6, END = 32, TOP = 14, SLAB = 12, PICTURE = 500;
    private static final FrameStand.View ALL = new FrameStand.View("all", 0.5, Y + 4, -3, 0F, 13F);
    private static final List<String> ROWS = new ArrayList<>(List.of("step\thits\tholes\tfragment_holes\twater_bits\tcasings_drawn\tcasings\tsparks_a_tick\tparticles"));
    private static int shot = -500_000, waterBits;

    private QualityFrames() {
    }

    static void scenes(List<FrameStand.Scene> all) {
        for (Quality q : Quality.values()) {
            List<FrameStand.Act> acts = new ArrayList<>();
            acts.add(FrameStand.Act.here(0, () -> {
                step(q);
                shot = -500_000;
                waterBits = waterBits();
            }));
            acts.add(new FrameStand.Act(0, l -> {
                FrameStand.smoke(l, 13.5, Y + 1.5, 24.5);
                FrameStand.cloud(l, GasKind.CHLORINE.smoke(), 14.5, Y + 1, 15.5);
                FrameStand.fire(l, 6.5, Y, 6.5);
                FrameStand.cloud(l, SmokeKind.WP, -14.5, Y + 1, 21.5);
            }));
            acts.add(FrameStand.Act.here(300, () -> FragFx.handle(new FragPayload(GrenadeKind.AIRBURST, new Vec3(-9.5, Y + 3.5, 9.5), new Vec3(0, -1, 0), 71294L, false))));
            acts.add(FrameStand.Act.here(380, QualityFrames::casings));
            for (int f = 100; f <= PICTURE + 5; f++) {
                int k = f - 100;
                double tx = -3.3 + 7.6 * part(k * 0.6180), ty = Y + 1.5 + 4.2 * part(k * 0.7549);
                acts.add(FrameStand.Act.here(f, () -> shoot(new Vec3(tx * 1.5, Y + 3.5, 1), new Vec3(tx, ty, SLAB))));
                if (f >= PICTURE - 80 && f % 5 == 0) {
                    double wx = -2 + 5 * part(k * 0.3247), wz = 5.2 + 2.6 * part(k * 0.1409);
                    acts.add(FrameStand.Act.here(f, () -> shoot(new Vec3(wx, Y + 6, wz - 1.5), new Vec3(wx, Y + 0.8, wz))));
                }
            }
            acts.add(FrameStand.Act.here(PICTURE, () -> count(q)));
            all.add(new FrameStand.Scene("ql-" + q.id, null, null, QualityFrames::place, acts, new int[] {PICTURE}, new int[0], "noon", false, ALL));
        }
    }

    /** the step in force, chosen as the command and the settings' screen do */
    static void step(Quality q) {
        try {
            Quality.choose(q);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        ClientSmoke.check(Quality.now() == q, "качество: выбрана ступень " + q.id + ", стоит " + Quality.now().id);
    }

    private static double part(double of) {
        return of - Math.floor(of);
    }

    // a wider room than the stand's, over it: stone round, the slab the holes are in, a pool a block deep before it
    private static void place(ServerLevel level) {
        BlockState floor = Blocks.SMOOTH_STONE.defaultBlockState(), wall = Blocks.STONE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        for (int x = -HALF; x <= HALF; x++) for (int z = NEAR; z <= END; z++) for (int y = Y - 1; y <= Y + TOP; y++) {
            boolean side = Math.abs(x) == HALF || z == NEAR || z == END;
            level.setBlock(new BlockPos(x, y, z), y < Y ? floor : side ? wall : air, 18);
        }
        for (int x = -4; x <= 4; x++) for (int y = Y; y < Y + 7; y++) level.setBlock(new BlockPos(x, y, SLAB), wall, 18);
        for (int x = -4; x <= 4; x++) for (int z = 4; z <= 9; z++) {
            boolean edge = Math.abs(x) == 4 || z == 4 || z == 9;
            level.setBlock(new BlockPos(x, Y, z), edge ? floor : Blocks.WATER.defaultBlockState(), 18);
        }
    }

    // told to the client as the server does, no one's
    private static void shoot(Vec3 from, Vec3 to) {
        BulletConfig round = XFactory762mm.r762_fmj;
        Vec3 v = to.subtract(from).normalize().scale(round.velocity);
        Tracers.handle(new ShotPayload(round.id, -1, from.x, from.y, from.z, (float) v.x, (float) v.y, (float) v.z, 0F, round.expires, 1F,
                Double.NaN, Double.NaN, Double.NaN, shot--), null);
    }

    // a hundred and twenty at the right, half by the camera, half along the floor to the far wall
    private static void casings() {
        Minecraft mc = Minecraft.getInstance();
        var kind = StandNtm.casingKinds().get(0);
        for (int n = 0; n < 120; n++) {
            boolean near = n < 60;
            double x = near ? -1.5 - 4.5 * part(n * 0.6180) : -5.5 - 2.5 * part(n * 0.6180), z = near ? 0.5 + 3 * part(n * 0.7549) : 10 + 14 * part(n * 0.7549);
            mc.particleEngine.add(StandNtm.casing(mc.level, x, Y + 0.5, z, 0, n * 37F, n * 23F, kind, false, n));
        }
    }

    private static int waterBits() {
        int n = 0;
        for (int k : WaterFx.SPAWNED) n += k;
        return n;
    }

    private static void count(Quality q) {
        int sparks = 0, clouds = 0;
        SmokeClouds all = SmokeClient.current();
        if (all != null) for (SmokeClouds.Cloud c : all.clouds()) {
            clouds++;
            if (c.kind() == SmokeKind.WP) sparks += acup.ntmarms.gas.client.WpSparks.sparks(c.grid);
        }
        // the limit is of hits, as HoleLimits counts them: one by a block's edge makes a hole on each of the blocks
        int hits = (int) HoleDecals.HOLES.stream().filter(d -> !d.machine).mapToLong(d -> d.born).distinct().count();
        int holes = Tracers.holeCount(), water = waterBits() - waterBits, drawn = CasingCull.drawn();
        ROWS.add(String.format(Locale.ROOT, "%s\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%s", q.id, hits, holes, FragFx.lastHoles, water, drawn, CasingCull.alive(), sparks,
                Minecraft.getInstance().particleEngine.countParticles()));
        String at = "качество " + q.id + ": ";
        ClientSmoke.check(Quality.now() == q, at + "ступень держится до снимка");
        ClientSmoke.check(clouds == 3, at + "облаков " + clouds + " из 3");
        // some four hundred shots by now: the limits of the lower steps are full, the upper two are not reached
        int most = (int) QualityTable.HOLES.at(q);
        ClientSmoke.check(hits == most || hits < most && hits > QualityTable.HOLES.at(Quality.MEDIUM), at + "попаданий с дырками " + hits + " при пределе " + most + ", дырок " + holes);
        ClientSmoke.check(FragFx.lastHoles > 0 && FragFx.lastHoles <= QualityTable.FRAG_HOLES.at(q), at + "дырок от осколков " + FragFx.lastHoles);
        ClientSmoke.check(water > 0, at + "брызг " + water);
        ClientSmoke.check(drawn > 0 && drawn <= QualityTable.CASINGS.at(q), at + "гильз нарисовано " + drawn);
        ClientSmoke.check(sparks == QualityTable.WP_SPARKS.at(q), at + "искр фосфора в тик " + sparks);
        try {
            Files.write(Path.of(System.getProperty("ntmarms.frames", "")).resolve("quality.tsv"), ROWS);
        } catch (java.io.IOException e) {
            ClientSmoke.check(false, at + "запись " + e);
        }
    }
}
