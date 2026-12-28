package acup.gunfeel;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a copycat (Create, Copycats+) is clad in: a bullet meets that block, by its material, marks and sounds. A copycat of
 * several parts, each clad on its own, tells of the part that was hit. The copycat itself is never broken as its cladding.
 * Both mods are asked by name: neither is needed to build or to run.
 */
public final class Cladding {
    private Cladding() {
    }

    private static final String CREATE = "com.simibubi.create.content.decoration.copycat.CopycatBlock",
            PLUS = "com.copycatsplus.copycats.foundation.copycat.ICopycatBlock",
            PARTS = "com.copycatsplus.copycats.foundation.copycat.multistate.IMultiStateCopycatBlock";

    // of: the cladding at a place; part, main: the part a point lies in and the one to ask without a point
    // all: the names of its parts
    private record Reader(MethodHandle of, @Nullable MethodHandle part, @Nullable MethodHandle main, @Nullable MethodHandle all) {
    }

    private static final ClassValue<Reader[]> READERS = new ClassValue<>() {
        @Override
        protected Reader[] computeValue(Class<?> type) {
            Class<?> parts = find(type, PARTS), one = parts != null ? null : find(type, PLUS);
            if (one == null && parts == null) one = find(type, CREATE);
            if (one == null && parts == null) return new Reader[0];
            try {
                var look = MethodHandles.publicLookup();
                if (parts == null) return new Reader[] {new Reader(look.findStatic(one, "getMaterial", MethodType.methodType(BlockState.class, BlockGetter.class, BlockPos.class)), null, null, null)};
                return new Reader[] {new Reader(look.findStatic(parts, "getMaterial", MethodType.methodType(BlockState.class, BlockGetter.class, BlockPos.class, String.class)),
                        look.findVirtual(parts, "getPropertyFromInteraction",
                                MethodType.methodType(String.class, BlockState.class, BlockGetter.class, BlockPos.class, Vec3.class, Direction.class, boolean.class)),
                        look.findVirtual(parts, "defaultProperty", MethodType.methodType(String.class)),
                        look.findVirtual(parts, "storageProperties", MethodType.methodType(java.util.Set.class)))};
            } catch (ReflectiveOperationException e) {
                ModLog.LOGGER.warn("{} does not tell its cladding: bullets meet the copycat itself", type.getName(), e);
                return new Reader[0];
            }
        }
    };

    private static @Nullable Class<?> find(@Nullable Class<?> type, String name) {
        if (type == null) return null;
        if (type.getName().equals(name)) return type;
        Class<?> up = find(type.getSuperclass(), name);
        if (up != null) return up;
        for (Class<?> i : type.getInterfaces()) if ((up = find(i, name)) != null) return up;
        return null;
    }

    /** what each part of the copycat at pos is clad in; null: no copycat, or its cladding is not known here (yet) */
    static java.util.@Nullable List<BlockState> all(Level level, BlockPos pos, BlockState state) {
        Reader[] readers = state.hasBlockEntity() ? READERS.get(state.getBlock().getClass()) : new Reader[0];
        if (readers.length == 0 || level.getBlockEntity(pos) == null) return null;
        Reader r = readers[0];
        var out = new java.util.ArrayList<BlockState>();
        try {
            if (r.part() == null) out.add((BlockState) r.of().invoke((BlockGetter) level, pos));
            else for (Object part : (Iterable<?>) r.all().invoke(state.getBlock())) out.add((BlockState) r.of().invoke((BlockGetter) level, pos, (String) part));
        } catch (Throwable e) {
            return null;
        }
        return out.contains(null) ? null : out;
    }

    /** the cladding of the block at pos (where it was hit, if known), or the state itself */
    public static BlockState of(Level level, BlockPos pos, BlockState state, @Nullable Vec3 at, @Nullable Direction face) {
        if (!state.hasBlockEntity()) return state;
        Block block = state.getBlock();
        Reader[] readers = READERS.get(block.getClass());
        if (readers.length == 0) return state;
        Reader r = readers[0];
        try {
            Object clad;
            if (r.part() == null) clad = r.of().invoke((BlockGetter) level, pos);
            else {
                Object part = at == null || face == null ? null : r.part().invoke(block, state, (BlockGetter) level, pos, at, face, true);
                if (part == null) part = r.main().invoke(block);
                clad = r.of().invoke((BlockGetter) level, pos, (String) part);
            }
            return clad instanceof BlockState b && !b.isAir() ? b : state;
        } catch (Throwable e) {
            // no block entity here yet, or a part it does not have
            return state;
        }
    }
}
