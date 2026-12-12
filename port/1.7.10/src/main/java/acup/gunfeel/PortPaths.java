package acup.gunfeel;

import java.nio.file.Path;
import java.nio.file.Paths;

import cpw.mods.fml.common.Loader;

/** The game's folders for core ({@link GameDirs}) on 1.7.10: Forge's config folder, and the working directory. */
public final class PortPaths implements GameDirs {
    @Override
    public Path config() {
        // the tests run without Forge: -Dntmgunfeel.config=<dir>
        String own = System.getProperty("ntmgunfeel.config");
        if (own != null) return Paths.get(own);
        java.io.File dir = null;
        try {
            dir = Loader.instance().getConfigDir();
        } catch (RuntimeException | LinkageError e) {
            // no Forge, or not up yet (an early mixin): the same folder by its name
        }
        return dir != null ? dir.toPath() : Paths.get("config");
    }

    @Override
    public Path game() {
        return Paths.get("").toAbsolutePath();
    }
}
