package acup.ntmarms.scope;

/**
 * Which drawing of the gun in the hand shows the glass of its scope, where a frame may have two: the game's own, into a
 * shader pack's buffers, and NTM's after it, over the pack's finished picture. Only the second has a world to look at; the
 * first is not the end of looking through the scope, or the view and the gun's way to the eye would start anew every frame.
 */
public final class HandPasses {
    // the game's drawings without one of NTM's after which NTM's is taken to be gone (a mod draws the gun in the game's alone)
    private static final int GONE = 3;

    private int games = GONE;
    private boolean game;

    /** NTM's drawing begins */
    public void own() {
        game = false;
        games = 0;
    }

    /** the game's begins */
    public void game() {
        game = true;
        if (games < GONE) games++;
    }

    /** the scope is looked through, in this drawing or in the one after it; {@code pack}: a shader pack is in use */
    public boolean glass(boolean pack) {
        return !pack || games < GONE;
    }

    /** the last drawing begun is the one to show the glass */
    public boolean here(boolean pack) {
        return glass(pack) && !(pack && game);
    }
}
