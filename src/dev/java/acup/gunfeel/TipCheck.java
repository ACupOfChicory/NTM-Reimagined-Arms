package acup.gunfeel;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

import com.hbm.items.weapon.sedna.GunBaseNTItem;

import net.minecraft.world.item.ItemStack;

// What a gun's tooltip promises (BalanceTips) against what the same gun then takes, after HurtTableCheck's table on the same
// server: NTM's own shots at a bare player and at one in four sets, a new gun and a worn out one. PASS or FAIL a line, in
// tips.tsv beside the table.
final class TipCheck {
    private TipCheck() {
    }

    private static final List<String> OUT = new ArrayList<>();
    private static int fails;
    private static HurtTips.Press told;

    /** how many failed; the lines go beside {@code table} */
    static int write(String table) throws java.io.IOException {
        Files.write(Path.of(table).resolveSibling("tips.tsv"), OUT, StandardCharsets.UTF_8);
        OUT.forEach(System.out::println);
        return fails;
    }

    private static void check(String what, boolean ok, String got) {
        if (!ok) fails++;
        OUT.add((ok ? "PASS\t" : "FAIL\t") + what + "\t" + got);
    }

    static void plan(List<Runnable> steps) {
        steps.add(() -> HurtTableCheck.keys(Map.of("balance", "arms", "balance.door", "true")));
        for (String kit : List.of("bare", "iron", "t51", "rpa", "dns")) {
            for (String gun : List.of("greasegun.p9_fmj", "g3.r556_ap", "spas12.g12", "laser_pistol.capacitor", "congolake.g40_he"))
                shot(steps, HurtTableCheck.kit(kit), gun, "", stack -> {
                });
            shot(steps, HurtTableCheck.kit(kit), "greasegun.p9_fmj", ", worn out", stack ->
                    GunBaseNTItem.setWear(stack, 0, ((GunBaseNTItem) stack.getItem()).getConfig(stack, 0).getDurability(stack)));
        }
        steps.add(() -> HurtTableCheck.keys(Map.of("balance", "ntm")));
        steps.add(() -> check("at ntm no tooltip is changed", !BalanceTips.instead(), "changed " + BalanceTips.instead()));
    }

    /** NTM spreads a worn out gun's rounds: one that took nothing went by, and the next is shot, this many in all */
    private static final int TRIES = 4;
    private static int missed;
    private static boolean hit;

    private static void shot(List<Runnable> steps, HurtTableCheck.Kit kit, String name, String state, Consumer<ItemStack> made) {
        HurtTableCheck.Gun gun = HurtTableCheck.GUNS.stream().filter(g -> g.name().equals(name)).findFirst().orElseThrow();
        steps.add(() -> {
            missed = 0;
            hit = false;
            SuitCheck.wear(HurtTableCheck.target, kit, true);
            SuitCheck.fresh(kit);
        });
        rest(steps, 3);
        int tries = state.isEmpty() ? 1 : TRIES;
        for (int i = 1; i <= tries; i++) {
            boolean last = i == tries;
            steps.add(() -> {
                if (hit) return;
                SuitCheck.fresh(kit);
                HurtTableCheck.shoot(gun, made);
                var presses = BalanceTips.presses(HurtTableCheck.gunner.getMainHandItem(), HurtTableCheck.target);
                told = presses.isEmpty() ? null : presses.getFirst();
            });
            rest(steps, 6);
            steps.add(() -> {
                if (hit) return;
                float lost = 100F - HurtTableCheck.target.getHealth();
                hit = lost > 0;
                if (!hit && !last) {
                    missed++;
                    return;
                }
                check(name + state + " on " + kit.name(), told != null && told.me() > 0 && Math.abs(told.me() - lost) <= 0.02 * told.me() + 0.001,
                        told == null ? "nothing told" : String.format(Locale.ROOT, "told %.4f (bare %.3f), took %.4f, went by before it: %d", told.me(), told.bare(), lost, missed));
            });
            rest(steps, 20);
        }
    }

    private static void rest(List<Runnable> steps, int ticks) {
        for (int i = 0; i < ticks; i++) steps.add(() -> {
        });
    }
}
