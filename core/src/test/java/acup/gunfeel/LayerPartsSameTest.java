package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** LayerParts against what NtmMeshHits, GpuModelHits and ModelPoseCapture had, word for word (their constants as they were) */
class LayerPartsSameTest {
    private static final String WOOL = "/wool", SHELL = "/shell", ARMOR = "/armor/draws/0";
    private static final String[] PATHS = { "", "textures/entity/sheep/sheep_wool.png", "textures/entity/sheep/sheep_wool_undercoat.png",
            "textures/entity/slime/slime.png", "textures/entity/slime/slime.png ", "textures/entity/slime/magmacube.png",
            "textures/atlas/armor_trims.png", "textures/atlas/blocks.png", "textures/misc/enchanted_glint_armor.png",
            "textures/entity/equipment/humanoid/armor_trims/coast.png", "textures/entity/glint", "atlas/textures/atlas/",
            "Textures/atlas/x", "textures/entity/sheep/sheep.png", "x/sheep_wool", "sheep_wool", "glin" };

    @Test
    void constants() {
        assertEquals(WOOL, HitFilters.WOOL);
        assertEquals(SHELL, LayerParts.SHELL);
        assertEquals(ARMOR, LayerParts.ARMOR);
        assertEquals(64, ModelBox.MAX_PART_NAME);
    }

    @Test
    void paths() {
        for (String path : PATHS) {
            assertEquals(path.contains("glint") || path.startsWith("textures/atlas/"), LayerParts.overArmor(path), path);
            assertEquals(path.contains("armor_trims"), LayerParts.trims(path), path);
            assertEquals(path.contains("/sheep_wool"), LayerParts.wool(path), path);
        }
        for (int i = 0; i < 8; i++) {
            boolean wool = (i & 1) != 0, shell = (i & 2) != 0, armor = (i & 4) != 0;
            assertEquals(wool ? WOOL : shell ? SHELL : armor ? ARMOR : "", LayerParts.suffix(wool, shell, armor));
        }
    }

    private static String oldSuffix(String path, float[] b) {
        String suffix = path.contains("/sheep_wool") ? WOOL : "";
        if (path.equals("textures/entity/slime/slime.png") && Math.abs(b[3] - b[0] - .5F) < 1e-6
                && Math.abs(b[4] - b[1] - .5F) < 1e-6 && Math.abs(b[5] - b[2] - .5F) < 1e-6) suffix = SHELL;
        return suffix;
    }

    @Test
    void flywheelSuffix() {
        var random = new Random(0x51e);
        float[] offs = { 0, 1e-7F, -1e-7F, 1e-6F, -1e-6F, 2e-6F, .01F, Float.NaN, Float.POSITIVE_INFINITY };
        for (int i = 0; i < 20000; i++) {
            String path = PATHS[random.nextInt(PATHS.length)];
            float[] b = new float[6];
            for (int a = 0; a < 3; a++) {
                b[a] = random.nextInt(3) == 0 ? -.25F : random.nextFloat() - .5F;
                b[a + 3] = b[a] + .5F + (random.nextInt(4) == 0 ? offs[random.nextInt(offs.length)] : 0);
            }
            if (random.nextInt(10) == 0) b[random.nextInt(6)] = Math.nextUp(b[random.nextInt(6)]);
            assertEquals(oldSuffix(path, b), LayerParts.suffix(path, b.clone()), path);
        }
    }

    private static String oldFit(String name) {
        if (name.length() > ModelBox.MAX_PART_NAME - 5) name = name.substring(name.length() - ModelBox.MAX_PART_NAME + 5);
        return name;
    }

    private static String oldLabel(String path) {
        if(path.length()<=48) return path;
        String leaf=path.substring(path.lastIndexOf('/')+1);
        if(leaf.length()>20) leaf=leaf.substring(leaf.length()-20);
        return path.substring(0,16)+"~"+Integer.toHexString(path.hashCode())+"/"+leaf;
    }

    @Test
    void names() {
        var random = new Random(0x1abe1);
        String letters = "ab/_.0Ж";
        for (int i = 0; i < 20000; i++) {
            int length = random.nextInt(130);
            var name = new StringBuilder();
            for (int c = 0; c < length; c++) name.append(letters.charAt(random.nextInt(letters.length())));
            String s = name.toString();
            assertEquals(oldFit(s), LayerParts.fit(s), s);
            assertEquals(oldLabel(s), LayerParts.label(s), s);
        }
    }
}
