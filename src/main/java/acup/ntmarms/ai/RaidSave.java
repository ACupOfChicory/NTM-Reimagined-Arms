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
    /** letters in a piece: three bytes each at the most */
    private static final int PIECE = 16384;

    final RaidBook book;

    private RaidSave(RaidBook book) {
        this.book = book;
    }

    private java.util.List<String> pieces() {
        String all = book.write();
        java.util.List<String> out = new java.util.ArrayList<>();
        for (int i = 0; i < all.length(); i += PIECE) out.add(all.substring(i, Math.min(all.length(), i + PIECE)));
        return out;
    }

    //? if >=26 {
    private static final net.minecraft.world.level.saveddata.SavedDataType<RaidSave> TYPE = new net.minecraft.world.level.saveddata.SavedDataType<>(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("ntmarms", "raids"), () -> new RaidSave(new RaidBook()),
            com.mojang.serialization.Codec.STRING.listOf().fieldOf(TEXT).codec().xmap(t -> new RaidSave(RaidBook.read(acup.ntmarms.OldName.text(String.join("", t)))), RaidSave::pieces));

    static RaidSave of(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }
    //?} else {
    /*private static final SavedData.Factory<RaidSave> TYPE = new SavedData.Factory<>(() -> new RaidSave(new RaidBook()),
            (tag, registries) -> {
                StringBuilder all = new StringBuilder();
                for (net.minecraft.nbt.Tag piece : tag.getList(TEXT, net.minecraft.nbt.Tag.TAG_STRING)) all.append(piece.getAsString());
                return new RaidSave(RaidBook.read(acup.ntmarms.OldName.text(all.toString())));
            });

    static RaidSave of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE, "ntmarms_raids");
    }

    @Override
    public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.nbt.ListTag all = new net.minecraft.nbt.ListTag();
        for (String piece : pieces()) all.add(net.minecraft.nbt.StringTag.valueOf(piece));
        tag.put(TEXT, all);
        return tag;
    }
    *///?}
}
