package acup.gunfeel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.hbm.blockentity.processing.StampingMachineBlockEntity;
import com.hbm.blocks.ModBlocks;
import com.hbm.client.render.HybridBlockEntityRenderState;
import com.hbm.client.render.PressRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * runCheckClient -PpressHead: a press's head is in the shape bullets meet (RenderedMesh) though NTM leaves it to
 * Flywheel, and goes down with the press: 0.875 of a block from the top of its stroke to the end. NTM's own state of the
 * same press must say Flywheel draws the head, or the check would pass without telling anything. Then every NTM block
 * whose renderer shares its parts with Flywheel this way: its shape can be read. Block entities of the client's alone,
 * in no world, so nothing ticks them. Lines "[presshead] ..." in the log.
 */
final class PressHeadCheck {
    static final boolean ENABLED = Boolean.getBoolean("ntmgunfeel.pressHead");
    private static final BlockPos AT = new BlockPos(8, 120, 8);
    // PressRenderer.STROKE
    private static final double STROKE = 0.875;
    private static int frames;

    private PressHeadCheck() {
    }

    // some frames first: Flywheel's world for the level is made as it is first drawn
    static void frame() {
        if (++frames < 60) return;
        press("machine_press", ModBlocks.MACHINE_PRESS.get());
        press("machine_epress", ModBlocks.MACHINE_EPRESS.get());
        shared();
        ClientSmoke.finish();
    }

    private static void press(String name, Block block) {
        if (!(make(block) instanceof StampingMachineBlockEntity be)) {
            ClientSmoke.check(false, "пресс: " + name + ": нет машины");
            return;
        }
        ClientSmoke.check(state(be) instanceof PressRenderer.State s && s.visualized, "пресс: " + name + ": плиту рисует Flywheel, проверка что-то значит");
        double[] up = head(be, 0), half = head(be, 0.5), down = head(be, 1);
        String seen = String.format(Locale.ROOT, "треугольников %.0f/%.0f/%.0f, низ %.4f/%.4f/%.4f", up[0], half[0], down[0], up[1], half[1], down[1]);
        ClientSmoke.check(up[0] > 0 && up[0] == half[0] && up[0] == down[0], "пресс: " + name + ": плита есть в форме для пуль: " + seen);
        ClientSmoke.check(Math.abs(up[1] - half[1] - STROKE / 2) < 1e-3 && Math.abs(up[1] - down[1] - STROKE) < 1e-3,
                "пресс: " + name + ": плита опускается вместе с прессом: " + seen);
    }

    // the drawn triangles and their lowest point, the press this far down
    private static double[] head(StampingMachineBlockEntity be, double down) {
        be.renderPress = be.lastPress = down * StampingMachineBlockEntity.MAX_PROGRESS;
        List<RenderedMesh.Tri> tris = RenderedMesh.of(be);
        double low = Double.POSITIVE_INFINITY;
        for (RenderedMesh.Tri t : tris) low = Math.min(low, Math.min(t.p()[1], Math.min(t.p()[4], t.p()[7])));
        return new double[] {tris.size(), low};
    }

    private static void shared() {
        Map<String, Integer> read = new TreeMap<>();
        List<String> failed = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if (!id.getNamespace().equals("hbm")) continue;
            try {
                BlockEntity be = make(block);
                if (be == null || !(state(be) instanceof HybridBlockEntityRenderState)) continue;
                int tris = RenderedMesh.of(be).size();
                if (RenderedMesh.stage(be) == null) failed.add(id.getPath());
                else read.put(id.getPath(), tris);
            } catch (Throwable t) {
                failed.add(id.getPath() + " (" + t + ")");
            }
        }
        GunFeel.LOGGER.info("[presshead] треугольников по машинам: {}", read);
        ClientSmoke.check(failed.isEmpty() && read.size() > 2, "пресс: машин с частями у Flywheel прочитано " + read.size() + ", не прочитаны: " + failed);
    }

    private static BlockEntity make(Block block) {
        BlockEntity be = block instanceof EntityBlock e ? e.newBlockEntity(AT, block.defaultBlockState()) : null;
        if (be != null) be.setLevel(Minecraft.getInstance().level);
        return be;
    }

    // NTM's state as the game takes it: null without a renderer
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockEntityRenderState state(BlockEntity be) {
        BlockEntityRenderer renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(be);
        if (renderer == null) return null;
        BlockEntityRenderState state = (BlockEntityRenderState) renderer.createRenderState();
        if (state instanceof HybridBlockEntityRenderState) renderer.extractRenderState(be, state, 1F, Vec3.ZERO, null);
        return state;
    }
}
