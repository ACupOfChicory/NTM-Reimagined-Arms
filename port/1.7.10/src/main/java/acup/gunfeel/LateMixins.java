package acup.gunfeel;

import java.util.Collections;
import java.util.List;
import java.util.Set;

import com.gtnewhorizon.gtnhmixins.ILateMixinLoader;
import com.gtnewhorizon.gtnhmixins.LateMixin;

import cpw.mods.fml.relauncher.FMLLaunchHandler;

/**
 * The mixins into NTM ({@link MixinLists}): late ones (GTNHMixins, part of UniMixins), as NTM's jar is on the class path
 * only after Forge has found the mods.
 */
@LateMixin
public final class LateMixins implements ILateMixinLoader {
    @Override
    public String getMixinConfig() {
        return "mixins.ntmgunfeel.late.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedMods) {
        DebugLog.setup(GunFeelMod.dev());
        boolean client = FMLLaunchHandler.side().isClient();
        List<String> list = loadedMods.contains("hbm") ? MixinLists.of("late", client) : Collections.emptyList();
        GunFeel.LOGGER.info("Mixins into NTM ({}): {}", client ? "client" : "server", list);
        return list;
    }
}
