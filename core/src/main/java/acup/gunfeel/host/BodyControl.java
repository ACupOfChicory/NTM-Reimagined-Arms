package acup.gunfeel.host;

/**
 * What core does to a body in the game: one per version (26.2: EntityBodyControl), each method one call of the game's
 * on the entity behind the Body. Reads stay on {@link Body}; the caller keeps the order the game's code had.
 *
 * <p>A mob's own control: what its navigation and its MoveControl take and tell, written and read here; {@link Body}
 * has only what the entity itself has. The navigation and MoveControl methods are for mobs only.
 */
public interface BodyControl {
    /** where the version gives none (core's own tests): each method throws */
    BodyControl MISSING = new BodyControl() {
        private UnsupportedOperationException none() {
            return new UnsupportedOperationException("no BodyControl here");
        }

        @Override public void stance(Body b, byte stance) { throw none(); }
        @Override public void stanceBox(Body b, byte stance, double[] out) { throw none(); }
        @Override public void speed(Body b, double modifier) { throw none(); }
        @Override public void stop(Body b) { throw none(); }
        @Override public boolean done(Body b) { throw none(); }
        @Override public boolean walk(Body b, long[] cells, boolean reached, double modifier) { throw none(); }
        @Override public int pathNext(Body b) { throw none(); }
        @Override public void want(Body b, double x, double y, double z, double modifier) { throw none(); }
        @Override public boolean stuck(Body b) { throw none(); }
        @Override public void yRot(Body b, float v) { throw none(); }
        @Override public void yHeadRot(Body b, float v) { throw none(); }
        @Override public void yBodyRot(Body b, float v) { throw none(); }
        @Override public void xRot(Body b, float v) { throw none(); }
        @Override public void face(Body b, float yaw) { throw none(); }
        @Override public boolean turned(Body b) { throw none(); }
        @Override public void lookAt(Body b, double x, double y, double z, float yMax, float xMax) { throw none(); }
        @Override public void snap(Body b, double x, double y, double z, float yRot, float xRot) { throw none(); }
        @Override public void place(Body b, double x, double y, double z) { throw none(); }
        @Override public void oldPosAndRot(Body b) { throw none(); }
        @Override public void removeEffect(Body b, int which) { throw none(); }
        @Override public void tellBar(Body b, String key, int arg) { throw none(); }
    };

    /**
     * Puts it in a stance ({@link acup.gunfeel.ai.Stance}: the game's pose STANDING, CROUCHING, or SWIMMING for PRONE,
     * the pose an AI mob lies down in); after it {@code b.stance()} is {@code stance}.
     */
    void stance(Body b, byte stance);

    /** getDimensions(pose).makeBoundingBox(position()), into out as Body.typeBox */
    void stanceBox(Body b, byte stance, double[] out);

    /** the walk under way at this speed modifier (the game's PathNavigation.setSpeedModifier) */
    void speed(Body b, double modifier);

    /** the walk stopped (PathNavigation.stop): after it {@link #done} */
    void stop(Body b);

    /** no walk under way (PathNavigation.isDone) */
    boolean done(Body b);

    /**
     * Walks these cells (BlockPos longs, the whole path in order: a node a cell, walkable, its end the last cell;
     * reached: the path gets to the goal) at this speed modifier (PathNavigation.moveTo(path, modifier)); false where the
     * navigation would not take it.
     */
    boolean walk(Body b, long[] cells, boolean reached, double modifier);

    /** the index of the next node of the path walked, 0 with none (Path.getNextNodeIndex) */
    int pathNext(Body b);

    /**
     * The path it walks as a token (26.2: the navigation's Path), null with none; read by {@link #pathDone},
     * {@link #pathIndex}, {@link #pathSize}, {@link #pathCell}. Held only for the call that asked for it (not in a
     * field): the same path read again after that call's doors, as the game's code held its local.
     */
    default @org.jspecify.annotations.Nullable Object path(Body b) {
        throw new UnsupportedOperationException("no path read here");
    }

    /** the path walked to its end (Path.isDone) */
    default boolean pathDone(Object path) {
        throw new UnsupportedOperationException("no path read here");
    }

    /** the index of its next node (Path.getNextNodeIndex) */
    default int pathIndex(Object path) {
        throw new UnsupportedOperationException("no path read here");
    }

    /** its nodes (Path.getNodeCount) */
    default int pathSize(Object path) {
        throw new UnsupportedOperationException("no path read here");
    }

    /** its node i as a block (Path.getNodePos(i), PosLong's packing) */
    default long pathCell(Object path, int i) {
        throw new UnsupportedOperationException("no path read here");
    }

    /**
     * Whether from sees to: a line from its eyes to to's eyes that no block's collision shape stops, fluids seen through
     * (26.2: LivingEntity.hasLineOfSight, 128 blocks at most, another level never). from is a living body (a mob, a
     * player); another is refused by name, not answered false. to: any body.
     */
    default boolean sees(Body from, Body to) {
        throw new UnsupportedOperationException("no sight here");
    }

    /** its MoveControl to step straight to this point at this speed modifier (setWantedPosition) */
    void want(Body b, double x, double y, double z, double modifier);

    /**
     * It jumped where it stood since asked last (the mod's own MoveControl, AiMoveControl; false for another): a read
     * that clears what it reads, so asked once a tick where the game's code asked it.
     */
    boolean stuck(Body b);

    // its turn: each the game's setter of what Body reads by the same name, in the caller's order

    /** setYRot: the way its body is turned as the game moves and fires it ({@link Body#yRot}) */
    void yRot(Body b, float v);

    /** setYHeadRot ({@link Body#yHeadRot}) */
    void yHeadRot(Body b, float v);

    /** the living body's yBodyRot, the way its body is drawn turned */
    void yBodyRot(Body b, float v);

    /** setXRot ({@link Body#xRot}) */
    void xRot(Body b, float v);

    /** the mod's own MoveControl (AiMoveControl) to face this way this tick; nothing for another */
    void face(Body b, float yaw);

    /**
     * Stuck jumping a while ago, it faces its path now (AiMoveControl.turned: the gunner does not turn its body to the
     * aim); false for another MoveControl
     */
    boolean turned(Body b);

    /** its LookControl to turn its head to this point, at most yMax and xMax degrees a tick (setLookAt) */
    void lookAt(Body b, double x, double y, double z, float yMax, float xMax);

    /**
     * setPos: the body (any, not only a mob) put there, its box with it; after it {@code b.x()}, {@code y()}, {@code z()}
     * and {@code box} read the new place
     */
    void place(Body b, double x, double y, double z);

    /**
     * setOldPosAndRot: the body's place and turn a tick ago set to those it has now (after {@link #place}: it is drawn
     * there from this frame on, not slid in from where it was); its place and turn themselves as they are
     */
    void oldPosAndRot(Body b);

    /** removes the living body's effect by Body's number */
    void removeEffect(Body b, int which);

    /** a translated action bar message to a server player; nothing for another */
    void tellBar(Body b, String key, int arg);

    /** Entity.snapTo: sets position, yaw and pitch, and the old position to that same place. Any body. */
    void snap(Body b, double x, double y, double z, float yRot, float xRot);
}
