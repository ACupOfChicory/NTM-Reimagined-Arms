package acup.gunfeel;

// NTM NEXT 1.1.0 takes a key as pressed only if it went down while its action was there: with the aim held, a switch
// from a gun to a block and back left the gun lowered until the button was pressed anew. For the keys that fire and
// aim it is as in 1.0.3 again: held is enough once a gun is in the hand. NTM sends the server the same press as for a
// new click, so whatever stops a click there (drawing, crawling, the delay after a sprint) stops this one too.
public final class HeldGunKeys {
    private HeldGunKeys() {
    }

    // NTM's "the key was down already", which keeps a held key from counting as pressed. Without a gun NTM's own answer
    // stands: the first key then swings the sword beam, by a press only
    public static boolean wasDown(boolean ntm, boolean firesOrAims, boolean gunHeld) {
        return ntm && !(firesOrAims && gunHeld);
    }
}
