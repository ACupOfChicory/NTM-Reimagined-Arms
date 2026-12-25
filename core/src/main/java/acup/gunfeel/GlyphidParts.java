package acup.gunfeel;

/**
 * The names a glyphid's parts are known by (the head and limb profiles', a client's report): the ones of NTM's Flywheel
 * visual up to NEXT 1.0.3, a list of parts each with its model and an overlay. NEXT 1.0.5 keeps the models in one array
 * and the overlays in another, in the same order, the nuclear one's mini nuke last in both.
 */
public final class GlyphidParts {
    private static final int NUKE = 27;

    private GlyphidParts() {
    }

    /** the part's name by its path in the visual ("root/base/3"); any other path as it is */
    public static String name(String path) {
        boolean base = path.startsWith("root/base/");
        if (!base && !path.startsWith("root/layers/")) return path;
        String part = path.substring(path.lastIndexOf('/') + 1), layer = base ? "base" : "overlay";
        return part.equals(String.valueOf(NUKE)) ? "root/miniNuke/" + layer : "root/parts/" + part + "/" + layer;
    }
}
