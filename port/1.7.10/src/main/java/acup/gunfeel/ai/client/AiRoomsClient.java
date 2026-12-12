package acup.gunfeel.ai.client;

import acup.gunfeel.PosLong;
import acup.gunfeel.ai.AiBlockKinds;
import acup.gunfeel.ai.AiRoomsPayload;
import acup.gunfeel.ai.Dirs;
import net.minecraft.util.AxisAlignedBB;
import net.minecraft.util.Vec3;

/**
 * Draws what /armsai debug rooms sends: each room's floor in its own colour with its number, kind and size over its
 * middle; a way's cells orange (red with a door, bright blue over a sill: a window climbed through) with a frame; the cells beside a way yellow outside and pink inside;
 * stairs as white bars; windows as light blue panes in the wall (paler when glazed); cells under a roof that are no
 * building's as grey crosses; and, when asked for, the blocks of the rooms' shells by their kind (brown: the ground,
 * blue-grey: put there, green: someone lives there). 26.2's AiRoomsClient.
 */
public final class AiRoomsClient {
    private AiRoomsClient() {
    }

    private static AiRoomsPayload rooms;
    /** a room's colour by its number */
    static final int[] PALETTE = {0x4040A0FF, 0x4040D060, 0x40C060E0, 0x4030C8C8, 0x40E0A030, 0x408080FF, 0x4090D030, 0x40E070A0, 0x4060B0A0, 0x40B09060};
    static final int WAY = 0x80FF8020, DOOR = 0x80FF3030, SILL = 0x8030D0FF, OUT = 0x70FFE020, IN = 0x70FF70C0, STAIR = 0xFFF8F8F8, WILD = 0x90707070, WINDOW = 0x7040C8FF, GLAZED = 0x70B0E8FF;
    static final int[] KINDS = {0x50808080, 0x709A6030, 0x705878A0, 0x7030C050};

    public static void receive(AiRoomsPayload p) {
        rooms = p.count() == 0 && p.labels().isEmpty() ? null : p;
    }

    static void draw() {
        AiRoomsPayload p = rooms;
        if (p == null) return;
        int ox = PosLong.blockX(p.origin()), oy = PosLong.blockY(p.origin()), oz = PosLong.blockZ(p.origin());
        byte[] m = p.marks();
        for (int i = 0; i < m.length; i += AiRoomsPayload.MARK) {
            int x = ox + m[i], y = oy + m[i + 1], z = oz + m[i + 2], value = m[i + 4] & 0xFF;
            switch (m[i + 3]) {
                case AiRoomsPayload.ROOM -> floor(x, y, z, 0.04, PALETTE[value % PALETTE.length], 0.03);
                case AiRoomsPayload.WAY -> {
                    boolean door = (value & 1) != 0, sill = (value & 4) != 0;
                    floor(x, y, z, 0.02, door ? DOOR : sill ? SILL : WAY, 0.05);
                    int c = door ? 0xFFFF3030 : sill ? 0xFF30D0FF : 0xFFFF8020;
                    Vec3 a = Vec3.createVectorHelper(x + 0.05, y + 0.06, z + 0.05), b = Vec3.createVectorHelper(x + 0.95, y + 0.06, z + 0.05), cc = Vec3.createVectorHelper(x + 0.95, y + 0.06, z + 0.95),
                            d = Vec3.createVectorHelper(x + 0.05, y + 0.06, z + 0.95);
                    DebugDraw.line(a, b, c, 3F);
                    DebugDraw.line(b, cc, c, 3F);
                    DebugDraw.line(cc, d, c, 3F);
                    DebugDraw.line(d, a, c, 3F);
                    // a way out from under the roof: a mark standing in it
                    if ((value & 2) != 0) DebugDraw.line(Vec3.createVectorHelper(x + 0.5, y + 0.06, z + 0.5), Vec3.createVectorHelper(x + 0.5, y + 1.0, z + 0.5), c, 3F);
                }
                case AiRoomsPayload.BESIDE -> DebugDraw.fill(AxisAlignedBB.getBoundingBox(x + 0.25, y + 0.05, z + 0.25, x + 0.75, y + 0.2, z + 0.75), value == 0 ? OUT : IN);
                case AiRoomsPayload.STAIRS -> {
                    for (double t = 0.25; t < 1; t += 0.25) {
                        if (value == 0) DebugDraw.line(Vec3.createVectorHelper(x + 0.15, y + 0.08, z + t), Vec3.createVectorHelper(x + 0.85, y + 0.08, z + t), STAIR, 2F);
                        else DebugDraw.line(Vec3.createVectorHelper(x + 0.3, y + t * 1.6, z + 0.5), Vec3.createVectorHelper(x + 0.7, y + t * 1.6, z + 0.5), STAIR, 2F);
                    }
                }
                case AiRoomsPayload.WILD -> {
                    DebugDraw.line(Vec3.createVectorHelper(x + 0.25, y + 0.04, z + 0.25), Vec3.createVectorHelper(x + 0.75, y + 0.04, z + 0.75), WILD, 2F);
                    DebugDraw.line(Vec3.createVectorHelper(x + 0.75, y + 0.04, z + 0.25), Vec3.createVectorHelper(x + 0.25, y + 0.04, z + 0.75), WILD, 2F);
                }
                case AiRoomsPayload.WINDOW -> {
                    // a pane across the wall's block, facing the room
                    int dir = value & 7;
                    boolean alongX = Dirs.DX[dir] == 0;
                    double t = 0.42;
                    AxisAlignedBB box = alongX ? AxisAlignedBB.getBoundingBox(x + 0.05, y + 0.05, z + t, x + 0.95, y + 0.95, z + 1 - t) : AxisAlignedBB.getBoundingBox(x + t, y + 0.05, z + 0.05, x + 1 - t, y + 0.95, z + 0.95);
                    DebugDraw.fill(box, (value & 8) != 0 ? GLAZED : WINDOW);
                }
                case AiRoomsPayload.WALL -> {
                    if (value != AiBlockKinds.NEUTRAL && value < KINDS.length) DebugDraw.stroke(AxisAlignedBB.getBoundingBox(x + 0.3, y + 0.3, z + 0.3, x + 0.7, y + 0.7, z + 0.7).expand(0.21, 0.21, 0.21), KINDS[value] | 0xFF000000, 2F);
                }
                case AiRoomsPayload.TERRAIN -> {
                    // red where one sees nowhere, green where one sees far
                    float open = Math.min(1F, (value & 31) * 4 / 96F);
                    int fill = 0x50000000 | (int) (0xE0 * (1 - open)) << 16 | (int) (0xD0 * open) << 8 | 0x30;
                    DebugDraw.floor(Vec3.createVectorHelper(x + 0.1, y + 0.12, z + 0.1), Vec3.createVectorHelper(x + 3.9, y + 0.13, z + 3.9), fill);
                    int what = value >> 5 & 3;
                    if (what != AiRoomsPayload.FLAT) {
                        int c = what == AiRoomsPayload.HIGH ? 0xFFFFFFFF : what == AiRoomsPayload.HOLLOW ? 0xFF202060 : 0xFF30A0FF;
                        Vec3 a = Vec3.createVectorHelper(x + 0.3, y + 0.16, z + 0.3), b = Vec3.createVectorHelper(x + 3.7, y + 0.16, z + 0.3), cc = Vec3.createVectorHelper(x + 3.7, y + 0.16, z + 3.7),
                                d = Vec3.createVectorHelper(x + 0.3, y + 0.16, z + 3.7);
                        DebugDraw.line(a, b, c, 3F);
                        DebugDraw.line(b, cc, c, 3F);
                        DebugDraw.line(cc, d, c, 3F);
                        DebugDraw.line(d, a, c, 3F);
                    }
                    if ((value & 128) != 0) {
                        DebugDraw.line(Vec3.createVectorHelper(x + 1.2, y + 0.16, z + 2), Vec3.createVectorHelper(x + 2.8, y + 0.16, z + 2), 0xFF20A020, 3F);
                        DebugDraw.line(Vec3.createVectorHelper(x + 2, y + 0.16, z + 1.2), Vec3.createVectorHelper(x + 2, y + 0.16, z + 2.8), 0xFF20A020, 3F);
                    }
                }
                default -> {
                }
            }
        }
        for (AiRoomsPayload.Label l : p.labels()) DebugDraw.textOverBlock(l.text(), PosLong.blockX(l.at()), PosLong.blockY(l.at()), PosLong.blockZ(l.at()), 0, l.colour(), 0.5F);
    }

    private static void floor(int x, int y, int z, double inset, int colour, double up) {
        DebugDraw.floor(Vec3.createVectorHelper(x + inset, y + up, z + inset), Vec3.createVectorHelper(x + 1 - inset, y + up + 0.01, z + 1 - inset), colour);
    }
}
