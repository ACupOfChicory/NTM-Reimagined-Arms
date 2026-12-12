package acup.gunfeel;

/** Server -> client, to the players near a blast: where it went off and how big, for Suppression (26.2: SuppressionBlastPayload). */
public record SuppressionBlastPayload(double x, double y, double z, float size) {
    public static final Net.Kind<SuppressionBlastPayload> KIND = Net.toClient("suppression_blast", (p, b) -> {
        b.writeDouble(p.x);
        b.writeDouble(p.y);
        b.writeDouble(p.z);
        b.writeFloat(p.size);
    }, b -> new SuppressionBlastPayload(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat()), p -> Suppression.blast(p));
}
