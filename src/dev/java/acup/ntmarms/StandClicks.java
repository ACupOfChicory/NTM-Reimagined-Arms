package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;

/**
 * A stand's clicks at one target: what came to it by each, before any armour (a hit that is called off comes too), and what
 * it took. A click that missed is not in the mean: a beam that went by still leaves its blast on the ground behind, a few
 * hundredths of a hit, so a click landed when at least half of the best click's came. A hit that came and took nothing is.
 */
final class StandClicks {
    private final List<float[]> clicks = new ArrayList<>();

    void add(float came, float took) {
        clicks.add(new float[] {came, took});
    }

    int all() {
        return clicks.size();
    }

    int landed() {
        int n = 0;
        for (float[] c : clicks) if (landed(c)) n++;
        return n;
    }

    /** what a click that landed took; 0 when none did */
    float took() {
        float sum = 0F;
        int n = 0;
        for (float[] c : clicks) if (landed(c)) {
            sum += c[1];
            n++;
        }
        return n == 0 ? 0F : sum / n;
    }

    private boolean landed(float[] click) {
        float best = 0F;
        for (float[] c : clicks) best = Math.max(best, c[0]);
        return click[0] > 0F && click[0] >= best / 2F;
    }
}
