package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.hbm.inventory.OreDictManager;
import com.hbm.inventory.OreDictManager.DictFrame;

import acup.gunfeel.compat.Feature;
import net.minecraft.item.Item;
import net.minecraft.item.crafting.IRecipe;
import net.minecraftforge.oredict.OreDictionary;
import net.minecraftforge.oredict.ShapedOreRecipe;

/**
 * The guns' recipes with the new mechanisms (server setting gunMechanismRecipes, GunMechanisms): a gun takes the
 * mechanism of its tier (RECIPES). 26.2 has two recipe files of each and a condition; here the mechanism is changed inside
 * NTM's own recipe while the setting is on and changed back when it goes off, at once and on both sides (a client
 * follows its server's setting). Tesla Cannon also has the balance's recipe (BalanceRecipes), with a mechanism of its own.
 */
public final class GunMechanismRecipes {
    private GunMechanismRecipes() {
    }

    /** a recipe's mechanism: NTM's material and the one it takes instead */
    public record Swap(String from, String to) {
    }

    /** NTM's recipes that take another mechanism: the mechanism is the gun's tier, as in NTM, on a ladder of eight by when
     *  the material can be had (steel, gunmetal, high-speed steel at tier 2; desh, ferrouranium, weapon steel at 4;
     *  technetium steel at 5; saturnite at 6). A gun takes the rung of its tier and its own material, a B-side the rung
     *  above its base gun's, never below its own tier. NTM has two recipes of the charge thrower (leather, rubber): both. */
    public static final Map<String, Swap> RECIPES = Map.ofEntries(
            Map.entry("gun_flaregun", new Swap("gun_metal", "steel")),
            Map.entry("gun_greasegun", new Swap("gun_metal", "steel")),
            Map.entry("gun_light_revolver", new Swap("gun_metal", "steel")),
            Map.entry("gun_maresleg", new Swap("gun_metal", "steel")),
            Map.entry("gun_charge_thrower", new Swap("gun_metal", "steel")),
            Map.entry("gun_am180", new Swap("gun_metal", "dura_steel")),
            Map.entry("gun_congolake", new Swap("gun_metal", "dura_steel")),
            Map.entry("gun_flamer", new Swap("gun_metal", "dura_steel")),
            Map.entry("gun_liberator", new Swap("gun_metal", "dura_steel")),
            Map.entry("gun_carbine", new Swap("gun_metal", "workers_alloy")),
            Map.entry("gun_heavy_revolver", new Swap("gun_metal", "workers_alloy")),
            Map.entry("gun_panzerschreck", new Swap("gun_metal", "workers_alloy")),
            Map.entry("gun_spas12", new Swap("gun_metal", "workers_alloy")),
            Map.entry("gun_uzi", new Swap("gun_metal", "workers_alloy")),
            Map.entry("gun_light_revolver_atlas", new Swap("weapon_steel", "workers_alloy")),
            Map.entry("gun_henry_lincoln", new Swap("weapon_steel", "workers_alloy")),
            Map.entry("gun_maresleg_akimbo", new Swap("weapon_steel", "workers_alloy")),
            Map.entry("gun_flamer_topaz", new Swap("weapon_steel", "workers_alloy")),
            Map.entry("gun_amat", new Swap("weapon_steel", "ferrouranium")),
            Map.entry("gun_autoshotgun", new Swap("weapon_steel", "ferrouranium")),
            Map.entry("gun_m2", new Swap("weapon_steel", "ferrouranium")),
            Map.entry("gun_quadro", new Swap("weapon_steel", "ferrouranium")),
            Map.entry("gun_uzi_akimbo", new Swap("weapon_steel", "ferrouranium")),
            Map.entry("gun_lag", new Swap("weapon_steel", "tc_alloy")),
            Map.entry("gun_minigun", new Swap("weapon_steel", "tc_alloy")),
            Map.entry("gun_missile_launcher", new Swap("weapon_steel", "tc_alloy")),
            Map.entry("gun_tesla_cannon", new Swap("weapon_steel", "tc_alloy")));

    /** the recipes the balance has too (BalanceRecipes) -> the mechanism of the balance's recipe (Tesla Cannon is tier 7
     *  with it: saturnite; NTM's recipe at tier 5 takes technetium steel) */
    public static final Map<String, String> BALANCE = Map.of("gun_tesla_cannon", "saturnite");

    public static boolean on() {
        return Feature.GUN_MECHANISMS.on() && ReaimTimes.flag("gunMechanismRecipes", true);
    }

    /** one mechanism in a recipe's live grid: what NTM has there and what it takes instead (the ore dictionary's lists) */
    private static final class Place {
        final Object[] grid;
        final int at;
        final List<?> ntm, ours;

        Place(Object[] grid, int at, List<?> ntm, List<?> ours) {
            this.grid = grid;
            this.at = at;
            this.ntm = ntm;
            this.ours = ours;
        }
    }

    private static final List<Place> PLACES = new ArrayList<>();
    private static boolean applied;

    /** NTM's recipes found and changed; once, after the balance's recipes were made (BalanceRecipes.init) */
    static synchronized void init() {
        if (!Feature.GUN_MECHANISMS.on()) return;
        RECIPES.forEach((name, swap) -> {
            Item gun = (Item) Item.itemRegistry.getObject("hbm:item." + name);
            if (gun == null) return;
            IRecipe balance = BalanceRecipes.ours(gun);
            if (balance != null) {
                // one of the two is in the list now: both are changed
                places(name, balance, swap.from(), BALANCE.get(name));
                places(name, BalanceRecipes.ntm(gun), swap.from(), swap.to());
                return;
            }
            List<IRecipe> all = BalanceRecipes.of(gun);
            // none: a pack took it away
            for (IRecipe r : all) places(name, r, swap.from(), swap.to());
        });
        sync();
    }

    private static void places(String name, IRecipe recipe, String from, String to) {
        List<?> ntm = mechanisms(from), ours = mechanisms(to);
        int found = 0;
        if (recipe instanceof ShapedOreRecipe r && !ours.isEmpty()) {
            Object[] grid = r.getInput();
            for (int i = 0; i < grid.length; i++) {
                // the recipe holds the dictionary's own list of the name
                if (grid[i] != ntm) continue;
                PLACES.add(new Place(grid, i, ntm, ours));
                found++;
            }
        }
        if (found == 0) BalanceGunsBase.LOGGER.warn("The guns' mechanisms: a recipe of {} has no {} mechanism to change for {}", name, from, to);
    }

    /** the ore dictionary's mechanisms of a material by its name in 26.2's tags */
    static List<?> mechanisms(String material) {
        DictFrame m = switch (material) {
            case "steel" -> OreDictManager.STEEL;
            case "gun_metal" -> OreDictManager.GUNMETAL;
            case "dura_steel" -> OreDictManager.DURA;
            case "workers_alloy" -> OreDictManager.DESH;
            case "ferrouranium" -> OreDictManager.FERRO;
            case "weapon_steel" -> OreDictManager.WEAPONSTEEL;
            case "tc_alloy" -> OreDictManager.TCALLOY;
            case "saturnite" -> OreDictManager.BIGMT;
            default -> throw new IllegalArgumentException(material);
        };
        return OreDictionary.getOres(m.mechanism());
    }

    /** the recipes as the setting has them; every tick, cheap when nothing changed */
    static synchronized void sync() {
        boolean want = on();
        if (want == applied) return;
        applied = want;
        for (Place p : PLACES) p.grid[p.at] = want ? p.ours : p.ntm;
    }
}
