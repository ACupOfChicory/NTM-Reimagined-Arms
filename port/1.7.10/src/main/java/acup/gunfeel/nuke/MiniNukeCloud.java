package acup.gunfeel.nuke;

import com.hbm.entity.effect.EntityNukeTorex;

/**
 * NTM's small nuclear blasts drawn with the cloud of NTM's bombs (26.2: MiniNukeCloud): the torex types MINI and
 * MINI_BALE mark it small for the client. On 1.7.10 the server gives it the blast's scale ({@link #scale}) by
 * setScale and the type by setType.
 */
// STUB (the mini nuke's server part): only what the client asks; the sending of the cloud comes with that part, which
// takes this file's place.
public final class MiniNukeCloud extends MiniNukeCloudBase {
    /** the data watcher's place of NTM's torex type (EntityNukeTorex.setType) */
    private static final int TYPE = 11;

    private MiniNukeCloud() {
    }

    public static boolean mini(EntityNukeTorex torex) {
        int type = type(torex);
        return type == MINI || type == MINI_BALE;
    }

    /** the balefire's colours */
    public static boolean bale(EntityNukeTorex torex) {
        return type(torex) == MINI_BALE;
    }

    private static int type(EntityNukeTorex torex) {
        return torex.getDataWatcher().getWatchableObjectInt(TYPE);
    }
}
