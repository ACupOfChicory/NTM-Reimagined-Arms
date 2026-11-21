package acup.gunfeel.host;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.ai.AiGunnerBase;
import acup.gunfeel.ai.VoxelRay;

/**
 * The version's own check of one in the line of fire (AiBotsBase.friendInLine; 26.2: AiBots.Lines over the game's
 * boxes) and the level's voxels. NONE: no version wired (the core tests give their own).
 */
public interface ShotLines {
    /** 26.2: AiBots.voxels(level) */
    VoxelRay.Source voxels(Object level);

    /** the level's players in the game's order into out from 0, out grown when short; how many */
    int players(Object level, Body[][] out);

    /** a question's line: from and its end, as the game's own points, kept until the next begin */
    void begin(double fx, double fy, double fz, double ex, double ey, double ez);

    /**
     * whether the body's box (where it will be by the lead's speed, lead not null) grown by the cone at the
     * distance along u where it stands (plus 0.3, the near margin wide) crosses the begun line, len long
     */
    boolean crosses(Body m, double ux, double uy, double uz, double len, double tan, boolean wide, boolean leadLine, @Nullable AiGunnerBase lead);

    ShotLines NONE = new ShotLines() {
        @Override public VoxelRay.Source voxels(Object level) { throw new IllegalStateException("no ShotLines wired"); }
        @Override public int players(Object level, Body[][] out) { throw new IllegalStateException("no ShotLines wired"); }
        @Override public void begin(double fx, double fy, double fz, double ex, double ey, double ez) { throw new IllegalStateException("no ShotLines wired"); }
        @Override public boolean crosses(Body m, double ux, double uy, double uz, double len, double tan, boolean wide, boolean leadLine, @Nullable AiGunnerBase lead) {
            throw new IllegalStateException("no ShotLines wired");
        }
    };
}
