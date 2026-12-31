package acup.ntmarms;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * A world saved while the mod had its old name ({@link OldName}): the ids in it lead to what is there now, and what is
 * read of its files (chunks, players, saved data: MixinOldName*) has the new names in it before anybody looks.
 */
public final class OldNameWorld {
    private OldNameWorld() {
    }

    /** last of the mod's own: the ids of all it has registered */
    public static void register(IEventBus modBus) {
        modBus.addListener(EventPriority.LOWEST, RegisterEvent.class, e -> {
            Registry<?> registry = e.getRegistry();
            for (Identifier id : List.copyOf(registry.keySet()))
                if (id.getNamespace().equals(OldName.NEW)) registry.addAlias(Identifier.fromNamespaceAndPath(OldName.MOD, id.getPath()), id);
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, ServerAboutToStartEvent.class,
                e -> OldName.files(e.getServer().getWorldPath(LevelResource.ROOT).resolve("data")));
    }

    /** the old names in it changed, in place */
    public static void renew(CompoundTag tag) {
        List<String> old = null;
        for (String key : keys(tag)) {
            if (!OldName.name(key).equals(key)) {
                if (old == null) old = new ArrayList<>();
                old.add(key);
            }
            Tag in = tag.get(key);
            Tag now = in == null ? null : renewed(in);
            // the key is there: its value alone changes, and the walk over the keys goes on
            if (now != in) tag.put(key, now);
        }
        if (old == null) return;
        for (String key : old) {
            Tag in = tag.get(key);
            tag.remove(key);
            if (!tag.contains(OldName.name(key))) tag.put(OldName.name(key), in);
        }
    }

    private static Tag renewed(Tag in) {
        if (in instanceof CompoundTag c) renew(c);
        else if (in instanceof ListTag list) {
            for (int i = 0; i < list.size(); i++) {
                Tag one = list.get(i);
                Tag now = renewed(one);
                if (now != one) list.set(i, now);
            }
        } else if (in instanceof StringTag s) {
            String was = word(s), now = OldName.text(was);
            if (!now.equals(was)) return StringTag.valueOf(now);
        }
        return in;
    }

    private static Iterable<String> keys(CompoundTag tag) {
        //? if >=26 {
        return tag.keySet();
        //?} else {
        /*return tag.getAllKeys();
        *///?}
    }

    private static String word(StringTag tag) {
        //? if >=26 {
        return tag.value();
        //?} else {
        /*return tag.getAsString();
        *///?}
    }
}
