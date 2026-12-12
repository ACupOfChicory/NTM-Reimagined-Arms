package acup.gunfeel;

/** The server to a player just hit by an NTM gun (GunHit): the hit the game told them of right before was a gun's. */
public record GunHitPayload() {
    public static final GunHitPayload INSTANCE = new GunHitPayload();
    public static final Net.Kind<GunHitPayload> KIND = Net.toClient("gun_hit", (p, out) -> {}, in -> INSTANCE, p -> GunHit.received.run());
}
