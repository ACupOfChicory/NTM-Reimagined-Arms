package acup.gunfeel.ai;

import acup.gunfeel.GameMath;

final class AiBunkerBuild {
    /** /armsai bunker: the box's middle this far ahead of the player, blocks */
    static final int BUNKER_AWAY = 20;
    /** the low wall before the squad, blocks either side of the middle */
    static final int BUNKER_WALL = 6;

    private AiBunkerBuild() {
    }

    interface Site {
        void set(int x, int y, int z, boolean brick);
        int height(int x, int z);
    }

    record Place(double x, int y, double z) {
    }

    static Place build(Site site, double atX, double atZ, int fx, int fz, int size) {
        int rx = -fz, rz = fx;
        int cx = GameMath.floor(atX) + fx * BUNKER_AWAY, cz = GameMath.floor(atZ) + fz * BUNKER_AWAY;
        int y = site.height(cx, cz);
        // across a -3..3, along b -3..3 away from the place: the front wall two thick (b -3, -2) with the slit at a 0 a
        // block over the floor, the back wall (b 3) with a doorway at a 1; inside a -2..2, b -1..2; a roof over it all
        // (stone bricks: natural stone under a roof is a cave to the AI)
        for (int a = -3; a <= 3; a++)
            for (int b = -3; b <= 3; b++) {
                int x = cx + rx * a + fx * b, z = cz + rz * a + fz * b;
                site.set(x, y - 1, z, true);
                boolean wall = Math.abs(a) == 3 || b == 3 || b <= -2;
                for (int h = 0; h < 3; h++) {
                    boolean open = a == 0 && h == 1 && b <= -2 || a == 1 && b == 3 && h < 2;
                    site.set(x, y + h, z, wall && !open);
                }
                site.set(x, y + 3, z, true);
                site.set(x, y + 4, z, false);
            }
        // a low wall two ahead of the place, across: the squad starts out of the slit's sight, as in the stand, and has
        // its drill to do (out of the wedge, at the slit along the wall, a grenade in), not a shot at a head from afar
        int wx = GameMath.floor(atX) + fx * 2, wz = GameMath.floor(atZ) + fz * 2;
        int half = Math.max(BUNKER_WALL, size + 1);
        for (int a = -half; a <= half; a++) {
            int x = wx + rx * a, z = wz + rz * a;
            int g = site.height(x, z);
            for (int h = 0; h < 2; h++) site.set(x, g + h, z, true);
        }
        return new Place(cx - fx + 0.5, y, cz - fz + 0.5);
    }

    static Place row(Site site, double atX, double atZ, int fx, int fz, int i, int size) {
        int rx = -fz, rz = fx;
        // in a row behind the wall, two apart (spawned round the place, some stood before it in the slit's sight)
        double off = i * 2 - (size - 1), sx = atX + rx * off, sz = atZ + rz * off;
        int g = site.height(GameMath.floor(sx), GameMath.floor(sz));
        return new Place(sx, g, sz);
    }
}
