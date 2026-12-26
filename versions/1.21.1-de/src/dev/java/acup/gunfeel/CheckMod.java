package acup.gunfeel;

import net.neoforged.fml.common.Mod;

/** 1.21.1's entry of the checks on the server (src/dev, never in the jar), as the shared CheckMod is 26.2's. */
@Mod("ntmgunfeel")
public final class CheckMod {
    public CheckMod() {
        SlopeCheck.registerIfAsked();
    }
}
