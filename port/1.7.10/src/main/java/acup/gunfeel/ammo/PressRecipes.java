package acup.gunfeel.ammo;

import static com.hbm.inventory.OreDictManager.ANY_SMOKELESS;
import static com.hbm.inventory.OreDictManager.LATEX;
import static com.hbm.inventory.OreDictManager.PB;
import static com.hbm.inventory.OreDictManager.RUBBER;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.hbm.inventory.RecipesCommon.AStack;
import com.hbm.inventory.RecipesCommon.ComparableStack;
import com.hbm.inventory.RecipesCommon.OreDictStack;
import com.hbm.inventory.recipes.AmmoPressRecipes.AmmoPressRecipe;
import com.hbm.items.ItemEnums.EnumCasingType;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;

import acup.gunfeel.shock.ShockAmmo;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;

/**
 * The mod's recipes of NTM's ammo press (26.2: data/ntmgunfeel/recipe/ammo_press). 1.7.10's press has a list of its own,
 * filled anew from NTM's defaults, the player's file or the server's (MixinPressRecipes): the mod's come after those,
 * alike on both sides, an item's only where the list has none for it yet (the player's own stay).
 */
public final class PressRecipes {
    private PressRecipes() {
    }

    /** the mod's recipes put at the end of NTM's list */
    public static void append(List<AmmoPressRecipe> list) {
        Set<Item> had = new HashSet<>();
        for (AmmoPressRecipe r : list) if (r.output != null) had.add(r.output.getItem());
        for (AmmoPressRecipe r : ours()) if (!had.contains(r.output.getItem())) list.add(r);
    }

    // every part's, in their order on the press
    private static List<AmmoPressRecipe> ours() {
        List<AmmoPressRecipe> out = new ArrayList<>();
        rounds(out);
        // GL-54: its grenades, then its magazines (bravo)
        return out;
    }

    // the nine cells, row by row
    private static void rounds(List<AmmoPressRecipe> out) {
        Item r556 = Duplex.itemR556(), r762 = Duplex.itemR762(), nuclear = NuclearBmg.item(), rubber = RubberSlug.item(), shock = ShockAmmo.item();
        if (r556 != null) out.add(column(r556, 16, PB.ingot(), 4, 4, EnumCasingType.SMALL_STEEL, 2));
        if (r762 != null) out.add(column(r762, 12, PB.ingot(), 4, 4, EnumCasingType.SMALL_STEEL, 2));
        if (nuclear != null) out.add(new AmmoPressRecipe(new ItemStack(nuclear),
                null, null, null,
                new ComparableStack(ModItems.nugget_am242, 2), new ComparableStack(ModItems.nugget_schrabidium), null,
                new ComparableStack(ModItems.ball_tatb, 2), casing(EnumCasingType.LARGE_STEEL, 1), null));
        if (rubber != null) {
            out.add(column(rubber, 6, LATEX.ingot(), 1, 1, EnumCasingType.SHOTSHELL, 1));
            out.add(column(rubber, 12, RUBBER.ingot(), 1, 1, EnumCasingType.SHOTSHELL, 1));
        }
        if (shock != null) out.add(new AmmoPressRecipe(new ItemStack(shock, 6),
                new ComparableStack(ModItems.circuit, 3, EnumCircuitType.CAPACITOR_TANTALIUM), new ComparableStack(ModItems.coil_gold), null,
                null, new OreDictStack(ANY_SMOKELESS.dust()), null,
                null, casing(EnumCasingType.BUCKSHOT_ADVANCED, 1), null));
    }

    // a bullet, the powder under it, the casing: the middle column, as NTM's rounds
    private static AmmoPressRecipe column(Item item, int count, String bullet, int bullets, int powder, EnumCasingType casing, int casings) {
        @Nullable AStack none = null;
        return new AmmoPressRecipe(new ItemStack(item, count),
                none, new OreDictStack(bullet, bullets), none,
                none, new OreDictStack(ANY_SMOKELESS.dust(), powder), none,
                none, casing(casing, casings), none);
    }

    private static ComparableStack casing(EnumCasingType type, int count) {
        return new ComparableStack(ModItems.casing, count, type);
    }
}
