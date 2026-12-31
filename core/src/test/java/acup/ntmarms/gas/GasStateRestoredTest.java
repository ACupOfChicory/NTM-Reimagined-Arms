package acup.ntmarms.gas;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

// What a read save becomes, against a copy of the old rule (26.2 GasStateCodec's apply at 72068b3) on broken saves:
// more doses than there are gases, fewer, none, negative ones, -0, NaN, the infinities; K the same; compared bit by bit.
class GasStateRestoredTest {
    static final float[] ODD = {0F, -0F, 1F, -1F, 0.75F, 0.7500001F, 1e-45F, -1e-45F, Float.NaN, Float.intBitsToFloat(0x7fc00001),
            Float.intBitsToFloat(0xffc00000), Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.MAX_VALUE, -Float.MAX_VALUE, 3.5F};

    // the old rule, as it stood (dose from the codec's list)
    static GasState old(List<Float> dose, float k, int latent, boolean smelled) {
        GasState s = new GasState();
        for (int d = 0; d < GasState.N && d < dose.size(); d++) s.dose[d] = Math.max(0F, dose.get(d));
        s.k = Math.max(0F, Math.min(GasRules.ACID_K_MAX, k));
        s.latent = latent;
        s.smelled = smelled;
        return s;
    }

    static GasState now(List<Float> dose, float k, int latent, boolean smelled) {
        float[] d = new float[dose.size()];
        for (int n = 0; n < d.length; n++) d[n] = dose.get(n);
        return GasState.restored(d, k, latent, smelled);
    }

    // every field of the state, raw bits for the floats
    static String bits(GasState s) {
        StringBuilder b = new StringBuilder();
        for (float d : s.dose) b.append(Integer.toHexString(Float.floatToRawIntBits(d))).append(' ');
        for (float w : s.wear) b.append(Integer.toHexString(Float.floatToRawIntBits(w))).append(' ');
        b.append("k ").append(Integer.toHexString(Float.floatToRawIntBits(s.k)));
        b.append(" latent ").append(s.latent).append(" smelled ").append(s.smelled);
        b.append(" pending ").append(Float.floatToRawIntBits(s.pending)).append(' ').append(s.cough).append(' ').append(s.nextCough)
                .append(' ').append(s.hurtIn).append(' ').append(Float.floatToRawIntBits(s.slow)).append(' ').append(s.noSprint)
                .append(s.noRegen).append(s.nausea).append(s.darkness).append(s.coughNow).append(s.smellNow).append(' ')
                .append(s.blackLung).append(' ').append(Float.floatToRawIntBits(s.dealt)).append(' ').append(s.worn);
        return b.toString();
    }

    static void same(List<Float> dose, float k, int latent, boolean smelled) {
        assertEquals(bits(old(dose, k, latent, smelled)), bits(now(dose, k, latent, smelled)), dose + " k " + k);
    }

    @Test
    void brokenSavesReadAsBefore() {
        same(List.of(), 0F, -1, false);
        for (float v : ODD) {
            for (int len = 0; len <= GasState.N + 2; len++) {
                List<Float> d = new ArrayList<>();
                for (int i = 0; i < len; i++) d.add(i == len - 1 ? v : 1F);
                same(d, v, len - 2, len % 2 == 0);
            }
        }
        Random r = new Random(5);
        for (int n = 0; n < 20000; n++) {
            List<Float> d = new ArrayList<>();
            int len = r.nextInt(GasState.N + 4);
            for (int i = 0; i < len; i++) d.add(r.nextInt(3) == 0 ? ODD[r.nextInt(ODD.length)] : (r.nextFloat() - 0.3F) * 10F);
            float k = r.nextInt(3) == 0 ? ODD[r.nextInt(ODD.length)] : (r.nextFloat() - 0.3F) * 2F;
            same(d, k, r.nextInt(400) - 2, r.nextBoolean());
        }
    }

    // what the rule does with the odd ones, as it did: NaN stays NaN (Math.max lets it through), -0 becomes +0,
    // -infinity 0, a dose past the gases dropped, K cut to its top
    @Test
    void theOddOnesAsTheyWere() {
        GasState s = GasState.restored(new float[]{Float.NaN, -0F, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, 9F}, Float.NaN, 7, true);
        assertEquals(Float.floatToRawIntBits(Float.NaN), Float.floatToRawIntBits(s.dose[0]));
        assertEquals(0, Float.floatToRawIntBits(s.dose[1]));
        assertEquals(0, Float.floatToRawIntBits(s.dose[2]));
        assertEquals(Float.POSITIVE_INFINITY, s.dose[3]);
        assertEquals(4, GasState.N, "the fifth dose is past the gases");
        assertEquals(Float.floatToRawIntBits(Float.NaN), Float.floatToRawIntBits(s.k));
        assertEquals(GasRules.ACID_K_MAX, GasState.restored(new float[0], Float.POSITIVE_INFINITY, -1, false).k);
        assertEquals(0, Float.floatToRawIntBits(GasState.restored(new float[0], -0F, -1, false).k));
        assertEquals(7, s.latent);
        assertEquals(true, s.smelled);
    }
}
