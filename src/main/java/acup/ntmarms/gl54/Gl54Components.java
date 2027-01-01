package acup.ntmarms.gl54;

import com.mojang.serialization.Codec;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

/**
 * What the GL-54 and its magazines keep on their stacks: how it is saved and sent. Without a class of NTM's: the
 * stand-ins of the GL-54's items (StandIns) keep the same on theirs where the GL-54 is off for an NTM it does not fit.
 */
public final class Gl54Components {
    public static final String MAG = "gl54_mag", GUN = "gl54_gun", RANGE = "gl54_range", OFFSET = "gl54_offset", TARGET = "gl54_target", OFF = "gl54_off";

    private Gl54Components() {
    }

    // a change of these does not swing the gun down and up again; 1.21.1's builder has no such switch (the gun is
    // NTM's item, its own shouldCauseReequipAnimation is not ours to change)
    private static <T> DataComponentType<T> quiet(DataComponentType.Builder<T> b) {
        //? if >=26 {
        return b.ignoreSwapAnimation().build();
        //?} else {
        /*return b.build();
        *///?}
    }

    /** the grenades of a magazine of old (OldMagazine) */
    public static DataComponentType<MagContents> mag() {
        return DataComponentType.<MagContents>builder().persistent(MagContents.CODEC).networkSynchronized(MagContents.STREAM_CODEC).build();
    }

    /** what a gun saved while it took magazines has on it: nothing reads it, but the game drops a stack with a component it does not know */
    public static DataComponentType<CompoundTag> gun() {
        return quiet(DataComponentType.<CompoundTag>builder().persistent(CompoundTag.CODEC).networkSynchronized(ByteBufCodecs.COMPOUND_TAG));
    }

    public static DataComponentType<Float> range() {
        return quiet(DataComponentType.<Float>builder().persistent(Codec.FLOAT).networkSynchronized(ByteBufCodecs.FLOAT));
    }

    public static DataComponentType<Integer> offset() {
        return quiet(DataComponentType.<Integer>builder().persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    }

    public static DataComponentType<Boolean> off() {
        return quiet(DataComponentType.<Boolean>builder().persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    }

    public static DataComponentType<Vec3> target() {
        return quiet(DataComponentType.<Vec3>builder().persistent(Vec3.CODEC)
                .networkSynchronized(StreamCodec.composite(ByteBufCodecs.DOUBLE, v -> v.x, ByteBufCodecs.DOUBLE, v -> v.y, ByteBufCodecs.DOUBLE, v -> v.z, Vec3::new)));
    }
}
