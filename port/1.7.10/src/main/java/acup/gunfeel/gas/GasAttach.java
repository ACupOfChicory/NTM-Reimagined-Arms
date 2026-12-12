package acup.gunfeel.gas;

import org.jspecify.annotations.Nullable;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraftforge.common.IExtendedEntityProperties;
import net.minecraftforge.event.entity.EntityEvent;

/**
 * What holds a living thing's {@link GasState}, saved with it only while there is something in it (26.2: an
 * attachment; 1.7.10: an IExtendedEntityProperties on every living thing, the state in it made when first asked).
 */
public final class GasAttach implements IExtendedEntityProperties {
    public static final String NAME = "ntmgunfeel_gas";

    private @Nullable GasState state;

    /** On the Forge bus: every living thing gets its holder when it is made. */
    public static final class Constructing {
        @SubscribeEvent
        public void made(EntityEvent.EntityConstructing e) {
            if (e.entity instanceof EntityLivingBase && e.entity.getExtendedProperties(NAME) == null)
                e.entity.registerExtendedProperties(NAME, new GasAttach());
        }
    }

    private static @Nullable GasAttach of(EntityLivingBase e) {
        return (GasAttach) e.getExtendedProperties(NAME);
    }

    /** The state, made now when there was none (26.2: getData). */
    public static GasState state(EntityLivingBase e) {
        GasAttach a = of(e);
        if (a == null) {
            a = new GasAttach();
            e.registerExtendedProperties(NAME, a);
        }
        if (a.state == null) a.state = new GasState();
        return a.state;
    }

    /** The state, or null when it has none (26.2: getExistingDataOrNull). */
    public static @Nullable GasState existing(EntityLivingBase e) {
        GasAttach a = of(e);
        return a == null ? null : a.state;
    }

    /** The state gone (26.2: removeData). */
    public static void drop(EntityLivingBase e) {
        GasAttach a = of(e);
        if (a != null) a.state = null;
    }

    @Override
    public void saveNBTData(NBTTagCompound tag) {
        GasState s = state;
        if (s != null && s.persists()) tag.setTag(NAME, GasStateCodec.write(s));
    }

    @Override
    public void loadNBTData(NBTTagCompound tag) {
        state = tag.hasKey(NAME, 10) ? GasStateCodec.read(tag.getCompoundTag(NAME)) : null;
    }

    @Override
    public void init(Entity entity, World world) {
    }
}
