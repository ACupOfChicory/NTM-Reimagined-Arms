package acup.ntmarms;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.hbm.items.weapon.sedna.BulletConfig;

import net.minecraft.core.registries.BuiltInRegistries;

/**
 * NTM's rounds for the stands, by the names of NTM's own fields. Not by their place in BulletConfig.configs: that is the
 * order NTM makes them in, and it changes with its versions (since 1.0.5 a hand grenade's fragments, bomblets and laser
 * come first), nor by the ammo item alone: the Shredder's and the incendiary 5.56 mm rounds share the plain ones'.
 */
final class StandRound {
    private static final String[] IN = {"grenade.GrenadeFillingItem", "sedna.factory.GunFactory", "sedna.factory.XFactoryBlackPowder",
            "sedna.factory.XFactory357", "sedna.factory.XFactory44", "sedna.factory.XFactory9mm", "sedna.factory.XFactory12ga",
            "sedna.factory.XFactory40mm", "sedna.factory.XFactory762mm", "sedna.factory.XFactory22lr", "sedna.factory.XFactoryFlamer",
            "sedna.factory.XFactoryRocket", "sedna.factory.XFactory556mm", "sedna.factory.XFactory50", "sedna.factory.XFactoryEnergy",
            "sedna.factory.XFactoryAccelerator", "sedna.factory.XFactoryCatapult", "sedna.factory.XFactory75Bolt",
            "sedna.factory.XFactoryFolly", "sedna.factory.XFactoryTurret", "sedna.factory.XFactoryWarhead", "sedna.factory.XFactoryPile",
            "sedna.factory.XFactoryNPC", "sedna.factory.XFactory10ga", "sedna.factory.XFactory35800", "sedna.factory.XFactory45",
            "sedna.factory.XFactoryTool", "sedna.factory.XFactoryDrill", "sedna.factory.XFactoryPA"};

    private static @Nullable Map<String, BulletConfig> byName;
    private static @Nullable Map<BulletConfig, String> names;

    private StandRound() {
    }

    /** {@code "XFactory9mm.p9_fmj"}, {@code "XFactoryRocket.rocket_rpzb[0]"}: NTM's field, or an error: a stand fires no other instead. */
    static BulletConfig of(String name) {
        read();
        BulletConfig c = byName.get(name);
        if (c == null) throw new IllegalStateException("NTM has no round " + name);
        return c;
    }

    /**
     * The round NTM names after this ammo ("g12", "r762_he"; with or without "ammo_standard_"), the panzerschreck's for a
     * rocket; null: none is named so.
     */
    static @Nullable BulletConfig ammo(String ammo) {
        read();
        String a = ammo.startsWith("ammo_standard_") ? ammo.substring("ammo_standard_".length()) : ammo;
        BulletConfig found = null;
        for (var e : byName.entrySet()) {
            String field = e.getKey().substring(e.getKey().indexOf('.') + 1);
            if (!(a.startsWith("rocket_") ? field.startsWith("rocket_rpzb[") : field.equals(a)) || !("ammo_standard_" + a).equals(item(e.getValue()))) continue;
            if (found != null) throw new IllegalStateException("NTM names two rounds " + a);
            found = e.getValue();
        }
        return found;
    }

    /** What NTM calls it, for the stand's report. */
    static String name(@Nullable BulletConfig c) {
        if (c == null) return "none";
        read();
        String n = names.get(c);
        return n != null ? n : "unnamed round " + c.id + " of " + item(c);
    }

    /** The path of its ammo's item, null: it has none. */
    static @Nullable String item(BulletConfig c) {
        try {
            return c.ammoItem == null ? null : BuiltInRegistries.ITEM.getKey(c.ammoItem.get()).getPath();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static void read() {
        if (byName != null) return;
        Map<String, BulletConfig> out = new LinkedHashMap<>();
        for (String in : IN) {
            Class<?> type;
            try {
                type = Class.forName("com.hbm.items.weapon." + in, true, BulletConfig.class.getClassLoader());
            } catch (ClassNotFoundException e) {
                continue; // of another NTM
            }
            for (Field f : type.getFields()) {
                if (!Modifier.isStatic(f.getModifiers())) continue;
                try {
                    String name = type.getSimpleName() + "." + f.getName();
                    if (f.getType() == BulletConfig.class && f.get(null) instanceof BulletConfig c) out.put(name, c);
                    else if (f.getType() == BulletConfig[].class && f.get(null) instanceof BulletConfig[] all)
                        for (int i = 0; i < all.length; i++) if (all[i] != null) out.put(name + "[" + i + "]", all[i]);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        if (out.isEmpty()) throw new IllegalStateException("NTM has not made its rounds yet");
        Map<BulletConfig, String> back = new IdentityHashMap<>();
        out.forEach((name, c) -> back.putIfAbsent(c, name));
        names = back;
        byName = out;
    }
}
