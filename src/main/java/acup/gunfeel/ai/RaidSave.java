package acup.gunfeel.ai;

import acup.gunfeel.ai.pack.RaidBook;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** The world's RaidBook in its data folder, one text: the cooldowns last over a restart, and a raid that was on goes on. */
final class RaidSave extends SavedData {
    private static final String TEXT = "raids";

    final RaidBook book;

    private RaidSave(RaidBook book) {
        this.book = book;
    }

    //? if >=26 {
    private static final net.minecraft.world.level.saveddata.SavedDataType<RaidSave> TYPE = new net.minecraft.world.level.saveddata.SavedDataType<>(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("ntmgunfeel", "raids"), () -> new RaidSave(new RaidBook()),
            com.mojang.serialization.Codec.STRING.fieldOf(TEXT).codec().xmap(t -> new RaidSave(RaidBook.read(t)), s -> s.book.write()));

    static RaidSave of(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }
    //?} else {
    /*private static final SavedData.Factory<RaidSave> TYPE = new SavedData.Factory<>(() -> new RaidSave(new RaidBook()),
            (tag, registries) -> new RaidSave(RaidBook.read(tag.getString(TEXT))));

    static RaidSave of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE, "ntmgunfeel_raids");
    }

    @Override
    public net.minecraft.nbt.CompoundTag save(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        tag.putString(TEXT, book.write());
        return tag;
    }
    *///?}
}
