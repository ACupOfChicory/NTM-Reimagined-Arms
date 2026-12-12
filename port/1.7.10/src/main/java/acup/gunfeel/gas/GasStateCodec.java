package acup.gunfeel.gas;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagFloat;
import net.minecraft.nbt.NBTTagList;

/**
 * What of a {@link GasState} is saved with the entity ({@link GasAttach}): the doses, the acid's K, the phosgene's
 * clock and whether its smell was told (26.2: the same keys in a codec). A key missing reads as 26.2's default.
 */
public final class GasStateCodec {
    private GasStateCodec() {
    }

    public static NBTTagCompound write(GasState s) {
        NBTTagCompound t = new NBTTagCompound();
        NBTTagList dose = new NBTTagList();
        for (float d : s.dose) dose.appendTag(new NBTTagFloat(d));
        t.setTag("dose", dose);
        t.setFloat("k", s.k);
        t.setInteger("latent", s.latent);
        t.setBoolean("smelled", s.smelled);
        return t;
    }

    public static GasState read(NBTTagCompound t) {
        NBTTagList list = t.getTagList("dose", 5);
        float[] dose = new float[list.tagCount()];
        for (int i = 0; i < dose.length; i++) dose[i] = list.func_150308_e(i);
        float k = t.hasKey("k", 5) ? t.getFloat("k") : 0F;
        int latent = t.hasKey("latent", 3) ? t.getInteger("latent") : -1;
        return GasState.restored(dose, k, latent, t.getBoolean("smelled"));
    }
}
