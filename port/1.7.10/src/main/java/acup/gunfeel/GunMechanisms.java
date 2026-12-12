package acup.gunfeel;

import java.util.List;

import com.hbm.inventory.material.MaterialShapes;
import com.hbm.inventory.material.Mats;
import com.hbm.inventory.material.NTMMaterial;

import acup.gunfeel.compat.Feature;

/**
 * Five gun mechanisms NTM has the materials for but no item: steel, high-speed steel, desh, ferrouranium and technetium
 * steel. NTM 1.7.10 has one mechanism item (hbm:item.part_mechanism) with the material's number as its damage value, and
 * takes its kinds from the shapes a material lists: its creative tab, its ore names (gunMechanism&lt;material&gt;), by
 * which the casting mold finds what to cast. MixinMechanismAutogen adds the mechanism to these five before NTM registers
 * its ore names. NTM itself tints the one grey part in the material's colour and names it. The recipes that take them:
 * GunMechanismRecipes.
 */
public final class GunMechanisms {
    private GunMechanisms() {
    }

    // in the order of their tiers: steel and high-speed steel cast in the crucible (tier 2), desh and ferrouranium
    // (tier 4), technetium steel (tier 5)
    static List<NTMMaterial> materials() {
        return List.of(Mats.MAT_STEEL, Mats.MAT_DURA, Mats.MAT_DESH, Mats.MAT_FERRO, Mats.MAT_TCALLOY);
    }

    private static boolean added;

    /** before NTM's OreDictManager.registerOres: the five materials get the mechanism shape */
    public static void addShapes() {
        if (added || !Feature.GUN_MECHANISMS.on()) return;
        added = true;
        for (NTMMaterial mat : materials()) mat.autogen.add(MaterialShapes.MECHANISM);
    }
}
