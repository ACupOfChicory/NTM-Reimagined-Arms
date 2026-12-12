package acup.gunfeel.water;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

/** Stub: how a round behaves in water comes with the server's water; nothing is wet until then (WaterPath). */
public final class WaterClasses {
    private WaterClasses() {
    }

    public static WaterClass of(@Nullable BulletConfig c) {
        return WaterClass.PISTOL;
    }

    public static WaterClass.@Nullable Expansion expansion(@Nullable BulletConfig c) {
        return null;
    }

    public static WaterClass.Fuze fuze(@Nullable BulletConfig c) {
        return WaterClass.Fuze.NONE;
    }
}
