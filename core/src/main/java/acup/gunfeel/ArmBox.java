package acup.gunfeel;

// The hand end of the player's arm (and sleeve): its last `n` of 12 pixels, textured as on the whole arm.
// Same boxes, texture offsets and pivot as PlayerModel's arms; the sides take their texture from the hand
// end (texture offset moved by 12 - n), the end caps from the usual place.
public record ArmBox(float x0, float y0, float w, int n, int au, int av, int su, int sv, float offsetX, float offsetY, float offsetZ) {
    public record Box(float x0, float y0, float z0, float w, int n, float depth, int u, int v, int capV, float grow, float textureW, float textureH) {
    }

    public Box arm() {
        return new Box(x0, y0, -2F, w, n, 4F, au, av + 12 - n, av, 0F, 64F, 64F);
    }

    public Box sleeve() {
        return new Box(x0, y0, -2F, w, n, 4F, su, sv + 12 - n, sv, 0.25F, 64F, 64F);
    }

    public static ArmBox cut(boolean right, boolean slim, int n) {
        float w = slim ? 3F : 4F;
        float x0 = right ? (slim ? -2F : -3F) : -1F;
        float y0 = -2F + (12 - n);
        int au = right ? 40 : 32, av = right ? 16 : 48, su = right ? 40 : 48, sv = right ? 32 : 48;
        return new ArmBox(x0, y0, w, n, au, av, su, sv, right ? -5F : 5F, 2F, 0F);
    }
}
