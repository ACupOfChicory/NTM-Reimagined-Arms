package acup.gunfeel.gas;

import acup.gunfeel.Net;
import acup.gunfeel.gas.client.GasClient;

/** The gases' packets to the player they are working on (26.2: GasPayloads): the doses the HUD draws, and each cough. */
public final class GasPayloads {
    private GasPayloads() {
    }

    /** all of them, for {@code GunFeelMod.payloads}: each on both sides */
    public static Net.Kind<?>[] kinds() {
        return new Net.Kind<?>[] {State.KIND, Cough.KIND};
    }

    /** The player's doses (by {@link GasKind#ordinal()}) and the acid's K, with whether sprinting is blocked. */
    public record State(float[] dose, float k, boolean noSprint) {
        public static final Net.Kind<State> KIND = Net.toClient("gas_state", (p, b) -> {
            for (int i = 0; i < GasState.N; i++) b.writeFloat(i < p.dose.length ? p.dose[i] : 0F);
            b.writeFloat(p.k);
            b.writeBoolean(p.noSprint);
        }, b -> {
            float[] d = new float[GasState.N];
            for (int i = 0; i < d.length; i++) d[i] = b.readFloat();
            return new State(d, b.readFloat(), b.readBoolean());
        }, p -> GasClient.state(p));
    }

    /** A cough: the camera shakes for that many ticks and, when asked, aiming is shut meanwhile. */
    public record Cough(int ticks, boolean blockAim) {
        public static final Net.Kind<Cough> KIND = Net.toClient("gas_cough", (p, b) -> {
            b.writeVarIntToBuffer(p.ticks);
            b.writeBoolean(p.blockAim);
        }, b -> new Cough(b.readVarIntFromBuffer(), b.readBoolean()), p -> GasClient.cough(p));
    }
}
