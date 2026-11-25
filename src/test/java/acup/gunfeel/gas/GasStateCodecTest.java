package acup.gunfeel.gas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.mojang.serialization.JsonOps;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;

// The gases' state saved with the entity (the attachment's codec) and read back.
class GasStateCodecTest {
    @Test
    void theStateIsSavedAndReadBack() {
        GasState s = new GasState();
        s.dose[GasState.CHLORINE] = 1.5F;
        s.dose[GasState.PHOSGENE] = 4F;
        s.k = 0.3F;
        s.latent = 120;
        s.smelled = true;
        var tag = GasStateCodec.CODEC.codec().encodeStart(com.mojang.serialization.JsonOps.INSTANCE, s).getOrThrow();
        GasState back = GasStateCodec.CODEC.codec().parse(com.mojang.serialization.JsonOps.INSTANCE, tag).getOrThrow();
        assertEquals(1.5F, back.dose[GasState.CHLORINE]);
        assertEquals(4F, back.dose[GasState.PHOSGENE]);
        assertEquals(0.3F, back.k);
        assertEquals(120, back.latent);
        assertTrue(back.smelled);
        assertTrue(back.persists());
        assertFalse(new GasState().persists());
    }

    // saves as the codec has written them since the gases came in (22f97ff; the format has not changed): read as the
    // old rule read them, broken ones too
    @Test
    void savesReadAsBefore() throws Exception {
        String[] saves = {
                "{dose:[1.5f,0.0f,4.0f,0.25f],k:0.3f,latent:120,smelled:1b}",
                "{}",
                "{dose:[]}",
                "{dose:[2.0f]}",
                "{dose:[1.0f,-3.0f,-0.0f,NaNf,7.0f,8.0f],k:-1.0f}",
                "{dose:[Infinityf,-Infinityf],k:Infinityf,latent:-5,smelled:0b}",
        };
        for (String save : saves) {
            // SNBT has no NaN and no infinities: those two are built by hand
            var tag = save.contains("NaN") || save.contains("Infinity") ? odd(save) : TagParser.parseCompoundFully(save);
            GasState now = GasStateCodec.CODEC.codec().parse(NbtOps.INSTANCE, tag).getOrThrow();
            assertEquals(GasStateRestoredWant.of(tag), GasStateRestoredWant.bits(now), save);
        }
    }

    // the tags of the two saves with NaN and infinities
    static net.minecraft.nbt.CompoundTag odd(String save) {
        var t = new net.minecraft.nbt.CompoundTag();
        var l = new net.minecraft.nbt.ListTag();
        if (save.contains("NaN")) {
            for (float f : new float[]{1F, -3F, -0F, Float.NaN, 7F, 8F}) l.add(net.minecraft.nbt.FloatTag.valueOf(f));
            t.putFloat("k", -1F);
        } else {
            for (float f : new float[]{Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY}) l.add(net.minecraft.nbt.FloatTag.valueOf(f));
            t.putFloat("k", Float.POSITIVE_INFINITY);
            t.putInt("latent", -5);
            t.putBoolean("smelled", false);
        }
        t.put("dose", l);
        return t;
    }

    @Test
    void jsonReadsAsNbt() {
        GasState s = GasStateCodec.CODEC.codec().parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(
                "{\"dose\":[1.0,-2.0,3.0,4.0,5.0],\"k\":2.0}")).getOrThrow();
        assertEquals(GasStateRestoredWant.bits(GasStateRestoredWant.old(List.of(1F, -2F, 3F, 4F, 5F), 2F, -1, false)), GasStateRestoredWant.bits(s));
    }
}
