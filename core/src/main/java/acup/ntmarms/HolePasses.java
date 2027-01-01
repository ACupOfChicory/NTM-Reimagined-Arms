package acup.ntmarms;

// Which pass draws a bullet hole (Tracers), for the holes kept in batches and the ones sent each frame alike. Early:
// after the solid features, before the translucent terrain. Late: after the translucent terrain (holes on glass).
// A late hole on a block of the translucent terrain (under: NTM's laminate, stained glass) is drawn early as well:
// the glass's near face writes depth, which hides a late hole on its far face, so the hole is seen from behind
// only through the glass laid over its early copy. That copy is the hole's back only (the camera behind it): from in
// front the late hole is enough, and the two laid on each other would darken its half-clear edges twice.
//
// That copy writes no depth with its colour, as no hole does (holes over each other in one plane would hide each other's
// soft edges and flicker). So what is drawn later behind it lay over it: water, another pane, the game's particles, the
// smoke. Where the version draws it (HoleDecals.Host.underStops), its depth goes in once every early hole has its
// colour: where the hole hides at least half of what is behind it (STOPS).
// Plain glass may be solid terrain with clear pixels: nothing of its own hides the late hole on its far face, but water or
// coloured glass before the whole pane does. There a version can have the copies apart (HoleDecals.Host.underApart), each
// only where something see-through is before it. Drawn everywhere, the water behind the hole would lie over its soft edges.
final class HolePasses {
    static final float STOPS = 0.5F;

    private HolePasses() {
    }

    static boolean early(boolean late, boolean under) {
        return !late || under;
    }

    // a hole sent each frame: its copy under the glass drawn, when the camera is behind it (towardCamera < 0). A batch
    // has that copy as a buffer of the holes' backs alone
    static boolean underCopy(boolean under, double towardCamera) {
        return under && towardCamera < 0;
    }

    // a batch holds holes of one texture drawn the same way: under or not, late or not, cut (mesh) or flat
    static int batchKey(int kind, boolean under, boolean late, boolean mesh) {
        return kind * 8 + (under ? 4 : 0) + (late ? 2 : 0) + (mesh ? 1 : 0);
    }
}
