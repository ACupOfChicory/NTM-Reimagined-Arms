package acup.gunfeel.ai.client;

import acup.gunfeel.PosLong;
import acup.gunfeel.ai.AiCellsPayload;
import acup.gunfeel.ai.Dirs;
import acup.gunfeel.ai.SectionCells;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.minecraft.util.Vec3;

/**
 * Draws the cells /armsai debug sends (26.2's AiDebugClient): a square on the floor of each cell, its colour the best
 * cover it has (green: high and stops bullets, blue: high but only hides, yellow: low, grey: none), and a short bar at
 * the edge toward every covered direction, at the height it covers (red: stops bullets, white: only hides). Its client
 * tick asks DebugDraw for this view's shapes, the rooms' and the mobs'.
 */
public final class AiDebugClient {
    private AiDebugClient() {}

    private static AiCellsPayload cells;

    public static void init() {
        FMLCommonHandler.instance().bus().register(new Events());
    }

    public static final class Events {
        @SubscribeEvent
        public void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            DebugDraw.tick();
            draw();
            AiRoomsClient.draw();
            AiBotsClient.draw();
        }
    }

    public static void receive(AiCellsPayload p) {
        cells = p.count() == 0 ? null : p;
    }

    private static void draw() {
        AiCellsPayload p = cells;
        if (p == null) return;
        int ox = PosLong.blockX(p.origin()), oy = PosLong.blockY(p.origin()), oz = PosLong.blockZ(p.origin());
        byte[] off = p.offsets();
        for (int i = 0; i < p.count(); i++) {
            int x = ox + off[3 * i], y = oy + off[3 * i + 1], z = oz + off[3 * i + 2];
            int cover = p.cover()[i];
            int best = 0;
            boolean bestHard = false;
            for (int d = 0; d < 8; d++) {
                int h = SectionCells.height(cover, d);
                boolean hard = SectionCells.hard(cover, d);
                if (h > best || h == best && hard && !bestHard) {
                    best = h;
                    bestHard = hard;
                }
            }
            int fill = best == 2 ? (bestHard ? 0x6020C040 : 0x602060E0) : best == 1 ? 0x60E0C020 : 0x30808080;
            // water: light blue where it is waded, deep blue where it is swum
            if ((p.flags()[i] & SectionCells.WATER) != 0) fill = (p.flags()[i] & SectionCells.SWIM) != 0 ? 0x702040E0 : 0x6020C0C0;
            DebugDraw.floor(Vec3.createVectorHelper(x + 0.08, y + 0.02, z + 0.08), Vec3.createVectorHelper(x + 0.92, y + 0.03, z + 0.92), fill);
            for (int d = 0; d < 8; d++) {
                int h = SectionCells.height(cover, d);
                if (h == 0) continue;
                double at = h == 2 ? y + 1.5 : y + 0.5;
                double cx = x + 0.5, cz = z + 0.5;
                Vec3 a = Vec3.createVectorHelper(cx + Dirs.DX[d] * 0.3, at, cz + Dirs.DZ[d] * 0.3);
                Vec3 b = Vec3.createVectorHelper(cx + Dirs.DX[d] * 0.45, at, cz + Dirs.DZ[d] * 0.45);
                DebugDraw.line(a, b, SectionCells.hard(cover, d) ? 0xFFE03030 : 0xFFF0F0F0, 3F);
            }
        }
    }
}
