package acup.ntmarms.moreguns;

/**
 * Where a gun is held at the hip (before NTM's 0.8) and aimed, with a scope {@code scopeY} of it; {@code zoom}, {@code scoped}:
 * how much of the view the aim takes off; the muzzle in the model and how big its flash is (0: none).
 */
public record OwnGunHold(float size, float hipX, float hipY, float hipZ, float aimX, float aimY, float aimZ, float scopeY, float zoom, float scoped, float muzzleY, float muzzleZ, float flash) {
    public static final float HIP = 0.8F, AHEAD = 0.875F;
    /** the lump's middle in its gun's model, and its size as it flies */
    public static final float LUMP_X = 0F, LUMP_Y = 3.18F, LUMP_Z = 1F, LUMP_SIZE = 0.4F;

    private static final OwnGunHold MANDRAKE = new OwnGunHold(0.5F, -1.45F, -1.95F, 1.45F, 0F, -1.0F, 0.6F, -1.12F, 0.25F, 0.5F, 1.23F, 4.95F, 9F),
            SELF_CHARGER = new OwnGunHold(0.5F, -1.5F, -2.0F, 2.55F, 0F, -1.13F, 1.2F, -1.28F, 0.25F, 0.75F, 1.34F, 4.2F, 0F),
            NAUSEATOR = new OwnGunHold(0.42F, -1.75F, -1.85F, 2.6F, -1.0F, -1.15F, 1.7F, -1.15F, 0.2F, 0.2F, 1.39F, 4.0F, 0F);

    public static OwnGunHold of(String gun) {
        return switch (gun) {
            case GunMoves.MANDRAKE -> MANDRAKE;
            case GunMoves.SELF_CHARGER -> SELF_CHARGER;
            case GunMoves.NAUSEATOR -> NAUSEATOR;
            default -> throw new IllegalArgumentException("not a gun of the mod's own: " + gun);
        };
    }

    public float aimZoom(boolean scope) {
        return scope ? scoped : zoom;
    }

    public float aimY(boolean scope) {
        return scope ? scopeY : aimY;
    }

    public float x() {
        return hipX * HIP;
    }

    public float y() {
        return hipY * HIP;
    }

    public float z() {
        return hipZ * HIP;
    }
}
