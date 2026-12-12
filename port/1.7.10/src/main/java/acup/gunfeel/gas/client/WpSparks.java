package acup.gunfeel.gas.client;

import java.util.Random;

import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeGrid;
import acup.gunfeel.smoke.SmokeKind;
import acup.gunfeel.smoke.client.SmokeClient;
import net.minecraft.block.material.Material;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.EntityLavaFX;
import net.minecraft.entity.Entity;
import net.minecraft.world.World;

/**
 * Client: the sparks off the phosphorus burning on the ground under a white phosphorus hand grenade's cloud
 * ({@link SmokeKind#WP}), as NTM's hazes threw them (26.2: WpSparks): each grenade of the cloud {@link #PER_TICK} a tick
 * for {@link #TICKS} ticks, a lava spark on the ground within 7 blocks of a point a normal 4 blocks about its burst. The
 * ground is the first top under the burst (NTM took the column's top, a roof's too). NTM's flames off its fire on the
 * ground are NTM's own. The rounds' and shells' clouds ({@link SmokeKind#WP_SHELL}) throw none: NTM's had no hazes.
 * A spark lets out no smoke as it flies (MixinLavaTrail, of the fire): vanilla's lava spark leaves a trail of some 15
 * smokes, nine in ten of the phosphorus' particles; lava's own sparks keep theirs.
 */
public final class WpSparks {
    /** Ticks a grenade's sparks go on: NTM's haze lives 600 to 700. */
    public static final int TICKS = 650;
    /** Sparks a tick a grenade: NTM's three hazes, one each. */
    public static final int PER_TICK = 3;
    /** How far above and below the burst the ground is looked for. */
    private static final int UP = 2, DOWN = 8;
    /** Blocks a spark is seen from, as 26.2's particles (the 16 of 1.7.10's spawnParticle leave a cloud's far side bare). */
    private static final double SEEN = 32;
    private static final Random RANDOM = new Random();
    private static boolean making;

    private WpSparks() {
    }

    /** Every client tick. */
    static void tick() {
        Minecraft mc = Minecraft.getMinecraft();
        World level = mc.theWorld;
        if (level == null || mc.isGamePaused()) return;
        SmokeClouds all = SmokeClient.current();
        if (all == null || all.isEmpty()) return;
        long time = level.getTotalWorldTime();
        for (SmokeClouds.Cloud c : all.clouds()) {
            if (c.kind() != SmokeKind.WP || c.catchingUp(time)) continue;
            int n = burning(c.grid) * PER_TICK;
            for (int i = 0; i < n; i++) spark(mc, level, c);
        }
    }

    /** True while a spark is made: the lava particle made then is a spark and lets out no smoke (MixinLavaTrail). */
    public static boolean making() {
        return making;
    }

    /** The grenades of a cloud whose sparks still go: its own for {@link #TICKS} ticks, and each feed's from its start. */
    public static int burning(SmokeGrid g) {
        int age = g.age(), n = age < TICKS ? 1 : 0;
        for (int i = 0; i < g.feeds(); i++) {
            int from = g.feedFrom(i);
            if (age >= from && age < from + TICKS) n++;
        }
        return n;
    }

    private static void spark(Minecraft mc, World level, SmokeClouds.Cloud burst) {
        int x = (int) Math.floor(burst.originX + 0.5 + RANDOM.nextGaussian() * 4) + RANDOM.nextInt(15) - 7;
        int z = (int) Math.floor(burst.originZ + 0.5 + RANDOM.nextGaussian() * 4) + RANDOM.nextInt(15) - 7;
        int y = burst.originY + UP;
        boolean open = !blocks(level, x, y, z);
        for (int i = 0; i < UP + DOWN; i++) {
            y--;
            boolean below = blocks(level, x, y, z);
            if (open && below) {
                show(mc, level, x + RANDOM.nextDouble(), y + 1.1, z + RANDOM.nextDouble());
                return;
            }
            open = !below;
        }
    }

    // a lava spark by the player's particle setting, as the game's own: fewer with "decreased", none with "minimal"
    private static void show(Minecraft mc, World level, double x, double y, double z) {
        int setting = mc.gameSettings.particleSetting;
        Entity viewer = mc.renderViewEntity;
        if (setting > 1 || setting == 1 && RANDOM.nextInt(3) == 0 || viewer == null || viewer.getDistanceSq(x, y, z) > SEEN * SEEN) return;
        making = true;
        try {
            mc.effectRenderer.addEffect(new EntityLavaFX(level, x, y, z));
        } finally {
            making = false;
        }
    }

    // what NTM's column top stops at: a block that blocks movement, or a liquid
    private static boolean blocks(World level, int x, int y, int z) {
        Material m = level.getBlock(x, y, z).getMaterial();
        return m.blocksMovement() || m.isLiquid();
    }
}
