package acup.gunfeel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;

final class RowStore extends SavedData {
    private static final String KEY = "key", BACKS = "backs", WHO = "who", GUN = "gun", ROW = "row", BEFORE = "ntmgunfeel:make";
    private static final SavedData.Factory<RowStore> TYPE = new SavedData.Factory<>(RowStore::new, RowStore::read);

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
}
