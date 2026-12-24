package acup.gunfeel.compat;

import org.jspecify.annotations.Nullable;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;

// 1.21.1 only: DE's version and the tested range for Compat. On 26.2 HbmMixinPlugin gives them; the node's mixin configs
// have none for NTM, so here the mod does as it is made. Nothing is turned off for a DE outside the range, only said.
public final class NodeVersions {
    private NodeVersions() {
    }

    public static void read(ModContainer own) {
        set(ModList.get().getModContainerById(Compat.HBM_ID).map(m -> m.getModInfo().getVersion().toString()).orElse(null),
                own.getModInfo().getModProperties().get("ntmTested"));
    }

    static void set(@Nullable String hbm, @Nullable Object tested) {
        String range = tested == null ? "" : tested.toString();
        Compat.setVersions(hbm, range, hbm == null || CompatRange.inRange(hbm, range));
    }
}
