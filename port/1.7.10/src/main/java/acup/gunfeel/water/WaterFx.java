package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.util.Vec3;
import net.minecraft.world.World;

/** Stub: what water gives off around bullets is the casings' and water's part. Off until it is here. */
public final class WaterFx {
    public static int flashHidden;

    private WaterFx() {
    }

    public static boolean on() {
        return false;
    }

    public static void traced(int id) {
    }

    public static void tracerEvent(World level, LiquidEvents.Hit h, @Nullable BulletConfig config) {
    }

    public static void tracerTick(World level, LiquidPath.Result r) {
    }

    public static boolean wetAt(World level, Vec3 p) {
        return false;
    }

    public static void fired(World level, Vec3 muzzle, Vec3 dir, @Nullable BulletConfig config) {
    }
}
