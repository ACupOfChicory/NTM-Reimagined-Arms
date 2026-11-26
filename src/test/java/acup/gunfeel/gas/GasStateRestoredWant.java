package acup.gunfeel.gas;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.Tag;

// The old rule (GasStateCodec's apply at 72068b3) on a tag read by hand, for GasStateCodecTest.
final class GasStateRestoredWant {
    private GasStateRestoredWant() {
    }

    static GasState old(List<Float> dose, float k, int latent, boolean smelled) {
        GasState s = new GasState();
        for (int d = 0; d < GasState.N && d < dose.size(); d++) s.dose[d] = Math.max(0F, dose.get(d));
        s.k = Math.max(0F, Math.min(GasRules.ACID_K_MAX, k));
        s.latent = latent;
        s.smelled = smelled;
        return s;
    }

    static String of(CompoundTag t) {
        List<Float> d = new ArrayList<>();
        if (t.get("dose") instanceof net.minecraft.nbt.ListTag l) for (Tag e : l) d.add(((FloatTag) e).floatValue());
        float k = t.get("k") instanceof FloatTag f ? f.floatValue() : 0F;
        int latent = t.get("latent") instanceof net.minecraft.nbt.IntTag i ? i.intValue() : -1;
        boolean smelled = t.get("smelled") instanceof net.minecraft.nbt.ByteTag b && b.byteValue() != 0;
        return bits(old(d, k, latent, smelled));
    }

    static String bits(GasState s) {
        StringBuilder b = new StringBuilder();
        for (float d : s.dose) b.append(Integer.toHexString(Float.floatToRawIntBits(d))).append(' ');
        return b.append("k ").append(Integer.toHexString(Float.floatToRawIntBits(s.k))).append(" latent ").append(s.latent)
                .append(" smelled ").append(s.smelled).toString();
    }
}
