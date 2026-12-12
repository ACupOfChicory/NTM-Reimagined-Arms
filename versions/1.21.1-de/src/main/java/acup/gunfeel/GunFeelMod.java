package acup.gunfeel;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

// 1.21.1-de: the mod's entry until the shared GunFeelMod is ported (versions/1.21.1-de/pending-echo.txt): the systems
// are not built on this node yet, so nothing is started; the jar loads and says so.
@Mod("ntmgunfeel")
public final class GunFeelMod {
    public GunFeelMod(ModContainer container) {
        org.slf4j.LoggerFactory.getLogger("NTM Reimagined Arms").info("NTM Reimagined Arms {} on 1.21.1: the port's base, no system ported yet",
                container.getModInfo().getVersion());
    }
}
