package acup.gunfeel.smoke.client;

import java.util.List;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import acup.gunfeel.host.render.ParamsWriter;
import acup.gunfeel.host.render.RenderPort;
import acup.gunfeel.smoke.SmokeCloud;
import acup.gunfeel.smoke.SmokeGrid;

/**
 * A frame of the smoke's raymarch, what it marches: the drawn clouds' boxes, the groups of them marched as one smoke
 * (far to near), the part of the screen they can colour, and the march's parameters (SmokeInfo, smoke_info.glsl)
 * written into the version's params buffer. How the march is put into the frame (the depth copies, the vanilla chain's
 * layers, the passes) is the version's (26.2: SmokeRender).
 */
public final class SmokeMarch {
    /**
     * SmokeInfo's bytes: the matrix, four vec4 and the inverse of the projection times the view, then per cloud
     * ({@link SmokeAtlasSlots#SLOTS} of them) {@link #CLOUD_VEC4} vec4: origin, box min, box max, colour, its atlas's
     * marked bricks (SmokeAtlasTexels.bricks); then per group (as many at most) two: its box's min and max. Clouds[] in
     * smoke_info.glsl must be SLOTS * CLOUD_VEC4 long, Groups[] SLOTS * 2 (SmokeShaderLinkTest checks)
     */
    public static final int CLOUD_VEC4 = 5;
    public static final int INFO_SIZE = 64 + 16 * 4 + 64 + SmokeAtlasSlots.SLOTS * CLOUD_VEC4 * 16 + SmokeAtlasSlots.SLOTS * 2 * 16;
    /** every brick marked (the stands' no-bricks: the march reads the atlas at every step, as before the bricks) */
    private static final int ALL_BRICKS = (1 << SmokeAtlasTexels.BITS) - 1;
    /** The noise is laid from a world point on a lattice this many blocks apart (the shader's PERIOD is 0.9 of it). */
    public static final int ANCHOR = 1000;
    /** Boxes this near each other are one group: the far to near order of two boxes side by side can be wrong. */
    static final double MEET = 1.0;

    /** What the version knows of the frame, for SmokeInfo: set before {@link #write}. */
    public static final class Frame {
        /** the level's view rotation (the camera at 0) */
        public Matrix4fc view;
        /** depth pixels per smoke pixel across and up */
        public float depthAcross, depthUp;
        /** depth goes 0..1 (else -1..1) */
        public boolean zeroToOne;
        /** the noise's time, the partial tick */
        public float seconds, partial;
        public int maxSteps;
        public float stepLength;
        /** the camera in a cloud's box: the march coarser, laid over the frame upscaled by depth */
        public boolean lowInside;
        /** the smoke in front of glass marched only where it ends before the glass (smokeEndsBefore) */
        public boolean front;
        /** the light let through at which a ray stops */
        public float through;
        /** the stands only: every brick of the atlas marked, the march reading it at every step */
        public boolean allBricks;
        public double camX, camY, camZ;
        /** the level's projection times the view, or null (nausea, a portal: the identity in its place) */
        public Matrix4fc projView;
        // the frame's geometry, kept from frame to frame (prepare): the clouds' boxes, the groups far to near (each its
        // members' places in the slots, from start[g], len[g] long), the clouds in that order, the groups' boxes
        private double[][] boxes = new double[0][];
        private final Groups groups = new Groups();
        private SmokeAtlasSlots.Slot[] order = new SmokeAtlasSlots.Slot[0];
        private int orders;
    }

    /**
     * The groups of boxes (see {@link #groups}) worked out into kept arrays: count of them, far to near, each one's boxes
     * at members[start[g]] .. members[start[g] + len[g] - 1] in the order given, its box in union[g].
     */
    static final class Groups {
        int count;
        int[] start = new int[0], len = new int[0], members = new int[0];
        double[][] union = new double[0][];
        // scratch: the roots, each box's group as first seen, the unsorted groups' places, length, box and distance
        private int[] root = new int[0], slot = new int[0], of = new int[0], at = new int[0], fill = new int[0], lenU = new int[0],
                byFar = new int[0], membersU = new int[0];
        private double[] far = new double[0];
        private double[][] unionU = new double[0][];

        private void room(int n) {
            if (root.length >= n) return;
            root = new int[n];
            slot = new int[n];
            of = new int[n];
            at = new int[n];
            fill = new int[n];
            lenU = new int[n];
            byFar = new int[n];
            membersU = new int[n];
            far = new double[n];
            start = new int[n];
            len = new int[n];
            members = new int[n];
            unionU = new double[n][6];
            union = new double[n][6];
        }

        void of(double[][] boxes, int n, double cx, double cy, double cz) {
            room(n);
            for (int i = 0; i < n; i++) root[i] = i;
            for (int i = 0; i < n; i++) for (int j = i + 1; j < n; j++) if (meet(boxes[i], boxes[j])) {
                int a = find(root, i), b = find(root, j);
                if (a != b) root[Math.max(a, b)] = Math.min(a, b);
            }
            // the groups as their first box comes, each one's boxes in the order given
            int groups = 0;
            for (int i = 0; i < n; i++) slot[i] = -1;
            for (int i = 0; i < n; i++) {
                int r = find(root, i);
                if (slot[r] < 0) {
                    slot[r] = groups;
                    lenU[groups++] = 0;
                }
                of[i] = slot[r];
                lenU[of[i]]++;
            }
            for (int g = 0, first = 0; g < groups; g++) {
                at[g] = first;
                fill[g] = 0;
                first += lenU[g];
            }
            for (int i = 0; i < n; i++) membersU[at[of[i]] + fill[of[i]]++] = i;
            for (int g = 0; g < groups; g++) {
                double[] u = union(boxes, membersU, at[g], lenU[g], unionU[g]);
                double x = (u[0] + u[3]) * 0.5 - cx, y = (u[1] + u[4]) * 0.5 - cy, z = (u[2] + u[5]) * 0.5 - cz;
                far[g] = x * x + y * y + z * z;
            }
            // far to near, stable (as Arrays.sort of the groups by -far)
            for (int g = 0; g < groups; g++) {
                int key = g, k = g - 1;
                while (k >= 0 && Double.compare(-far[byFar[k]], -far[key]) > 0) {
                    byFar[k + 1] = byFar[k];
                    k--;
                }
                byFar[k + 1] = key;
            }
            for (int k = 0, first = 0; k < groups; k++) {
                int g = byFar[k];
                start[k] = first;
                len[k] = lenU[g];
                System.arraycopy(membersU, at[g], members, first, lenU[g]);
                System.arraycopy(unionU[g], 0, union[k], 0, 6);
                first += lenU[g];
            }
            count = groups;
        }
    }

    // the render thread's scratch for cameraInBox, screenRect and info: one at a time
    private static final int[] CELLS = new int[6], GRID = new int[6];
    private static final double[] BOX = new double[6];
    private static final Vector4f CORNER = new Vector4f();

    // SmokeInfo's two matrices, kept: a new one each frame chosen of two (new Matrix4f(pv).invert() : new Matrix4f())
    // and written by JOML's get(ByteBuffer) crashed the JDK 25's C2 compiling it (LoadNode::can_split_through_phi_base,
    // 25.0.1 and 25.0.4.1; SmokeRender's own lines before the port did it as well: render-step3.md, "C2")
    private static final Matrix4f VIEW = new Matrix4f(), INVERSE = new Matrix4f();

    private SmokeMarch() {
    }

    /**
     * SmokeInfo of the drawn clouds in view ({@code slots}) into a params buffer mapped for it; the groups' number back
     * (the march draws 36 vertices a group).
     */
    public static int write(RenderPort port, int params, Frame f, List<SmokeAtlasSlots.Slot> slots) {
        prepare(f, slots, f.camX, f.camY, f.camZ);
        return write(port, params, f);
    }

    /** The frame's geometry (groups, order, the groups' boxes), before the version reads its clocks; the boxes' array kept between frames. */
    public static void prepare(Frame f, List<SmokeAtlasSlots.Slot> slots, double cx, double cy, double cz) {
        // the clouds whose boxes meet go in one group, marched as one smoke; the groups far to near, each over the
        // ones behind it
        int n = slots.size();
        if (f.boxes.length < n) {
            f.boxes = new double[n][6];
            f.order = new SmokeAtlasSlots.Slot[n];
        }
        for (int i = 0; i < n; i++) worldBox(slots.get(i).cloud(), f.boxes[i]);
        Groups g = f.groups;
        g.of(f.boxes, n, cx, cy, cz);
        f.orders = 0;
        for (int k = 0; k < g.count; k++) for (int m = 0; m < g.len[k]; m++) f.order[f.orders++] = slots.get(g.members[g.start[k] + m]);
    }

    /** SmokeInfo of a frame {@link #prepare}d, after the clocks are read; the groups' number back. */
    public static int write(RenderPort port, int params, Frame f) {
        ParamsWriter b = port.map(params, INFO_SIZE);
        try {
            info(b, f);
        } catch (Throwable t) {
            b.abort();
            throw t;
        }
        b.done();
        return f.groups.count;
    }

    private static void info(ParamsWriter b, Frame f) {
        Groups groups = f.groups;
        b.mat4(VIEW.set(f.view));
        b.vec4(f.depthAcross, f.zeroToOne ? 1F : 0F, f.seconds, f.maxSteps);
        b.vec4(1F / SmokeAtlasSlots.WIDTH, 1F / SmokeAtlasSlots.HEIGHT, f.partial, f.stepLength);
        b.vec4(groups.count, f.lowInside ? 1F : 0F, f.depthUp, f.front ? 1F : 0F);
        b.vec4((float) (Math.floor(f.camX / ANCHOR) * ANCHOR - f.camX), (float) (Math.floor(f.camY / ANCHOR) * ANCHOR - f.camY),
                (float) (Math.floor(f.camZ / ANCHOR) * ANCHOR - f.camZ), f.through);
        b.mat4(f.projView != null ? INVERSE.set(f.projView).invert() : INVERSE.identity());
        for (int i = 0; i < SmokeAtlasSlots.SLOTS; i++) {
            if (i >= f.orders) {
                for (int k = 0; k < CLOUD_VEC4; k++) b.vec4(0F, 0F, 0F, 0F);
                continue;
            }
            SmokeAtlasSlots.Slot s = f.order[i];
            SmokeCloud c = s.cloud();
            int[] cells = cells(c, CELLS);
            b.vec4((float) (c.baseX() - f.camX), (float) (c.baseY() - f.camY), (float) (c.baseZ() - f.camZ), s.index());
            b.vec4(cells[0], cells[1], cells[2], c.kind().look());
            b.vec4(cells[3], cells[4], cells[5], 0F);
            int rgb = c.kind().rgb();
            b.vec4((rgb >> 16 & 255) / 255F, (rgb >> 8 & 255) / 255F, (rgb & 255) / 255F, 1F);
            // whole numbers below 2^24, so a float holds them as they are
            int[] bricks = s.bricks();
            if (f.allBricks) b.vec4(ALL_BRICKS, ALL_BRICKS, ALL_BRICKS, ALL_BRICKS);
            else b.vec4(bricks[0], bricks[1], bricks[2], bricks[3]);
        }
        for (int i = 0, first = 0; i < SmokeAtlasSlots.SLOTS; i++) {
            if (i >= groups.count) {
                b.vec4(0F, 0F, 0F, 0F);
                b.vec4(0F, 0F, 0F, 0F);
                continue;
            }
            double[] u = groups.union[i];
            b.vec4((float) (u[0] - f.camX), (float) (u[1] - f.camY), (float) (u[2] - f.camZ), first);
            b.vec4((float) (u[3] - f.camX), (float) (u[4] - f.camY), (float) (u[5] - f.camZ), groups.len[i]);
            first += groups.len[i];
        }
    }

    /** whether the camera is in one of the drawn clouds' boxes */
    public static boolean cameraInBox(List<SmokeAtlasSlots.Slot> slots, double cx, double cy, double cz) {
        for (int i = 0, n = slots.size(); i < n; i++) {
            double[] b = worldBox(slots.get(i).cloud(), BOX);
            if (cx >= b[0] && cx <= b[3] && cy >= b[1] && cy <= b[4] && cz >= b[2] && cz <= b[5]) return true;
        }
        return false;
    }

    /**
     * The part of the screen the drawn clouds' boxes can colour: their corners through {@code pv}, widened by two of the
     * march's pixels and one more (its texels are filtered over their neighbours). x, y from the bottom left, width,
     * height in the screen's pixels; null: all of it, when a corner is at or behind the eye or the part is most of the
     * screen anyway.
     */
    public static int[] screenRect(List<SmokeAtlasSlots.Slot> slots, Matrix4f pv, double cx, double cy, double cz, int width, int height, int div) {
        return screenRect(slots, pv, cx, cy, cz, width, height, div, new int[4]);
    }

    /** {@link #screenRect} into {@code out} (4 long): out, or null */
    public static int[] screenRect(List<SmokeAtlasSlots.Slot> slots, Matrix4f pv, double cx, double cy, double cz, int width, int height, int div,
            int[] out) {
        float lx = Float.MAX_VALUE, ly = Float.MAX_VALUE, hx = -Float.MAX_VALUE, hy = -Float.MAX_VALUE;
        Vector4f v = CORNER;
        for (int i = 0, n = slots.size(); i < n; i++) {
            double[] b = worldBox(slots.get(i).cloud(), BOX);
            for (int k = 0; k < 8; k++) {
                v.set((float) ((k & 1) == 0 ? b[0] - cx : b[3] - cx), (float) ((k & 2) == 0 ? b[1] - cy : b[4] - cy),
                        (float) ((k & 4) == 0 ? b[2] - cz : b[5] - cz), 1F);
                pv.transform(v);
                if (!(v.w > 0.05F)) return null;
                float x = v.x / v.w, y = v.y / v.w;
                lx = Math.min(lx, x);
                hx = Math.max(hx, x);
                ly = Math.min(ly, y);
                hy = Math.max(hy, y);
            }
        }
        int pad = 2 * div + 2;
        int x0 = clampPx((lx * 0.5F + 0.5F) * width - pad, width), x1 = clampPx((hx * 0.5F + 0.5F) * width + pad + 1, width);
        int y0 = clampPx((ly * 0.5F + 0.5F) * height - pad, height), y1 = clampPx((hy * 0.5F + 0.5F) * height + pad + 1, height);
        if (x1 <= x0 || y1 <= y0 || (long) (x1 - x0) * (y1 - y0) > (long) width * height * 9 / 10) return null;
        out[0] = x0;
        out[1] = y0;
        out[2] = x1 - x0;
        out[3] = y1 - y0;
        return out;
    }

    private static int clampPx(float v, int size) {
        return (int) Math.max(0F, Math.min(size, Math.floor(v)));
    }

    /**
     * How far a copy of rect reaches from the bottom left corner. Always from 0, 0: the OpenGL backend (GlCommandEncoder)
     * hands copyTextureToTexture's width and height to glBlitNamedFramebuffer as the far corner, not the size, so a copy
     * from x, y took the part between (x, y) and (width, height) there and left rect itself as an earlier frame had it
     * (Vulkan copies the size). From 0 both read the same.
     */
    public static int[] copyCorner(int[] rect, int width, int height) {
        return copyCorner(rect, width, height, new int[2]);
    }

    /** {@link #copyCorner} into {@code out} (2 long) */
    public static int[] copyCorner(int[] rect, int width, int height, int[] out) {
        out[0] = rect == null ? width : Math.min(width, rect[0] + rect[2]);
        out[1] = rect == null ? height : Math.min(height, rect[1] + rect[3]);
        return out;
    }

    // the cells the shader marches a cloud through: one around the occupied box, which the edge cells fade out into and
    // the cloud grows into; min x, y, z and max x, y, z in the grid's cells
    static int[] cells(SmokeCloud c) {
        return cells(c, new int[6]);
    }

    /** {@link #cells(SmokeCloud)} into {@code out} (6 long) */
    static int[] cells(SmokeCloud c, int[] out) {
        int[] box = c.grid.box(GRID);
        int a0 = box[0], a1 = box[1], a2 = box[2], b0 = box[3], b1 = box[4], b2 = box[5];
        out[0] = Math.max(-1, a0 - 1);
        out[1] = Math.max(-1, a1 - 1);
        out[2] = Math.max(-1, a2 - 1);
        out[3] = Math.min(SmokeGrid.SX + 1, b0 + 2);
        out[4] = Math.min(SmokeGrid.SY + 1, b1 + 2);
        out[5] = Math.min(SmokeGrid.SZ + 1, b2 + 2);
        return out;
    }

    /** the same in the world */
    public static double[] worldBox(SmokeCloud c) {
        return worldBox(c, new double[6]);
    }

    /** {@link #worldBox(SmokeCloud)} into {@code out} (6 long) */
    public static double[] worldBox(SmokeCloud c, double[] out) {
        int[] k = cells(c, CELLS);
        out[0] = c.baseX() + k[0];
        out[1] = c.baseY() + k[1];
        out[2] = c.baseZ() + k[2];
        out[3] = c.baseX() + k[3];
        out[4] = c.baseY() + k[4];
        out[5] = c.baseZ() + k[5];
        return out;
    }

    /**
     * The boxes (world min x, y, z, max x, y, z) in groups: two whose boxes meet or come within {@link #MEET} of each
     * other are in one, and one that meets either of them too. The groups far to near (by their box's middle), each
     * one's boxes in the order given. A group is marched as one smoke, so where clouds overlap their smoke is one; the
     * groups lie apart and far to near is their right order.
     */
    static int[][] groups(double[][] boxes, double cx, double cy, double cz) {
        Groups g = new Groups();
        g.of(boxes, boxes.length, cx, cy, cz);
        int[][] out = new int[g.count][];
        for (int k = 0; k < g.count; k++) out[k] = java.util.Arrays.copyOfRange(g.members, g.start[k], g.start[k] + g.len[k]);
        return out;
    }

    private static boolean meet(double[] a, double[] b) {
        for (int k = 0; k < 3; k++) if (a[k] > b[k + 3] + MEET || b[k] > a[k + 3] + MEET) return false;
        return true;
    }

    private static int find(int[] root, int i) {
        while (root[i] != i) i = root[i] = root[root[i]];
        return i;
    }

    static double[] union(double[][] boxes, int[] which) {
        return union(boxes, which, 0, which.length, new double[6]);
    }

    /** the box round boxes[which[from]] .. boxes[which[from + n - 1]] into {@code u} (6 long) */
    static double[] union(double[][] boxes, int[] which, int from, int n, double[] u) {
        u[0] = u[1] = u[2] = Double.MAX_VALUE;
        u[3] = u[4] = u[5] = -Double.MAX_VALUE;
        for (int w = from; w < from + n; w++) {
            int i = which[w];
            for (int k = 0; k < 3; k++) {
                u[k] = Math.min(u[k], boxes[i][k]);
                u[k + 3] = Math.max(u[k + 3], boxes[i][k + 3]);
            }
        }
        return u;
    }
}
