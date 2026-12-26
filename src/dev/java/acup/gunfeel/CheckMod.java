package acup.gunfeel;

import net.neoforged.fml.common.Mod;

/**
 * The checks' own entry, on both sides (src/dev: only the dev runs have it, the jar not): each check and bench of a
 * server registers itself if its run asked for it (-Dntmgunfeel.*), as GunFeelMod did for them while they were in the
 * jar. The client's part is CheckModClient.
 */
@Mod("ntmgunfeel")
public final class CheckMod {
    public CheckMod() {
        // the one line that tells a run its checks are in (they are not in the jar)
        org.slf4j.LoggerFactory.getLogger("NTM Reimagined Arms").info("NTM Reimagined Arms: checks and stands loaded (src/dev)");
        SettingsCheck.registerIfAsked();
        SettingsServerStand.registerIfAsked();
        BulletCheck.registerIfAsked();
        SpreadCheck.registerIfAsked();
        DamageCapCheck.registerIfAsked();
        HurtTableCheck.registerIfAsked();
        MobCheck.registerIfAsked();
        TurretCheck.registerIfAsked();
        HealCheck.registerIfAsked();
        MeleeCheck.registerIfAsked();
        BalanceCheck.registerIfAsked();
        SchemeCheck.registerIfAsked();
        GuardShotsCheck.registerIfAsked();
        MechanismCheck.registerIfAsked();
        WaterCheck.registerIfAsked();
        ExplosiveCheck.registerIfAsked();
        DoorSmokeCheck.registerIfAsked();
        CraterCheck.registerIfAsked();
        SlopeCheck.registerIfAsked();
        TurretBlastCheck.registerIfAsked();
        acup.gunfeel.ai.AiCheck.registerIfAsked();
        acup.gunfeel.ai.AiPackCheck.registerIfAsked();
        acup.gunfeel.ai.bench.AiBench.registerIfAsked();
    }
}
