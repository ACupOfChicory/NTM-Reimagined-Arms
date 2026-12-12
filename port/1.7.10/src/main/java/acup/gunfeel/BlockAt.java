package acup.gunfeel;

/** A block's place (26.2: BlockPos, never the mutable one): 1.7.10 gives x, y and z apart, core keeps one object. */
public record BlockAt(int x, int y, int z) {
    static BlockAt of(double x, double y, double z) {
        return new BlockAt(GameMath.floor(x), GameMath.floor(y), GameMath.floor(z));
    }

    /** the block on that side (BlockHit's sides) */
    BlockAt relative(int side) {
        return new BlockAt(x + BlockHit.stepX(side), y + BlockHit.stepY(side), z + BlockHit.stepZ(side));
    }

    long packed() {
        return PosLong.block(x, y, z);
    }
}
