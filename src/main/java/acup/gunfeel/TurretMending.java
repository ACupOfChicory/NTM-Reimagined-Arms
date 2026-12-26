package acup.gunfeel;

import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.google.common.base.Suppliers;
import com.hbm.interfaces.LookOverlay;
import com.hbm.interfaces.RepairHandler;
import com.hbm.interfaces.ToolType;
import com.hbm.inventory.material.MaterialTagRegistry;
import com.hbm.inventory.recipes.ingredient.CountIngredient;
import com.hbm.items.tool.BlowtorchItem;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.util.TriState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * A hurt turret mended by anyone the way NTM's machines are: a blowtorch and plates of steel, a quarter at a time, once
 * it has not been hit for a while (TurretHealth.QUIET). The card at the crosshair says how much is left, what mends it
 * and how long to wait; from afar it smokes, then throws sparks.
 */
public final class TurretMending {
    private TurretMending() {
    }

    private static final Supplier<List<CountIngredient>> COST =
            Suppliers.memoize(() -> List.of(CountIngredient.of(MaterialTagRegistry.STEEL.plate(), TurretHealth.PLATES)));

    private static @Nullable TurretHealth hurt(BlockEntity turret) {
        TurretHealth health = TurretHits.health(turret);
        return health == null || !health.hurt() || !TurretHealth.mends(TurretHits.name(turret)) ? null : health;
    }

    public static List<CountIngredient> cost() {
        return COST.get();
    }

    /** it can be mended this moment */
    public static boolean mendable(BlockEntity turret) {
        TurretHealth health = turret.getLevel() == null ? null : hurt(turret);
        return health != null && health.mendable(turret.getLevel().getGameTime());
    }

    /** its plates are paid (RepairHandler.tryRepair) */
    public static void mend(BlockEntity turret) {
        if (!mendable(turret)) return;
        TurretHealth after = hurt(turret).mend();
        TurretWear.set(turret, new TurretWear(after.lost(), after.hitAt()));
    }

    public static boolean tool(Level level, @Nullable Player player, BlockPos pos, ToolType tool) {
        if (tool != ToolType.TORCH || player == null) return false;
        //? if >=26 {
        return RepairHandler.tryRepair(level, pos, player);
        //?} else {
        /*BlockPos core = Cells.core(level, pos, level.getBlockState(pos));
        return core != null && RepairHandler.tryRepairMultiblock(level, core, player);
        *///?}
    }

    static void register() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, TurretMending::torch);
    }

    // the turret's window would open before the torch is asked: not over a hurt one, mended now or not yet
    private static void torch(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getItemStack().getItem() instanceof BlowtorchItem)) return;
        BlockEntity turret = TurretHits.at(e.getLevel(), e.getPos());
        if (turret != null && hurt(turret) != null) e.setUseBlock(TriState.FALSE);
    }

    /** the card at the crosshair */
    public static void card(BlockEntity turret, LookOverlay card) {
        TurretHealth health = TurretHits.health(turret);
        if (health == null || !health.hurt()) return;
        title(card, turret.getBlockState().getBlock().getName());
        row(card, TurretHits.line(health), 0xFFFFFF);
        Level level = turret.getLevel();
        if (level == null || !TurretHealth.mends(TurretHits.name(turret))) return;
        for (CountIngredient plates : cost()) {
            ItemStack plate = plates.extractForCyclingDisplay(level.getGameTime(), 20);
            if (!plate.isEmpty()) row(card, Component.translatable("ntmgunfeel.turret.mend",
                    com.hbm.items.ModItems.BLOWTORCH.get().getName(new ItemStack(com.hbm.items.ModItems.BLOWTORCH.get())), plate.getHoverName(), plate.getCount()), 0xFFAA00);
        }
        int quiet = health.quiet(level.getGameTime());
        if (quiet > 0) row(card, Component.translatable("ntmgunfeel.turret.wait", (quiet + 19) / 20), 0xFF5555);
    }

    // NTM's yellow of a title and white of a line
    private static void title(LookOverlay card, Component text) {
        //? if >=26 {
        card.title(text);
        //?} else {
        /*card.title(text, 0xFFFF00, 0x404000);
        *///?}
    }

    private static void row(LookOverlay card, Component text, int rgb) {
        //? if >=26 {
        card.row(text, rgb);
        //?} else {
        /*card.line(text, rgb);
        *///?}
    }

    /** the client, every tick of a turret: under half it smokes, under a quarter it sparks too */
    public static void look(BlockEntity turret) {
        TurretHealth health = TurretHits.health(turret);
        Level level = turret.getLevel();
        if (health == null || level == null || health.look() == TurretHealth.Look.SOUND) return;
        TurretBody body = TurretHulls.body(level, turret);
        if (body == null) return;
        RandomSource random = level.getRandom();
        boolean sparks = health.look() == TurretHealth.Look.SPARKING;
        double x = (body.x0() + body.x1()) / 2, z = (body.z0() + body.z1()) / 2, half = (body.x1() - body.x0()) / 2;
        if (random.nextInt(sparks ? 3 : 6) == 0)
            level.addParticle(ParticleTypes.LARGE_SMOKE, x + (random.nextDouble() - 0.5) * half, body.y1() - 0.3, z + (random.nextDouble() - 0.5) * half, 0, 0.04, 0);
        if (sparks && random.nextInt(12) == 0)
            for (int i = 0; i < 4; i++)
                level.addParticle(ParticleTypes.ELECTRIC_SPARK, x + (random.nextDouble() * 2 - 1) * half, body.y0() + random.nextDouble() * (body.y1() - body.y0()),
                        z + (random.nextDouble() * 2 - 1) * half, (random.nextDouble() - 0.5) * 1.5, random.nextDouble(), (random.nextDouble() - 0.5) * 1.5);
    }
}
