package acup.gunfeel.compat;

import acup.gunfeel.BuildInfo;
import acup.gunfeel.host.HostVersions;
import cpw.mods.fml.common.Loader;
import cpw.mods.fml.common.ModContainer;

/** The versions on this game for core ({@link HostVersions}): the build's, and NTM's as Forge lists it. */
public final class PortVersions implements HostVersions {
    @Override
    public String mod() {
        return BuildInfo.VERSION;
    }

    @Override
    public String ntm() {
        try {
            ModContainer hbm = Loader.instance().getIndexedModList().get("hbm");
            return hbm == null ? "" : hbm.getVersion();
        } catch (RuntimeException | LinkageError e) {
            return ""; // no Forge (the tests), or it has not listed the mods yet
        }
    }
}
