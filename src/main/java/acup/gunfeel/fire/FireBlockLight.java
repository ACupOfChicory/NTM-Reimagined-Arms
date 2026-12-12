package acup.gunfeel.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * The fires' light without LambDynamicLights (the owner 11-19: the way LDL lights, our own code, cheaper): the fires'
 * light mixed into the blocks' light where the world's sections are built, the sections round a light built again when
 * it changes. Our own throughout; LDL's code is not read. Its numbers are core's {@link FireHeldLights} (the lights held
 * to blocks and whole levels, a light's level at a block, the sections to build again); here the game's: its level and
 * camera, its packed light, the level extractor that builds a section again.
 * <p>
 * A block takes the world's light or the fires', whichever is the more; sky light is left as it is. Entities, particles
 * and block entities take the light every frame through the same reading ({@link #level}).
 */
public final class FireBlockLight {
    /** The stand: sections we marked to be built again; rebuilds Sodium was asked for, by anyone (MixinSodiumRebuilds). */
    public static long marked, rebuilds;
    // the level the lights are in
    private static Object world;
    // the game's sections built again
    //? if >=26 {
    private static final FireHeldLights.Sections BUILD = (x, y, z) -> Minecraft.getInstance().levelExtractor.setSectionDirty(x, y, z);
    //?} else {
    /*private static final FireHeldLights.Sections BUILD = (x, y, z) -> Minecraft.getInstance().levelRenderer.setSectionDirty(x, y, z);
    *///?}

    private FireBlockLight() {
    }

    /** The fires' block light at a block, 0 none (the sections' builders, entities, particles: any thread). */
    public static int level(int px, int py, int pz) {
        return FireHeldLights.level(px, py, pz);
    }

    /** Each light lit now, from its block's middle (Flywheel's dynamic lights take them too, FireFlywheelLight). */
    static void each(FireFlywheelLight.Each each) throws Throwable {
        FireHeldLights.each(each);
    }

    /** The fires' block light at a block. */
    public static int level(BlockPos p) {
        return FireHeldLights.none() ? 0 : FireHeldLights.level(p.getX(), p.getY(), p.getZ());
    }

    /** A packed light (sky and block, as LightCoordsUtil packs it) with the fires' block light in it. */
    public static int lit(int packed, BlockPos p) {
        if (FireHeldLights.none()) return packed;
        int d = FireHeldLights.level(p.getX(), p.getY(), p.getZ());
        // 1.21.1: LightTexture packs the light
        //? if >=26 {
        return d > net.minecraft.util.LightCoordsUtil.block(packed) ? net.minecraft.util.LightCoordsUtil.withBlock(packed, d) : packed;
        //?} else {
        /*return d > net.minecraft.client.renderer.LightTexture.block(packed)
                ? net.minecraft.client.renderer.LightTexture.pack(d, net.minecraft.client.renderer.LightTexture.sky(packed)) : packed;
        *///?}
    }

    /** The client's tick: {@code on}, our light lights the world (no LDL, the new fire drawn). */
    static void tick(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            tick(null, on, 0, 0, 0, BUILD);
            return;
        }
        //? if >=26 {
        Vec3 eye = mc.gameRenderer.mainCamera().position();
        //?} else {
        /*Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        *///?}
        tick(mc.level, on, eye.x, eye.y, eye.z, BUILD);
    }

    /** The tick in a level (null none), the eye there, the sections built again through {@code build}. */
    static void tick(Object level, boolean on, double ex, double ey, double ez, FireHeldLights.Sections build) {
        if (level != world) {
            // another level (or none): the lights were the old one's
            FireHeldLights.drop(false);
            world = level;
        }
        if (level == null) return;
        if (!on) {
            if (FireHeldLights.lit()) FireHeldLights.drop(true);
        } else if (FireHeldLights.due()) FireHeldLights.look();
        marked += FireHeldLights.flush(ex, ey, ez, build);
    }

    /** All lights out: {@code rebuild}, their sections built again (else only forgotten: the level is going). */
    static void drop(boolean rebuild) {
        FireHeldLights.drop(rebuild);
    }
}
