package acup.ntmarms;

import java.util.Map;
import org.jspecify.annotations.Nullable;

final class SpriteWindows<S,C,N,W extends MeshPixels.Window> {
    interface Access<S,C,N> {
        N name(S sprite);
        String namespace(N name);
        String path(N name);
        C contents(S sprite);
        int width(C contents);
        int height(C contents);
        boolean isTransparent(C contents, int x, int y);
        float u0(S sprite);
        float u1(S sprite);
        float v0(S sprite);
        float v1(S sprite);
        MeshTex tex(S sprite);
    }
    private final Access<S,C,N> access;
    private final MeshPixels.WindowFactory<W> factory;
    SpriteWindows(Access<S,C,N> access, MeshPixels.WindowFactory<W> factory) {
        this.access = access;
        this.factory = factory;
    }
    // ---- the windows of a machine's block model (NTM bakes a machine's body into the chunk: the chemical plant's
    // window is there, not in what its renderer draws): sprites of NTM's model textures, block/models/...

    // window: null when the texture is listed as really empty (its mask kept for GlassStand)
    // glassMask: its clear pixels but those in areas listed as empty
    record SpriteWindow<W extends MeshPixels.Window>(MeshPixels.Mask mask, MeshPixels.Mask glassMask, @Nullable W window) {
    }

    // (also read on the thread MeshShapes takes machines on)
    private final Map<S, java.util.Optional<SpriteWindow<W>>> cache = new java.util.concurrent.ConcurrentHashMap<>();
    private static final class Lookup<S,C,N,W extends MeshPixels.Window> implements java.util.function.Function<S,java.util.Optional<SpriteWindow<W>>> {
        private final SpriteWindows<S,C,N,W> owner;
        Lookup(SpriteWindows<S,C,N,W> owner) { this.owner=owner; }
        public java.util.Optional<SpriteWindow<W>> apply(S sprite) { return owner.read(sprite); }
    }

    /** the resources were loaded anew: these sprites are no more */
    void clear() {
        cache.clear();
    }

    /** one of NTM's model textures: its clear pixels are glass whatever its name */
    boolean machine(S sp) {
        N name = access.name(sp);
        return access.namespace(name).equals("hbm") && access.path(name).startsWith("block/models/");
    }

    java.util.Optional<SpriteWindow<W>> spriteWindow(S sp) {
        return cache.computeIfAbsent(sp,new Lookup<>(this));
    }
    private java.util.Optional<SpriteWindow<W>> read(S sp) {
            N name = access.name(sp);
            if (!machine(sp) && !WindowTextures.named(access.path(name))) return java.util.Optional.empty();
            String texture = access.namespace(name) + ":textures/" + access.path(name) + ".png";
            boolean empty = MachineGlass.empty(texture);
            C c = access.contents(sp);
            boolean[] shown = new boolean[access.width(c) * access.height(c)];
            boolean any = false;
            for (int y = 0; y < access.height(c); y++) for (int x = 0; x < access.width(c); x++) {
                shown[y * access.width(c) + x] = !access.isTransparent(c, x, y);
                any |= !shown[y * access.width(c) + x];
            }
            if (!any) return java.util.Optional.empty();
            MeshPixels.Mask mask = new MeshPixels.Mask(access.width(c), access.height(c), shown);
            if (empty) return java.util.Optional.of(new SpriteWindow<>(mask, mask, null));
            if (MachineGlass.areas(texture).isEmpty()) return java.util.Optional.of(new SpriteWindow<>(mask, mask, factory.create(access.tex(sp), null)));
            boolean[] notGlass = new boolean[shown.length];
            boolean anyGlass = false;
            for (int y = 0; y < access.height(c); y++) for (int x = 0; x < access.width(c); x++) {
                notGlass[y * access.width(c) + x] = shown[y * access.width(c) + x] || MachineGlass.emptyAt(texture, x, y);
                anyGlass |= !notGlass[y * access.width(c) + x];
            }
            float u0 = access.u0(sp), v0 = access.v0(sp), du = access.u1(sp) - u0, dv = access.v1(sp) - v0;
            int w = access.width(c), h = access.height(c);
            W win = anyGlass ? factory.create(access.tex(sp), (u, v) -> MachineGlass.emptyAt(texture,
                    Math.clamp((int) Math.floor((u - u0) / du * w), 0, w - 1), Math.clamp((int) Math.floor((v - v0) / dv * h), 0, h - 1))) : null;
            return java.util.Optional.of(new SpriteWindow<>(mask, new MeshPixels.Mask(w, h, notGlass), win));
    }

    // the window over a triangle of a block model drawn with this sprite (atlas coordinates uv), or null: not an NTM
    // model texture nor one named so (WindowTextures), or no clear pixel under it
    @Nullable W windowOf(S sp, float[] uv) {
        var got = spriteWindow(sp);
        if (got.isEmpty() || got.get().window() == null) return null;
        float[] local = local(sp, uv);
        return local != null && got.get().glassMask().covers(local) ? got.get().window() : null;
    }

    float @Nullable [] local(S sp, float[] uv) {
        float du = access.u1(sp) - access.u0(sp), dv = access.v1(sp) - access.v0(sp);
        if (du == 0F || dv == 0F) return null;
        float[] local = new float[6];
        for (int i = 0; i < 3; i++) {
            local[2 * i] = (uv[2 * i] - access.u0(sp)) / du;
            local[2 * i + 1] = (uv[2 * i + 1] - access.v0(sp)) / dv;
        }
        return local;
    }

    // a triangle of a block model drawn with this NTM model sprite (atlas coordinates uv) covers one of its clear
    // pixels, whether they count as glass or as empty (GlassStand)
    boolean clearUnder(S sp, float[] uv) {
        var got = spriteWindow(sp);
        if (got.isEmpty()) return false;
        float[] local = local(sp, uv);
        return local != null && got.get().mask().covers(local);
    }


}

