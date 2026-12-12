package acup.gunfeel.gas;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.effect.EntityMist;
import com.hbm.entity.projectile.EntityChemical;
import com.hbm.handler.radiation.ChunkRadiationManager;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_VentRadiation;

import acup.gunfeel.EntityBody;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.ChemShots;
import acup.gunfeel.mixins.late.MistAccess;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * NTM's gases let out as this mod's clouds ({@link ChemCloudsBase}, core: the streams gathered, the clouds fed, a gas's
 * work by its density), as 1.7.10 runs it (26.2: ChemClouds). A fluid is a {@link FluidType} here, by its name.
 */
public final class ChemClouds extends ChemCloudsBase {
    private ChemClouds() {
    }

    public static boolean creeper(WorldServer level, double x, double y, double z) {
        return ChemCloudsBase.creeper(level, x, y, z);
    }

    /** The cloud of a chemical thrower's fluid: a gas of the GL-54's or of {@link NtmGas}, else null. */
    public static @Nullable SmokeKind kindOf(@Nullable FluidType fluid) {
        if (fluid == null || EntityChemical.getStyleFromType(fluid) != EntityChemical.ChemicalStyle.GAS) return null;
        if (fluid == Fluids.CHLORINE) return GasKind.CHLORINE.smoke();
        if (fluid == Fluids.PHOSGENE) return GasKind.PHOSGENE.smoke();
        if (fluid == Fluids.MUSTARDGAS) return GasKind.MUSTARD.smoke();
        NtmGas g = NtmGas.byFluid(fluid.getName().toLowerCase(Locale.ROOT));
        return g == null ? null : g.smoke();
    }

    /** A thrower's gas blob ended (aged or hit): its gas goes to its stream's cloud ({@link #blob}). */
    public static void blobEnded(EntityChemical chem, @Nullable Vec3 hit) {
        if (chem.isDead || !(chem.worldObj instanceof WorldServer level) || !on()) return;
        SmokeKind kind = kindOf(chem.getType());
        if (kind == null) return;
        EntityLivingBase thrower = chem.getThrower();
        int id = thrower != null ? thrower.getEntityId() : -1;
        double x = hit != null ? hit.xCoord : chem.posX, y = hit != null ? hit.yCoord : chem.posY, z = hit != null ? hit.zCoord : chem.posZ;
        blob(level, id, kind, x, y, z, chem.motionX, chem.motionY, chem.motionZ);
    }

    public static void tick(WorldServer level) {
        ChemCloudsBase.tick(level);
    }

    public static int spares(WorldServer level, SmokeClouds.Cloud c) {
        return ChemCloudsBase.spares(level, c);
    }

    public static void forget(WorldServer level) {
        ChemCloudsBase.forget(level);
    }

    public static int streams(WorldServer level) {
        return ChemCloudsBase.streams(level);
    }

    public static final class Reads implements ChemShots {
        // one of NTM's mists of each gas a level, never in the world: what its tick does to one in it is the rule
        private static final Map<World, EntityMist[]> MISTS = new WeakHashMap<>();

        @Override public boolean on() {
            // NTM's gas switch is core's (ChemCloudsBase)
            return SmokeClouds.enabled();
        }

        @Override public boolean feed(Object level, int id, double x, double y, double z, double dx, double dy, double dz, float scale) {
            return SmokeClouds.feed((WorldServer) level, id, Vec3.createVectorHelper(x, y, z), Vec3.createVectorHelper(dx, dy, dz), scale);
        }

        // the fluid itself is what 26.2's properties are: its traits are on it
        @Override public @Nullable Object ready(Object level, NtmGas gas) {
            FluidType f = fluid(gas);
            if (f == null) return null;
            return mist((World) level, gas) == null ? null : f;
        }

        @Override public float radPerMB(Object props) {
            FluidType f = (FluidType) props;
            if (!f.hasTrait(FT_VentRadiation.class)) return Float.NaN;
            return ((FT_VentRadiation) f.getTrait(FT_VentRadiation.class)).getRadPerMB();
        }

        // 26.2's cap of 5120 is not 1.7.10's to give: its chunk radiation takes the amount as it is
        @Override public void contaminate(Object level, int x, int y, int z, float amount) {
            ChunkRadiationManager.proxy.incrementRad((World) level, x, y, z, amount);
        }

        @Override public void mistAffect(Object level, NtmGas gas, Object props, Body b, float intensity) {
            EntityLivingBase e = (EntityLivingBase) EntityBody.entity(b);
            EntityMist mist = MISTS.get(level)[gas.ordinal()];
            mist.posX = e.posX;
            mist.posY = e.posY;
            mist.posZ = e.posZ;
            ((MistAccess) mist).gunfeel$affect(e, intensity);
        }

        @Override public void forget(Object level) {
            MISTS.remove(level);
        }

        private static @Nullable FluidType fluid(NtmGas gas) {
            FluidType f = Fluids.fromName(gas.fluid.toUpperCase(Locale.ROOT));
            return f == null || f == Fluids.NONE ? null : f;
        }

        private static @Nullable EntityMist mist(World level, NtmGas gas) {
            EntityMist[] m = MISTS.computeIfAbsent(level, l -> new EntityMist[NtmGas.values().length]);
            if (m[gas.ordinal()] == null) {
                FluidType f = fluid(gas);
                if (f == null) return null;
                m[gas.ordinal()] = new EntityMist(level).setType(f);
            }
            return m[gas.ordinal()];
        }
    }
}
