package acup.gunfeel;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.projectile.EntityBulletBeamBase;
import com.hbm.items.weapon.sedna.DamageSourceSednaNoAttacker;
import com.hbm.util.DamageResistanceHandler;
import com.hbm.util.DamageResistanceHandler.DamageClass;

import acup.gunfeel.host.Body;
import acup.gunfeel.host.Hurts;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.DamageSource;

/**
 * 1.7.10's hurts for core (Hurts). A DamageSource has no tags and no registered type here: the tags are its own flags,
 * and its type is a plain string. A shot's string is its class's name ("physical", "laser", "fire"), words another mod
 * may use too, so they count for the sources of NTM's gun system alone (BulletConfig.getDamage's); the strings of NTM's
 * older sources (ModDamageSource) are told by themselves.
 */
final class HurtsPort implements Hurts {
    /** the classes of NTM's shots, as 26.2's keys */
    private static final Map<String, String> SHOTS = new HashMap<>();
    /** NTM's older sources that core asks about, as 26.2's keys */
    private static final Map<String, String> OLDER = new HashMap<>();

    static {
        for (DamageClass c : DamageClass.values()) {
            String name = c.name().toLowerCase(Locale.US);
            SHOTS.put(name, "hbm:" + name);
        }
        OLDER.put("revolverBullet", "hbm:revolver_bullet");
        OLDER.put("chopperBullet", "hbm:emplacer");
        OLDER.put("cmb", "hbm:combine");
        OLDER.put("tau", "hbm:tau");
        OLDER.put("tauBlast", "hbm:tau_blast");
        OLDER.put("shrapnel", "hbm:shrapnel");
        OLDER.put("plasma", "hbm:plasma");
        OLDER.put("laser", "hbm:laser");
        OLDER.put("microwave", "hbm:microwave");
        for (int i = 1; i <= 5; i++) OLDER.put("subAtomic" + i, "hbm:subatomic");
        OLDER.put("nuclearBlast", "hbm:nuclear_blast");
        OLDER.put("digamma", "hbm:digamma");
        OLDER.put("radiation", "hbm:radiation");
    }

    private static @Nullable String name(DamageSource s) {
        return (s instanceof DamageSourceSednaNoAttacker ? SHOTS : OLDER).get(s.damageType);
    }

    private static boolean shot(DamageSource s, String type) {
        return s instanceof DamageSourceSednaNoAttacker && type.equals(s.damageType);
    }

    @Override
    public boolean is(Object hurt, int what) {
        DamageSource s = (DamageSource) hurt;
        switch (what) {
            case BYPASSES_EFFECTS: return s.isDamageAbsolute();
            case FIRE: return s.isFireDamage();
            case FALL: return "fall".equals(s.damageType);
            case NTM_NUCLEAR_BLAST: return "nuclearBlast".equals(s.damageType);
            case NTM_DIGAMMA: return "digamma".equals(s.damageType);
            case NTM_RADIATION: return "radiation".equals(s.damageType);
            case NTM_FIRE: return shot(s, "fire");
            case NTM_ELECTRIC: return shot(s, "electric");
            case BYPASSES_INVULNERABILITY: return s.canHarmInCreative();
            default: throw new IllegalArgumentException("no question " + what);
        }
    }

    // getSourceOfDamage is the entity dealing it (26.2's direct entity: the bullet), getEntity the one behind it
    @Override
    public int directKind(Object hurt) {
        Entity direct = ((DamageSource) hurt).getSourceOfDamage();
        return (direct instanceof EntityLivingBase ? LIVING : 0) | (direct instanceof EntityBulletBeamBase ? NTM_BEAM : 0);
    }

    /** none with NTM's DAMAGE_COMPATIBILITY_MODE on: every hit is NTM's then (DamageMode) */
    @Override
    public @Nullable String ntmCategory(Object hurt) {
        return DamageMode.ours() ? DamageResistanceHandler.typeToCategory((DamageSource) hurt) : null;
    }

    /** null for a source that is not NTM's: 1.7.10 has no key for it */
    @Override
    public @Nullable String typeName(Object hurt) {
        return name((DamageSource) hurt);
    }

    @Override
    public @Nullable Body direct(Object hurt) {
        Entity e = ((DamageSource) hurt).getSourceOfDamage();
        return e == null ? null : EntityBody.of(e);
    }

    @Override
    public @Nullable Body cause(Object hurt) {
        Entity e = ((DamageSource) hurt).getEntity();
        return e == null ? null : EntityBody.of(e);
    }

    /** not NTM's plain blasts (EntityProcessorCross): they hurt with the game's own type, as on 26.2 */
    @Override
    public boolean ntmExplosion(Object hurt) {
        DamageSource s = (DamageSource) hurt;
        return s.isExplosion() && name(s) != null;
    }
}
