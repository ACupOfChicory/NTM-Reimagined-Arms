package acup.gunfeel;

import static com.hbm.inventory.OreDictManager.ANY_BISMOIDBRONZE;
import static com.hbm.inventory.OreDictManager.ANY_HARDPLASTIC;
import static com.hbm.inventory.OreDictManager.ANY_PLASTIC;
import static com.hbm.inventory.OreDictManager.ANY_RESISTANTALLOY;
import static com.hbm.inventory.OreDictManager.BIGMT;
import static com.hbm.inventory.OreDictManager.CMB;
import static com.hbm.inventory.OreDictManager.DURA;
import static com.hbm.inventory.OreDictManager.STEEL;
import static com.hbm.inventory.OreDictManager.WEAPONSTEEL;

import java.util.ArrayList;
import java.util.List;

import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.OreDictManager.DictFrame;
import com.hbm.items.ModItems;
import com.hbm.items.machine.ItemCircuit.EnumCircuitType;
import com.hbm.items.weapon.sedna.factory.GunFactory.EnumModSpecial;

import acup.gunfeel.compat.Feature;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraftforge.oredict.ShapedOreRecipe;

/**
 * The balance's recipes (server setting balanceRecipes): the diesel suit's helmet, chestplate and leggings, the T-51
 * chestplate, leggings and boots (the helmet's basic circuit, so the set is tier 3 work as a whole), Med-X, Tesla Cannon,
 * Lasrifle and Tau. 26.2 has two recipe files of each and a condition. 1.7.10 has one list of recipes and no reload: ours
 * stands in the very place of NTM's while the setting is on and NTM's comes back when it goes off, at once and on both
 * sides (a client follows its server's setting). A recipe of NTM's that a pack took away gets none of ours.
 */
public final class BalanceRecipes {
    private BalanceRecipes() {
    }

    public static boolean on() {
        return Feature.BALANCE.on() && ReaimTimes.flag("balanceRecipes", true);
    }

    /** one thing's two recipes */
    private static final class Pair {
        final IRecipe ntm, ours;

        Pair(IRecipe ntm, IRecipe ours) {
            this.ntm = ntm;
            this.ours = ours;
        }
    }

    private static final List<Pair> PAIRS = new ArrayList<>();
    private static boolean applied;

    /** NTM's recipes found, ours made and put in; once, after NTM registered its own (its pre-init) */
    static synchronized void init() {
        ItemStack wool = new ItemStack(Blocks.wool, 1, 14);
        ItemStack basic = DictFrame.fromOne(ModItems.circuit, EnumCircuitType.BASIC), quantum = DictFrame.fromOne(ModItems.circuit, EnumCircuitType.QUANTUM);
        Item plate = ModItems.plate_armor_titanium;
        pair(ModItems.dieselsuit_helmet, "W W", "W W", "SCS", 'W', wool, 'S', STEEL.ingot(), 'C', basic);
        pair(ModItems.dieselsuit_plate, "WHW", "CDC", "SHS", 'W', wool, 'S', STEEL.ingot(), 'C', basic, 'D', ModBlocks.machine_diesel, 'H', DURA.plateCast());
        pair(ModItems.dieselsuit_legs, "MHM", "S S", "WHW", 'W', wool, 'S', STEEL.ingot(), 'M', ModItems.motor, 'H', DURA.plateCast());
        pair(ModItems.t51_plate, "MPM", "TBT", "PCP", 'M', ModItems.motor, 'P', plate, 'T', ModItems.gas_empty, 'B', ModItems.titanium_plate, 'C', basic);
        pair(ModItems.t51_legs, "MPM", "PBP", "PCP", 'M', ModItems.motor, 'P', plate, 'B', ModItems.titanium_legs, 'C', basic);
        pair(ModItems.t51_boots, "PCP", "PBP", 'P', plate, 'B', ModItems.titanium_boots, 'C', basic);
        pair(ModItems.syringe_metal_medx, " N ", "PSP", " N ", 'N', Items.quartz, 'P', ModItems.plate_polymer, 'S', ModItems.syringe_metal_empty);
        pair(ModItems.gun_tau, "PRD", "PTT", "GMS", 'P', ModItems.plate_dineutronium, 'R', BIGMT.lightReceiver(), 'D', quantum,
                'T', ModItems.coil_magnetized_tungsten, 'G', ANY_HARDPLASTIC.grip(), 'M', BIGMT.mechanism(), 'S', ANY_HARDPLASTIC.stock());
        pair(ModItems.gun_lasrifle, "DLC", "BRS", "MG ", 'D', ModItems.crystal_schraranium,
                'L', DictFrame.fromOne(ModItems.weapon_mod_special, EnumModSpecial.SCOPE), 'C', quantum, 'B', ANY_BISMOIDBRONZE.lightBarrel(),
                'R', ANY_BISMOIDBRONZE.lightReceiver(), 'S', ANY_HARDPLASTIC.stock(), 'M', BIGMT.mechanism(), 'G', ANY_HARDPLASTIC.grip());
        // NTM's mechanism, weapon steel's: GunMechanismRecipes puts saturnite's in its place
        pair(ModItems.gun_tesla_cannon, "PCP", "BRB", "MGE", 'P', CMB.plateWelded(), 'C', ModItems.coil_copper, 'B', ANY_RESISTANTALLOY.heavyBarrel(),
                'R', ANY_RESISTANTALLOY.heavyReceiver(), 'M', WEAPONSTEEL.mechanism(), 'G', ANY_PLASTIC.grip(), 'E', quantum);
        sync();
    }

    private static void pair(Item out, Object... recipe) {
        List<IRecipe> ntm = of(out);
        if (ntm.isEmpty()) {
            BalanceGunsBase.LOGGER.warn("The balance's recipes: NTM has no recipe of {} to change", out.getUnlocalizedName());
            return;
        }
        PAIRS.add(new Pair(ntm.get(0), new ShapedOreRecipe(out, recipe)));
    }

    /** the shaped recipes there are of {@code out} */
    @SuppressWarnings("unchecked")
    static List<IRecipe> of(Item out) {
        List<IRecipe> found = new ArrayList<>();
        for (IRecipe r : (List<IRecipe>) CraftingManager.getInstance().getRecipeList()) {
            if (!(r instanceof ShapedOreRecipe) && !(r instanceof ShapedRecipes)) continue;
            ItemStack made = r.getRecipeOutput();
            if (made != null && made.getItem() == out) found.add(r);
        }
        return found;
    }

    /** the balance's recipe of {@code out}, in the list or not; null for none */
    static synchronized IRecipe ours(Item out) {
        for (Pair p : PAIRS) if (p.ours.getRecipeOutput().getItem() == out) return p.ours;
        return null;
    }

    /** NTM's recipe of {@code out} that ours stands for; null for none */
    static synchronized IRecipe ntm(Item out) {
        for (Pair p : PAIRS) if (p.ours.getRecipeOutput().getItem() == out) return p.ntm;
        return null;
    }

    /** the list as the setting has it; every tick, cheap when nothing changed */
    static synchronized void sync() {
        boolean want = on();
        if (want == applied) return;
        applied = want;
        for (Pair p : PAIRS) if (want) replace(p.ntm, p.ours); else replace(p.ours, p.ntm);
    }

    @SuppressWarnings("unchecked")
    private static void replace(IRecipe from, IRecipe to) {
        List<IRecipe> all = CraftingManager.getInstance().getRecipeList();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i) != from) continue;
            all.set(i, to);
            return;
        }
    }
}
