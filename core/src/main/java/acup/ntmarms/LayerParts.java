package acup.ntmarms;

/**
 * Which layers a drawn model's hits are taken from and what their parts are called: the rendered way (26.2's
 * NtmMeshHits) and Flywheel's (GpuModelHits). Texture paths as the game names them.
 */
public final class LayerParts {
    /** a slime's outer shell (ModelBodyGeometry), the armor a layer draws over the mob (WornGear: its drawn size) */
    public static final String SHELL = "/shell", ARMOR = "/armor/draws/0";
    /**
     * what NTM draws on the head by models of its own (ArmorHeadRenderer: the gas masks, the goggles, the hats): their parts
     * are called "nose", "strap", "Cube", so the part of the body they cover is named after them
     */
    public static final String HEAD_GEAR = "/head" + ARMOR;

    private LayerParts() {
    }

    /** the armor's glint or trims drawn again over it: they add nothing to the armor */
    public static boolean overArmor(String path) {
        return path.contains("glint") || path.startsWith("textures/atlas/");
    }

    /** an armor trim's layer (Flywheel) */
    public static boolean trims(String path) {
        return path.contains("armor_trims");
    }

    public static boolean wool(String path) {
        return path.contains("/sheep_wool");
    }

    /** the rendered way: the wool's, the shell's, the armor's suffix, or none */
    public static String suffix(boolean wool, boolean shell, boolean armor) {
        return wool ? HitFilters.WOOL : shell ? SHELL : armor ? ARMOR : "";
    }

    /**
     * the rendered way: the texture a part is drawn with, by which its empty cubes are left out. {@code type}: its render
     * type's, null when the buffer it draws to is not the game's own (Iris's); {@code scope}: what the renderer
     * names for its main model, or the armor's layer for the piece; {@code drawn}: the custom draw's around it. null: not
     * known, the cubes are whole
     */
    public static <T> T texture(T type, boolean primary, T scope, T drawn) {
        return type != null ? type : primary || scope != null ? scope : drawn;
    }

    /** Flywheel's way: the wool's suffix, or the shell's for the slime's half-block cube ({@code b}: its bounds) */
    public static String suffix(String path, float[] b) {
        String suffix = path.contains("/sheep_wool") ? HitFilters.WOOL : "";
        if (path.equals("textures/entity/slime/slime.png") && Math.abs(b[3] - b[0] - .5F) < 1e-6
                && Math.abs(b[4] - b[1] - .5F) < 1e-6 && Math.abs(b[5] - b[2] - .5F) < 1e-6) suffix = SHELL;
        return suffix;
    }

    /** a part's name cut to fit with a suffix the sending adds: its end kept */
    public static String fit(String name) {
        if (name.length() > ModelBox.MAX_PART_NAME - 5) name = name.substring(name.length() - ModelBox.MAX_PART_NAME + 5);
        return name;
    }

    /** a model part's path as a part name: a long one is its start, its hash and its leaf's end */
    public static String label(String path) {
        if (path.length() <= 48) return path;
        String leaf = path.substring(path.lastIndexOf('/') + 1);
        if (leaf.length() > 20) leaf = leaf.substring(leaf.length() - 20);
        return path.substring(0, 16) + "~" + Integer.toHexString(path.hashCode()) + "/" + leaf;
    }
}
