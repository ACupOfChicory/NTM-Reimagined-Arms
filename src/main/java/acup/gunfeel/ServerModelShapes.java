package acup.gunfeel;

import acup.gunfeel.compat.Compat;
import net.neoforged.fml.loading.FMLPaths;

/** A dedicated server goes by the block models of the game that wrote them down for it (ModelShapesFile). */
public final class ServerModelShapes {
    private ServerModelShapes() {
    }

    public static void start() {
        var file = FMLPaths.CONFIGDIR.get().resolve(ModelShapesFile.FILE);
        try {
            ModelShapesFile shapes = ModelShapesFile.read(file);
            if (shapes == null) {
                ModLog.LOGGER.info("No {}: bullets meet other mods' bars, cages and frames by their hitboxes (/gunfeel shapes in the game writes it)", ModelShapesFile.FILE);
                return;
            }
            PassableClip.drawnBy(state -> shapes.shape(PassableClip.key(state)));
            ModLog.LOGGER.info("Bullets go by the models of {} block states ({}, made with {}; here {})", shapes.states(), ModelShapesFile.FILE, shapes.madeWith, versions());
        } catch (java.io.IOException | RuntimeException e) {
            ModLog.LOGGER.warn("Could not read {}: bullets go by the hitboxes", ModelShapesFile.FILE, e);
        }
    }

    static String versions() {
        return "NTM Reimagined Arms " + Compat.modVersion() + ", NTM " + Compat.hbmVersion();
    }
}
