package acup.ntmarms;

import acup.ntmarms.ammo.client.RubberClient;
import acup.ntmarms.compat.Feature;
import acup.ntmarms.heat.client.OverheatClient;
import acup.ntmarms.hitmarker.client.HitMarkerClient;
import acup.ntmarms.shock.client.ShockClient;

/** Starts the HUD's systems on a client ({@link NtmArmsMod}; 26.2: its constructor), each where its feature is on. */
final class HudClient {
    private HudClient() {
    }

    static void init() {
        HitMarkerClient.init();
        if (Feature.AMMO_CHOICE.on()) AmmoLockKey.register();
        if (Feature.SHOCK.on()) ShockClient.init();
        if (Feature.RUBBER_SLUG.on()) RubberClient.init();
        if (Feature.OVERHEAT.on()) OverheatClient.init();
    }
}
