package acup.ntmarms.gl54;

import com.hbm.items.weapon.sedna.BulletConfig;

// NTM's "ammunition" of the GL-54: a BulletConfig per kind of grenade (GrenadeKind), made once (Gl54Ammo). Its item is the
// grenade's own, so the gun, the ammo menu and NTM's ammo bags find it as any other gun's round. Every kind flies as the HE
// grenade; what it does where it bursts is its kind's (FragBurst, GasGrenades).
public final class GrenadeType extends BulletConfig {
    // the kind's key
    public final String kind;

    GrenadeType(String kind) {
        this.kind = kind;
        this.ammoItem = () -> Gl54Items.GRENADES.get(kind).get();
        Gl54Grenade.apply(this);
        // a fragment kind's armour piercing (AP airburst: NTM's 5.56 AP), on the config for whatever reads it
        var spec = acup.ntmarms.gl54.frag.FragSpec.of(grenade());
        if (spec != null && spec.armourPiercing()) setThresholdNegation(spec.threshold()).setArmorPiercing(spec.piercing());
    }

    public GrenadeKind grenade() {
        return GrenadeKind.of(kind);
    }
}
