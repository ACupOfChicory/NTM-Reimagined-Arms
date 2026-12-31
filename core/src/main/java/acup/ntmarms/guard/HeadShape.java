package acup.ntmarms.guard;

import acup.ntmarms.Vec3d;

/** The head of a mob or a player as the server has it now, in the world. */
public interface HeadShape {
    /** how far the point is from the head, blocks: 0 in it, infinite for one with no head */
    double off(Vec3d p);

    /** the point is on an arm or a leg */
    boolean limb(Vec3d p);
}
