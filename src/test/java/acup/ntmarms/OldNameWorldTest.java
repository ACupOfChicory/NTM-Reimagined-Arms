package acup.ntmarms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;

class OldNameWorldTest {
    private static CompoundTag world(String mod, String key) {
        CompoundTag values = new CompoundTag();
        values.putInt(key + "_ammolock", 1);
        values.putLongArray("longs", new long[] {1, 2});
        ListTag parts = new ListTag();
        parts.add(StringTag.valueOf(mod + ":row/3"));
        parts.add(StringTag.valueOf("hbm:choke"));
        ListTag numbers = new ListTag();
        numbers.add(IntTag.valueOf(7));
        CompoundTag stack = new CompoundTag();
        stack.putString("id", mod + ":gun_gl54");
        stack.put("components", values);
        stack.put("parts", parts);
        stack.put("numbers", numbers);
        ListTag items = new ListTag();
        items.add(stack);
        CompoundTag all = new CompoundTag();
        all.put("Items", items);
        CompoundTag attachments = new CompoundTag();
        attachments.putInt(mod + ":gas", 2);
        all.put("neoforge:attachments", attachments);
        all.putString("note", "ntmgunfeel is a mod");
        return all;
    }

    @Test
    void whatWasSavedUnderTheOldName() {
        CompoundTag old = world("ntmgunfeel", "gunfeel");
        OldNameWorld.renew(old);
        assertEquals(world("ntmarms", "ntmarms"), old);
        OldNameWorld.renew(old);
        assertEquals(world("ntmarms", "ntmarms"), old);
    }
}
