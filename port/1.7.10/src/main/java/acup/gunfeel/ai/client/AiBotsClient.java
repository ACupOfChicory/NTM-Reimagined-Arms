package acup.gunfeel.ai.client;

import acup.gunfeel.PosLong;
import acup.gunfeel.ai.AiBotsPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;

/**
 * Draws what /armsai debug says the AI mobs round the player have in mind (26.2's AiBotsClient): a few lines of text
 * over each (what it does, with its rounds and health; whom it knows of and how; what it decided and why), a yellow
 * line from its eyes to where it watches, its path in blue, its cover cell in green and its peek in cyan.
 */
public final class AiBotsClient {
    private AiBotsClient() {}

    private static AiBotsPayload bots;
    /** the text's lines, top down: what it does, whom it knows of, what it decided */
    private static final int[] COLOURS = {0xFFFFE080, 0xFFF0F0F0, 0xFF90D8FF};

    public static void receive(AiBotsPayload p) {
        bots = p.bots().isEmpty() ? null : p;
    }

    static void draw() {
        AiBotsPayload p = bots;
        Minecraft mc = Minecraft.getMinecraft();
        if (p == null || mc.theWorld == null) return;
        for (AiBotsPayload.Bot b : p.bots()) {
            Entity e = mc.theWorld.getEntityByID(b.entity());
            if (e != null) {
                // the lines over a mob count up from the lowest
                String[] lines = b.text().split("\n");
                for (int i = 0; i < lines.length; i++)
                    DebugDraw.textOverMob(e, lines.length - 1 - i, lines[i], COLOURS[Math.min(i, COLOURS.length - 1)], 0.6F);
                if (!Double.isNaN(b.wx())) DebugDraw.line(Vec3.createVectorHelper(e.posX, e.boundingBox.minY + e.getEyeHeight(), e.posZ),
                        Vec3.createVectorHelper(b.wx(), b.wy(), b.wz()), 0xC0F0D020, 2F);
            }
            long[] path = b.path();
            for (int i = 1; i < path.length; i++) DebugDraw.line(centre(path[i - 1]), centre(path[i]), 0xC03070F0, 2F);
            if (b.spot() != Long.MIN_VALUE) box(b.spot(), 0x6020C040);
            if (b.peek() != Long.MIN_VALUE && b.peek() != b.spot()) box(b.peek(), 0x6020C0C0);
        }
    }

    private static Vec3 centre(long cell) {
        return Vec3.createVectorHelper(PosLong.blockX(cell) + 0.5, PosLong.blockY(cell) + 0.1, PosLong.blockZ(cell) + 0.5);
    }

    private static void box(long cell, int colour) {
        int x = PosLong.blockX(cell), y = PosLong.blockY(cell), z = PosLong.blockZ(cell);
        DebugDraw.fill(AxisAlignedBB.getBoundingBox(x + 0.2, y, z + 0.2, x + 0.8, y + 0.15, z + 0.8), colour);
    }
}
