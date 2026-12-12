package acup.gunfeel.water;

import acup.gunfeel.host.WorldView;
import acup.gunfeel.host.Worlds;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.world.World;

// A level's water for the water's bits (WaterBit), and where their new bits and rings go (WaterFx's particles,
// WaterRings) and the rest of what core's effects make and ask (WaterSplash): one, the client thread's, pointed at a
// level for a call only (with(), point(), done()).
final class WaterLevelView implements WaterView, WaterFxSink {
    private static final WaterLevelView VIEW = new WaterLevelView();

    private World level;

    private WaterLevelView() {
    }

    // pointed at the level for a tick (done() lets it go)
    static WaterLevelView with(World level) {
        VIEW.level = level;
        return VIEW;
    }

    static void done() {
        VIEW.level = null;
    }

    // pointed at a level for a call of core's water effects (WaterFx), the one it pointed at before given back to put
    // back after it (a call made while a bit ticks keeps that bit's level)
    static World point(World level) {
        World was = VIEW.level;
        VIEW.level = level;
        return was;
    }

    // the one view and sink, for core's effects (WaterFx.SPLASH)
    static WaterLevelView view() {
        return VIEW;
    }

    // core's view of the level, the one the whole mod has (forgotten as the level goes: LevelEvents)
    static WorldView world(World level) {
        return Worlds.of(level);
    }

    @Override
    public boolean wet(int x, int y, int z) {
        return WaterSurface.wet(level, x, y, z);
    }

    @Override
    public boolean falling(int x, int y, int z) {
        return WaterSurface.falling(level, x, y, z);
    }

    @Override
    public float fluidHeight(int x, int y, int z) {
        return WaterSurface.height(level, x, y, z);
    }

    @Override
    public boolean blocksMotion(int x, int y, int z) {
        return level.getBlock(x, y, z).getMaterial().blocksMovement();
    }

    @Override
    public Surface surface(double x, double y, double z) {
        return WaterSurface.at(level, x, y, z, false);
    }

    @Override
    public boolean top(int bx, int bz, double y, int below) {
        return WaterSurface.top(level, bx, bz, y, below) != null;
    }

    @Override
    public Column column(double x, double y, double z) {
        return WaterSurface.at(level, x, y, z);
    }

    @Override
    public boolean crumbles(int x, int y, int z) {
        Material m = level.getBlock(x, y, z).getMaterial();
        return m != Material.air && !m.isLiquid();
    }

    // 1.7.10 has no fast splash (26.2's entity.player.splash.high_speed): its plain one, lower; and no sound of a
    // bubble that pops: none
    @Override
    public void sound(Sound sound, double x, double y, double z, float volume, float pitch) {
        String name = switch (sound) {
            case SPLASH_HIGH -> "game.player.swim.splash";
            case BOBBER -> "random.splash";
            case SPLASH -> "game.neutral.swim.splash";
            case POP -> null;
            case EXTINGUISH -> "random.fizz";
            case EXPLODE -> "random.explode";
        };
        if (name != null) level.playSound(x, y, z, name, volume, sound == Sound.SPLASH_HIGH ? pitch * 0.8F : pitch, false);
    }

    @Override
    public void smoke(double x, double y, double z, double vx, double vy, double vz) {
        level.spawnParticle("smoke", x, y, z, vx, vy, vz);
    }

    @Override
    public void crumb(int bx, int by, int bz, double x, double y, double z, double vx, double vy, double vz) {
        level.spawnParticle("blockcrack_" + Block.getIdFromBlock(level.getBlock(bx, by, bz)) + "_" + level.getBlockMetadata(bx, by, bz), x, y, z, vx, vy, vz);
    }

    @Override
    public void push(double x, double y, double z, double power, boolean incendiary) {
        SunkBullets.blast(x, y, z, power, incendiary);
    }

    @Override
    public WaterBit bit(WaterBit.Kind kind, double x, double y, double z, double vx, double vy, double vz, double life, double size, float alpha) {
        return WaterFx.spawn(level, kind, x, y, z, vx, vy, vz, life, size, alpha);
    }

    @Override
    public void ring(double x, double y, double z, double delay, double life, double s0, double s1, float a, boolean adv) {
        WaterRings.add(x, y, z, delay, life, s0, s1, a, adv);
    }

    @Override
    public int scaled(int n) {
        return WaterFx.scaled(n);
    }
}
