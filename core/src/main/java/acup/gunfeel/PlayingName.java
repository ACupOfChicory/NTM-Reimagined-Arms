package acup.gunfeel;

import org.jspecify.annotations.Nullable;

/**
 * The name of the animation that plays. NTM names the animation it was told of last (HbmAnimations.getGunAnimation), also
 * when the gun has none of that name and the one before goes on: a reload whose time is up on the server is RELOAD_END from
 * then on, though most guns still play the rest of RELOAD. The hands' keys are found by the name, so they were lost there.
 * Told of every animation as NTM is ({@link #started}); the client's thread only.
 */
final class PlayingName {
    private @Nullable Object named, before;
    private @Nullable String name, cue;
    private boolean waits;

    /** NTM is told of the animation {@code cue} while {@code playing} plays; whether the gun has it is not known yet. */
    void started(@Nullable String cue, @Nullable Object playing) {
        settle(playing);
        this.cue = cue;
        before = playing;
        waits = true;
    }

    /** The name of {@code playing}; {@code ntm}: the one NTM gives, for one it was not told of here or for none. */
    @Nullable String of(@Nullable Object playing, @Nullable String ntm) {
        settle(playing);
        return playing != null && playing == named ? name : ntm;
    }

    // another animation than when NTM was told: it is the one told of
    private void settle(@Nullable Object playing) {
        if (!waits || playing == null || playing == before) return;
        named = playing;
        name = cue;
        waits = false;
    }
}
