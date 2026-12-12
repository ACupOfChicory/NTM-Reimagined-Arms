package acup.gunfeel;

import acup.gunfeel.ammo.client.RubberClient;
import acup.gunfeel.compat.Feature;
import acup.gunfeel.heat.client.OverheatClient;
import acup.gunfeel.hitmarker.client.HitMarkerClient;
import acup.gunfeel.shock.client.ShockClient;

/** Starts the HUD's systems on a client ({@link GunFeelMod}; 26.2: its constructor), each where its feature is on. */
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
