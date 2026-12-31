package acup.ntmarms.guard;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import acup.ntmarms.HeadProfiles;
import acup.ntmarms.ModelBox;

/**
 * Is a pose a client sent the body it may be. The server tests by these poses all the hits it decides itself: the
 * bots', the turrets', lasers', those of bullets whose reports it does not take.
 */
public final class PoseCheck {
    private PoseCheck() {
    }

    /** the poses found false, by why */
    public static final Map<String, Integer> WHY = new ConcurrentHashMap<>();

    /**
     * Whose pose it is.
     *
     * @param type  the kind's name
     * @param sized its size against its kind's usual one; 0: not to be told (a young one: its parts are not a grown one's)
     */
    public record Whose(String type, double width, double height, double sized, Body body) {
    }

    /** null: it may be; else why not */
    public static String problem(Whose w, List<ModelBox> boxes, float yaw, double margin) {
        double far = margin + w.body().reach(), side = w.width() / 2 + far;
        for (ModelBox b : boxes) if (!b.inside(-side, -far, -side, side, w.height() + far, side)) return "bounds";
        return w.sized() > 0 ? HeadProfiles.misfit(w.type(), boxes, yaw, w.sized()) : null;
    }

    public static void count(String why) {
        WHY.merge(why, 1, Integer::sum);
    }
}
