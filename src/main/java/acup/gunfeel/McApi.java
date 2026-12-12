package acup.gunfeel;

import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;

/**
 * The small calls Minecraft names otherwise on another version than 26.2, in one place for all the shared code
 * (notes/ports/1.21.1-de-plan-2026-12-12.md, §7): a call here is 26.2's own on 26.2. What a rename covers
 * (Identifier, a sound's getIdentifier(), a key's identifier()) the node's Stonecutter replacements turn instead.
 */
public final class McApi {
    private McApi() {
    }

    // ---- a tag's values with a default when it has none of that kind (26.2: getIntOr and so on)
    public static int intOr(CompoundTag tag, String key, int fallback) {
        //? if >=26 {
        return tag.getIntOr(key, fallback);
        //?} else {
        /*return tag.contains(key, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC) ? tag.getInt(key) : fallback;
        *///?}
    }

    public static float floatOr(CompoundTag tag, String key, float fallback) {
        //? if >=26 {
        return tag.getFloatOr(key, fallback);
        //?} else {
        /*return tag.contains(key, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC) ? tag.getFloat(key) : fallback;
        *///?}
    }

    public static double doubleOr(CompoundTag tag, String key, double fallback) {
        //? if >=26 {
        return tag.getDoubleOr(key, fallback);
        //?} else {
        /*return tag.contains(key, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC) ? tag.getDouble(key) : fallback;
        *///?}
    }

    public static long longOr(CompoundTag tag, String key, long fallback) {
        //? if >=26 {
        return tag.getLongOr(key, fallback);
        //?} else {
        /*return tag.contains(key, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC) ? tag.getLong(key) : fallback;
        *///?}
    }

    public static boolean booleanOr(CompoundTag tag, String key, boolean fallback) {
        //? if >=26 {
        return tag.getBooleanOr(key, fallback);
        //?} else {
        /*return tag.contains(key, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC) ? tag.getBoolean(key) : fallback;
        *///?}
    }

    public static String stringOr(CompoundTag tag, String key, String fallback) {
        //? if >=26 {
        return tag.getStringOr(key, fallback);
        //?} else {
        /*return tag.contains(key, net.minecraft.nbt.Tag.TAG_STRING) ? tag.getString(key) : fallback;
        *///?}
    }

    public static int[] intArrayOr(CompoundTag tag, String key, int[] fallback) {
        //? if >=26 {
        return tag.getIntArray(key).orElse(fallback);
        //?} else {
        /*return tag.contains(key, net.minecraft.nbt.Tag.TAG_INT_ARRAY) ? tag.getIntArray(key) : fallback;
        *///?}
    }

    public static CompoundTag compoundOrEmpty(CompoundTag tag, String key) {
        //? if >=26 {
        return tag.getCompoundOrEmpty(key);
        //?} else {
        /*return tag.getCompound(key);
        *///?}
    }

    // ---- a level's height: the lowest and the highest block y and section y, both inclusive (26.2's getMaxY)
    public static int minY(LevelHeightAccessor level) {
        //? if >=26 {
        return level.getMinY();
        //?} else {
        /*return level.getMinBuildHeight();
        *///?}
    }

    public static int maxY(LevelHeightAccessor level) {
        //? if >=26 {
        return level.getMaxY();
        //?} else {
        /*return level.getMaxBuildHeight() - 1;
        *///?}
    }

    public static int minSectionY(LevelHeightAccessor level) {
        //? if >=26 {
        return level.getMinSectionY();
        //?} else {
        /*return level.getMinSection();
        *///?}
    }

    public static int maxSectionY(LevelHeightAccessor level) {
        //? if >=26 {
        return level.getMaxSectionY();
        //?} else {
        /*return level.getMaxSection() - 1;
        *///?}
    }

    // ---- the rest
    /** A registry's entry by its id, or the registry's default (or null) when it has none (26.2's getValue). */
    public static <T> T value(Registry<T> registry, Identifier id) {
        //? if >=26 {
        return registry.getValue(id);
        //?} else {
        /*return registry.get(id);
        *///?}
    }

    /** A command for game masters (permission level 2). */
    public static Predicate<CommandSourceStack> gameMasters() {
        //? if >=26 {
        return Commands.hasPermission(Commands.LEVEL_GAMEMASTERS);
        //?} else {
        /*return s -> s.hasPermission(Commands.LEVEL_GAMEMASTERS);
        *///?}
    }

    public static int chunkX(ChunkPos pos) {
        //? if >=26 {
        return pos.x();
        //?} else {
        /*return pos.x;
        *///?}
    }

    public static int chunkZ(ChunkPos pos) {
        //? if >=26 {
        return pos.z();
        //?} else {
        /*return pos.z;
        *///?}
    }

    public static String profileName(GameProfile profile) {
        //? if >=26 {
        return profile.name();
        //?} else {
        /*return profile.getName();
        *///?}
    }

    /** An angle in degrees as the byte a packet carries it in (26.2's Mth.packDegrees). */
    public static byte packDegrees(float degrees) {
        //? if >=26 {
        return net.minecraft.util.Mth.packDegrees(degrees);
        //?} else {
        /*return (byte) net.minecraft.util.Mth.floor(degrees * 256.0F / 360.0F);
        *///?}
    }
}
