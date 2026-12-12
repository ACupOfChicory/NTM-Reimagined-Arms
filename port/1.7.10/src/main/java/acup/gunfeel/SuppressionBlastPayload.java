package acup.gunfeel;

/** Server -> the players near a blast (SuppressionServer): where it went off and how far it hurts (26.2: SuppressionBlastPayload). */
public record SuppressionBlastPayload(double x, double y, double z, float size) {
    public static final Net.Kind<SuppressionBlastPayload> KIND = Net.toClient("suppression_blast", (p, b) -> {
        b.writeDouble(p.x);
        b.writeDouble(p.y);
        b.writeDouble(p.z);
        b.writeFloat(p.size);
    }, b -> new SuppressionBlastPayload(b.readDouble(), b.readDouble(), b.readDouble(), b.readFloat()), p -> {
        // the suppression's scale (hotel)
    });
}
