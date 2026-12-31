package acup.ntmarms.ai;

import acup.ntmarms.ai.pack.RaidBook;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The world's RaidBook in its data folder: the cooldowns last over a restart, and a raid that was on goes on. Its text in
 * pieces: the game writes a string of 64 KB or more as an empty one.
 */
final class RaidSave extends SavedData {
    private static final String TEXT = "raids";

    final RaidBook book;

    private RaidSave(RaidBook book) {
        this.book = book;
    }

    //? if >=26 {
    private static final net.minecraft.world.level.saveddata.SavedDataType<RaidSave> TYPE = new net.minecraft.world.level.saveddata.SavedDataType<>(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("ntmarms", "raids"), () -> new RaidSave(new RaidBook()),
            com.mojang.serialization.Codec.STRING.listOf().fieldOf(TEXT).codec().xmap(t -> new RaidSave(RaidBook.read(t)), s -> s.book.pieces()));

    static RaidSave of(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }
    //?} else {
    /*private static final SavedData.Factory<RaidSave> TYPE = new SavedData.Factory<>(() -> new RaidSave(new RaidBook()),
            (tag, registries) -> {
                java.util.List<String> all = new java.util.ArrayList<>();
                for (net.minecraft.nbt.Tag piece : tag.getList(TEXT, net.minecraft.nbt.Tag.TAG_STRING)) all.add(piece.getAsString());
                return new RaidSave(RaidBook.read(all));
            });

    static RaidSave of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE, "ntmarms_raids");
    }

    @Override
    public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.nbt.ListTag all = new net.minecraft.nbt.ListTag();
        for (String piece : book.pieces()) all.add(net.minecraft.nbt.StringTag.valueOf(piece));
        tag.put(TEXT, all);
        return tag;
    }
    *///?}
}
