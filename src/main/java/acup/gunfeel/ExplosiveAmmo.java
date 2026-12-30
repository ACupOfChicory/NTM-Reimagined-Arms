package acup.gunfeel;

import com.hbm.items.weapon.sedna.BulletConfig;
import net.minecraft.core.registries.BuiltInRegistries;

/** Семейство определяется боеприпасом, а не стартовой скоростью снаряда. */
public final class ExplosiveAmmo {
    private ExplosiveAmmo() {}
    public static boolean heavy(BulletConfig config) {
        if(config==null || config.ammoItem==null || config.onImpact==null)return false;
        var key=BuiltInRegistries.ITEM.getKey(config.ammoItem.get());
        return key.getNamespace().equals("hbm") && ExplosiveRule.heavyPath(key.getPath());
    }
    /** an explosive cartridge of a shotgun or a rifle, no launcher's round */
    static boolean cartridge(BulletConfig config) {
        if(config==null || config.ammoItem==null || config.onImpact==null)return false;
        var key=BuiltInRegistries.ITEM.getKey(config.ammoItem.get());
        return key.getNamespace().equals("hbm") && ExplosiveRule.cartridgePath(key.getPath());
    }
    /** a rocket (Panzerschreck, Stinger, Quadro, the missile launcher), not a 40 mm shell */
    public static boolean rocket(BulletConfig config) {
        if(!heavy(config))return false;
        return ExplosiveRule.rocketPath(BuiltInRegistries.ITEM.getKey(config.ammoItem.get()).getPath());
    }
    // the Jeremy turret's 240 mm shells (hbm:ammo_shell, ammo_shell_*): fast, but drawn by NTM as a model, not a tracer
    public static boolean shell(BulletConfig config) {
        if(config==null || config.ammoItem==null)return false;
        var key=BuiltInRegistries.ITEM.getKey(config.ammoItem.get());
        return key.getNamespace().equals("hbm") && ExplosiveRule.shellPath(key.getPath());
    }
    /** the round leaves a scorch on a block, not a hole: it blows up or burns there */
    static boolean scorches(BulletConfig config) {
        if(config.onImpact==null)return false;
        if(config.ammoItem==null)return true;
        var key=BuiltInRegistries.ITEM.getKey(config.ammoItem.get());
        return !(key.getNamespace().equals("hbm") && ExplosiveRule.creatureOnlyPath(key.getPath()));
    }
    static float holeScale(BulletConfig config) { return heavy(config)?1.5F:1F; }
}
