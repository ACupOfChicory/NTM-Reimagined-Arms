package acup.gunfeel;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.texture.TextureAtlasSprite;

/**
 * A face of a block as the game draws it into the world (26.2: BakedQuad): four corners from the block's own corner,
 * their atlas coordinates, the sprite they are on ({@code null}: none of the block atlas').
 */
final class BlockQuad {
    /** x, y, z of each corner */
    final float[] at;
    /** u, v of each corner */
    final float[] uv;
    final @Nullable TextureAtlasSprite sprite;

    BlockQuad(float[] at, float[] uv, @Nullable TextureAtlasSprite sprite) {
        this.at = at;
        this.uv = uv;
        this.sprite = sprite;
    }

    /** the axis the face looks along most (0 x, 1 y, 2 z), of a tie 26.2's: y, z, x */
    int axis() {
        float ax = at[3] - at[0], ay = at[4] - at[1], az = at[5] - at[2], bx = at[6] - at[0], by = at[7] - at[1], bz = at[8] - at[2];
        double nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
        if (nx * nx + ny * ny + nz * nz < 1e-12) {
            // the first two corners are one: by the last three
            float cx = at[9] - at[0], cy = at[10] - at[1], cz = at[11] - at[2];
            nx = by * cz - bz * cy;
            ny = bz * cx - bx * cz;
            nz = bx * cy - by * cx;
        }
        double x = Math.abs(nx), y = Math.abs(ny), z = Math.abs(nz);
        return y >= z - 1e-6 && y >= x - 1e-6 ? 1 : z >= x - 1e-6 ? 2 : 0;
    }

    /** drawn the same: every corner and its texture within a hair */
    boolean same(BlockQuad o) {
        for (int i = 0; i < 12; i++) if (Math.abs(at[i] - o.at[i]) > 1e-4F) return false;
        for (int i = 0; i < 8; i++) if (Math.abs(uv[i] - o.uv[i]) > 1e-6F) return false;
        return true;
    }
}
