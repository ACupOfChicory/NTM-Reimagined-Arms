package acup.ntmarms;

import net.neoforged.fml.common.Mod;

/** 1.21.1's entry of the server's checks (src/dev, never in the jar), as the shared CheckMod is 26.2's. */
@Mod("ntmarms")
public final class CheckMod {
    public CheckMod() {
        acup.ntmarms.ai.AiPackCheck.registerIfAsked();
        HurtTableCheck.registerIfAsked();
        TurretCheck.registerIfAsked();
        MobCheck.registerIfAsked();
        HealCheck.registerIfAsked();
        MeleeCheck.registerIfAsked();
        GuardShotsCheck.registerIfAsked();
        SlopeCheck.registerIfAsked();
        MobHitsCheck.registerIfAsked();
        TurretBlastCheck.registerIfAsked();
    }
}
