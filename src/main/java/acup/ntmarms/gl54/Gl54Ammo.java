package acup.ntmarms.gl54;

import java.util.LinkedHashMap;
import java.util.Map;

import com.hbm.items.weapon.sedna.BulletConfig;
import com.hbm.items.weapon.sedna.mags.Magazine;
import com.hbm.items.weapon.sedna.mags.MagazineFullReload;

// The GL-54's ammunition: a kind of grenade (GrenadeType) per GrenadeKind, made once in the ammo menu's order, and the
// magazine of the gun: NTM's own, filled at once from the grenades in the inventory, as its rifles are.
public final class Gl54Ammo {
    public static final int CAPACITY = Gl54Hud.CAPACITY;
    private static Map<String, GrenadeType> types;

    private Gl54Ammo() {
    }

    private static synchronized Map<String, GrenadeType> types() {
        if (types == null) {
            Map<String, GrenadeType> m = new LinkedHashMap<>();
            for (GrenadeKind k : GrenadeKind.values()) m.put(k.key, new GrenadeType(k.key));
            types = m;
        }
        return types;
    }

    // the type of a kind or a grenade's key; the HE grenade for a key not known
    public static GrenadeType type(String kind) {
        GrenadeType t = types().get(kind);
        return t != null ? t : types().get(GrenadeKind.HE.key);
    }

    // the high-explosive grenade
    public static BulletConfig he() {
        return type(GrenadeKind.HE.key);
    }

    public static Magazine<BulletConfig> magazine() {
        return new MagazineFullReload(0, CAPACITY).addConfigs(types().values().toArray(new BulletConfig[0]));
    }
}
