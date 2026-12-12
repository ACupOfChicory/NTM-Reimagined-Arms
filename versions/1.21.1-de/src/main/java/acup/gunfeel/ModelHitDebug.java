package acup.gunfeel;

// 1.21.1's own ModelHitDebug for now (delta's part, step D2 of notes/ports/1.21.1-de-D-delta-2026-12-12.md): F3+B's
// outline of the model hitboxes is 26.2's GPU drawing (ModelDebugRender, ModelDebugMask, ModelDebugLines), which step
// D3 brings to 1.21.1. Until then nothing is deferred here, and F3+B draws vanilla's boxes as it always has.
public final class ModelHitDebug {
    private ModelHitDebug() {}

    public static void beginFrame() {}
}
