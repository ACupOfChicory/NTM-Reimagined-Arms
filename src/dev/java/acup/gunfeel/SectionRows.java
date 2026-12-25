package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * The world's sections round the player, a row each, the same columns in every stand and version: whether the game sees the
 * section, whether it is built and with what layers, and the blocks and the fluid the client and the server have in it. What
 * is not drawn is then lost in one of three places: not sent, not built, not seen.
 */
final class SectionRows {
    static final String HEAD = "section\tseen\tbuilt\tlayers\tdirty\tclient blocks\tclient fluid\tserver blocks\tserver fluid";
    private static final int ROUND = 2;

    private SectionRows() {
    }

    /** On the client's thread; the server is only read. Sections with no block on either side are left out. */
    static List<String> rows() {
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        ViewArea area = (ViewArea) field(mc.levelRenderer, "viewArea");
        Set<Object> seen = new HashSet<>((java.util.Collection<?>) field(mc.levelRenderer, "visibleSections"));
        SectionPos eye = SectionPos.of(mc.player.blockPosition());
        List<String> out = new ArrayList<>(List.of(HEAD));
        for (int x = eye.x() - ROUND; x <= eye.x() + ROUND; x++) for (int z = eye.z() - ROUND; z <= eye.z() + ROUND; z++) {
            LevelChunkSection[] here = mc.level.getChunkSource().hasChunk(x, z) ? mc.level.getChunk(x, z).getSections() : null;
            // the way to a chunk that the server gives to other threads
            LevelChunkSection[] there = server != null && server.overworld().getChunkSource().getChunkForLighting(x, z) instanceof ChunkAccess chunk
                    ? chunk.getSections() : null;
            for (int k = 0; k < mc.level.getSectionsCount(); k++) {
                int[] client = count(here, k), held = count(there, k);
                if (client[0] <= 0 && held[0] <= 0) continue;
                int y = mc.level.getSectionYFromSectionIndex(k);
                SectionRenderDispatcher.RenderSection section = area == null ? null : at(area, new BlockPos(x << 4, y << 4, z << 4));
                out.add(x + " " + y + " " + z + "\t" + (section != null && seen.contains(section) ? "yes" : "no") + "\t" + built(section)
                        + "\t" + client[0] + "\t" + client[1] + "\t" + held[0] + "\t" + held[1]);
            }
        }
        return out;
    }

    // blocks but air, and those with a fluid; -1 when the side has no such chunk
    private static int[] count(LevelChunkSection[] sections, int k) {
        if (sections == null) return new int[] {-1, -1};
        int[] n = new int[2];
        if (!sections[k].hasOnlyAir()) for (int i = 0; i < 4096; i++) {
            var state = sections[k].getBlockState(i & 15, i >> 4 & 15, i >> 8);
            if (!state.isAir()) n[0]++;
            if (!state.getFluidState().isEmpty()) n[1]++;
        }
        return n;
    }

    private static SectionRenderDispatcher.RenderSection at(ViewArea area, BlockPos corner) {
        //? if >=26 {
        return area.getRenderSectionAt(corner);
        //?} else {
        /*for (var section : area.sections) if (section.getOrigin().equals(corner)) return section;
        return null;
        *///?}
    }

    private static String built(SectionRenderDispatcher.RenderSection section) {
        if (section == null) return "no section\t-\t-";
        StringBuilder layers = new StringBuilder();
        //? if >=26 {
        var mesh = section.getSectionMesh();
        if (mesh == net.minecraft.client.renderer.chunk.CompiledSectionMesh.UNCOMPILED) return "no\t-\t-";
        for (var layer : net.minecraft.client.renderer.chunk.ChunkSectionLayer.values()) if (!mesh.isEmpty(layer)) layers.append(layer).append(' ');
        String dirty = "-";
        //?} else {
        /*var mesh = section.getCompiled();
        if (mesh == SectionRenderDispatcher.CompiledSection.UNCOMPILED) return "no\t-\t" + section.isDirty();
        for (var layer : net.minecraft.client.renderer.RenderType.chunkBufferLayers()) if (!mesh.isEmpty(layer))
            layers.append(layer.toString().replaceAll("^RenderType\\[([a-z_]+).*", "$1")).append(' ');
        String dirty = "" + section.isDirty();
        *///?}
        return "yes\t" + (layers.isEmpty() ? "none" : layers.toString().trim()) + "\t" + dirty;
    }

    private static Object field(Object of, String name) {
        try {
            var field = of.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(of);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
