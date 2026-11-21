package acup.gunfeel.ai;

import org.jspecify.annotations.Nullable;

import acup.gunfeel.BlockStates;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a block says of the place it bounds: core's {@link AiBlockKindsBase}, by our number for the state
 * (BlockStates: the same all the game's run). Here the 26.2 code's names for it and the voxels it reads.
 */
public final class AiBlockKinds {
    private AiBlockKinds() {
    }

    public static final byte NEUTRAL = AiBlockKindsBase.NEUTRAL, NATURAL = AiBlockKindsBase.NATURAL, BUILT = AiBlockKindsBase.BUILT,
            MARKER = AiBlockKindsBase.MARKER;
    public static final String KEY = AiBlockKindsBase.KEY;
    public static final String NATURAL_KEY = AiBlockKindsBase.NATURAL_KEY, DWELLING_KEY = AiBlockKindsBase.DWELLING_KEY, WILD_KEY = AiBlockKindsBase.WILD_KEY;

    /** the stands: core's kinds against the former code's (AiCheck), else null */
    static @Nullable AiN06aAlike alike;

    /** the voxel of a state by its number, for core (Wiring) */
    public static final class Voxels implements AiBlockKindsBase.Staff {
        @Override
        public byte voxel(int state) {
            return BlockClasses.of(BlockStates.state(state));
        }
    }

    /** every server tick (AiBots.tick) */
    static void tick() {
        AiBlockKindsBase.tick();
        if (alike != null) alike.refreshed();
    }

    /** the settings looked at again (TacticalMap, before a section is read) */
    static void refresh() {
        AiBlockKindsBase.refresh();
        if (alike != null) alike.refreshed();
    }

    /** the state's kind, worked out once per state */
    public static byte of(BlockState state) {
        byte k = AiBlockKindsBase.of(BlockStates.number(state));
        if (alike != null) alike.of(state, k);
        return k;
    }
}
