package acup.gunfeel;

import org.slf4j.Logger;

import com.hbm.render.item.weapon.sedna.ItemRenderWeaponBase;

// 1.21.1-de's copy of the shared GunFeel: only what the ported parts take from it yet (the logger, the gun drawn now).
// The client's hooks (init's events) and checkShot come back with the systems they call (ModelHitClient, ModelRecoil,
// WalkSprint, the arms, the HUD): the part that ports one puts its lines back here as the shared file has them; when
// all are back, this copy goes and the shared GunFeel is built (echo).
// Client-side state and hooks; loaded only on the client (see GunFeelMod).
public final class GunFeel {
    // the same as DebugLog.LOGGER; code a dedicated server runs takes that one (this class is client only)
    public static final Logger LOGGER = DebugLog.LOGGER;

    // Renderer drawing the first-person gun right now (null outside of it).
    public static ItemRenderWeaponBase current;
    public static boolean currentAkimbo;

    static void init() {
    }
}
