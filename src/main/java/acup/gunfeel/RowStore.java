package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
//? if >=26
import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

//? if >=26 {
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.UUIDUtil;
//?} else {
/*import net.minecraft.core.HolderLookup;
*///?}
import net.minecraft.nbt.CompoundTag;
//? if >=26 {
import net.minecraft.resources.Identifier;
//?} else {
/*import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
*///?}
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
//? if >=26
import net.minecraft.world.level.saveddata.SavedDataType;

final class RowStore extends SavedData {
    private static final String KEY = "key", BACKS = "backs", WHO = "who", GUN = "gun", ROW = "row";

    static final class Kept {
        ItemStack gun;
        long live;

        Kept(ItemStack gun) {
            this.gun = gun;
        }
    }

    byte @Nullable [] key;
    final Map<UUID, Kept> kept = new HashMap<>();
    private final List<CompoundTag> unread = new ArrayList<>();

    //? if >=26 {
    private record Line(String id, int level, String owner) {
        static final Codec<Line> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("id").forGetter(Line::id),
                Codec.INT.optionalFieldOf("level", 0).forGetter(Line::level), Codec.STRING.optionalFieldOf("owner", "").forGetter(Line::owner)).apply(i, Line::new));

        static Optional<Line> of(ItemStack gun) {
            StackRows.Mark mark = gun.get(StackRows.MARK.get());
            return mark == null ? Optional.empty() : Optional.of(new Line(mark.id(), mark.level(), mark.by()));
        }
    }

    private record Back(UUID who, ItemStack gun, Optional<Line> line) {
        static final Codec<Back> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.CODEC.fieldOf(WHO).forGetter(Back::who),
                ItemStack.CODEC.fieldOf(GUN).forGetter(Back::gun), Line.CODEC.optionalFieldOf(ROW).forGetter(Back::line)).apply(i, Back::new));
    }

    // one that is not read (an item gone) stays as it was written
    private static final Codec<RowStore> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.optionalFieldOf(KEY).forGetter(s -> Optional.ofNullable(s.key).map(HexFormat.of()::formatHex)),
            Codec.either(Back.CODEC, CompoundTag.CODEC).listOf().optionalFieldOf(BACKS, List.of()).forGetter(RowStore::backs)).apply(i, RowStore::new));
    private static final SavedDataType<RowStore> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath("ntmgunfeel", "makes"), RowStore::new, CODEC);

    private RowStore() {
    }

    private RowStore(Optional<String> hex, List<Either<Back, CompoundTag>> backs) {
        key = hex.map(HexFormat.of()::parseHex).orElse(null);
        for (Either<Back, CompoundTag> one : backs) one.ifLeft(back -> {
            back.line().ifPresent(line -> back.gun().set(StackRows.MARK.get(), new StackRows.Mark(line.id(), line.level(), 0, line.owner())));
            kept.put(back.who(), new Kept(back.gun()));
        }).ifRight(unread::add);
    }

    private List<Either<Back, CompoundTag>> backs() {
        List<Either<Back, CompoundTag>> all = new ArrayList<>();
        for (CompoundTag tag : unread) all.add(Either.right(tag));
        kept.forEach((who, kept) -> all.add(Either.left(new Back(who, kept.gun, Line.of(kept.gun)))));
        return all;
    }

    static RowStore of(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(TYPE);
    }
    //?} else {
    /*private static final String BEFORE = "ntmgunfeel:make";
    private static final SavedData.Factory<RowStore> TYPE = new SavedData.Factory<>(RowStore::new, RowStore::read);

    static RowStore of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE, "ntmgunfeel_makes");
    }

    static RowStore read(CompoundTag tag, HolderLookup.Provider registries) {
        RowStore save = new RowStore();
        if (tag.contains(KEY)) save.key = HexFormat.of().parseHex(tag.getString(KEY));
        for (Tag t : tag.getList(BACKS, Tag.TAG_COMPOUND)) {
            CompoundTag kept = (CompoundTag) t;
            CompoundTag stack = kept.getCompound(GUN).copy(), parts = stack.getCompound("components");
            CompoundTag row = kept.contains(ROW) ? kept.getCompound(ROW) : parts.getCompound(BEFORE);
            parts.remove(BEFORE);
            ItemStack gun = ItemStack.parse(registries, stack).orElse(ItemStack.EMPTY);
            if (!gun.isEmpty() && row.contains("id")) gun.set(StackRows.MARK.get(), new StackRows.Mark(row.getString("id"), row.getInt("level"), 0, row.getString("owner")));
            if (gun.isEmpty() || !kept.hasUUID(WHO)) save.unread.add(kept);
            else save.kept.put(kept.getUUID(WHO), new Kept(gun));
        }
        return save;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (key != null) tag.putString(KEY, HexFormat.of().formatHex(key));
        ListTag list = new ListTag();
        list.addAll(unread);
        kept.forEach((who, kept) -> {
            CompoundTag t = new CompoundTag();
            t.putUUID(WHO, who);
            t.put(GUN, kept.gun.save(registries));
            StackRows.Mark mark = kept.gun.get(StackRows.MARK.get());
            if (mark != null) {
                CompoundTag row = new CompoundTag();
                row.putString("id", mark.id());
                row.putInt("level", mark.level());
                row.putString("owner", mark.by());
                t.put(ROW, row);
            }
            list.add(t);
        });
        if (!list.isEmpty()) tag.put(BACKS, list);
        return tag;
    }
    *///?}
}
