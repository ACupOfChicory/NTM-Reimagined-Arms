package acup.gunfeel.gas;

import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import com.hbm.entity.effect.MistEntity;
import com.hbm.entity.projectile.ChemicalEntity;
import com.hbm.handler.radiation.RadiationSystemNT;
import com.hbm.inventory.fluid.NTMFluidProperties;
import com.hbm.inventory.fluid.NTMFluidProperty;
import com.hbm.inventory.fluid.trait.RadiationReleaseTrait;

import acup.gunfeel.EntityBody;
import acup.gunfeel.host.Body;
import acup.gunfeel.host.ChemShots;
import acup.gunfeel.host.Hook;
import acup.gunfeel.host.HookPoint;
import acup.gunfeel.mixin.MistAccess;
//? if >=26 {
import acup.gunfeel.mixin.MistCloudAccess;
//?}
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

/**
 * NTM's gas weapons let this mod's clouds out, on the server (system {@code ntm_gas}; with smoke off, as NTM had it):
 *
 * <ul>
 * <li>the phosgene creeper's blast: a phosgene cloud ({@link GasKind#PHOSGENE}, doses and the gas mask) the size of
 * NTM's mist of it (10 by 5 blocks), {@link #CREEPER_SCALE} of a grenade, in place of the mist;
 * <li>the chemical thrower: where a gas blob of its stream ends (3 s on, or in a wall) its gas is left as a cloud,
 * half a grenade a second of stream ({@link #PER_BLOB} a blob, a blob a tick). Chlorine, phosgene and mustard are this
 * mod's gases; steam, oxygen, UF6, PuF6 and waste gas are {@link NtmGas} clouds that do what NTM's mist of the fluid
 * does ({@link #affect}). The blobs of one stream are gathered {@link #GATHER} ticks and go out together, the first as
 * a cloud and the next ones feeding it while it takes feeds and they land near it: at most two events a second a
 * stream, and a full tank (50 s) makes about a dozen clouds. A stream's cloud leaves its own thrower alone until
 * {@link ChemSpare#SPARE} ticks after the last of their gas is out of it, as NTM's stream does, and then hurts them as
 * it does anyone.
 * </ul>
 *
 * The stream itself (its damage and look) is NTM's. The streams, the shares and every decision are core's
 * {@link ChemCloudsBase}; here the facades the mixins and the stand call, and {@link Reads}, the game's side.
 */
public final class ChemClouds extends ChemCloudsBase {
    private ChemClouds() {
    }

    /**
     * The phosgene creeper went off at {@code at}: its cloud is let out. False (nothing let out, NTM's mist goes as it
     * was) with smoke off or the spot shut in.
     */
    public static boolean creeper(ServerLevel level, Vec3 at) {
        return ChemCloudsBase.creeper(level, at.x, at.y, at.z);
    }

    /** The cloud kind a fluid's gas blob leaves, or null (not a gas this mod makes clouds of). */
    public static SmokeKind kindOf(Fluid fluid) {
        if (fluid == null || ChemicalEntity.getStyleFromType(fluid) != ChemicalEntity.ChemicalStyle.GAS) return null;
        Identifier id = BuiltInRegistries.FLUID.getKey(fluid);
        if (!"hbm".equals(id.getNamespace())) return null;
        return switch (id.getPath()) {
            case "chlorine" -> GasKind.CHLORINE.smoke();
            case "phosgene" -> GasKind.PHOSGENE.smoke();
            case "mustardgas" -> GasKind.MUSTARD.smoke();
            default -> {
                NtmGas g = NtmGas.byFluid(id.getPath());
                yield g == null ? null : g.smoke();
            }
        };
    }

    /** A chemical thrower's blob is about to go (its age is up, or it hit a block at {@code hit}, null for its own place). */
    public static void blobEnded(ChemicalEntity chem, Vec3 hit) {
        if (chem.isRemoved() || !(chem.level() instanceof ServerLevel level) || !on()) return;
        SmokeKind kind = kindOf(chem.getChemType());
        if (kind == null) return;
        LivingEntity thrower = chem.getThrower();
        int id = thrower != null ? thrower.getId() : -1;
        Vec3 at = hit != null ? hit : chem.position();
        Vec3 v = chem.getDeltaMovement();
        blob(level, id, kind, at.x, at.y, at.z, v.x, v.y, v.z);
    }

    /** Once a level tick: the gathered blobs go out, and the NTM gases' clouds do their work. */
    @Hook(HookPoint.GAS_SERVER_TICK)
    public static void tick(ServerLevel level) {
        ChemCloudsBase.tick(level);
    }

    /** The entity a cloud spares now (its own thrower, for a while: {@link ChemSpare}), or -1. */
    public static int spares(ServerLevel level, SmokeClouds.Cloud c) {
        return ChemCloudsBase.spares(level, c);
    }

    /** Forgets a level's streams and doses (it unloads). */
    public static void forget(ServerLevel level) {
        ChemCloudsBase.forget(level);
    }

    /** For the stand: how many streams gather now. */
    public static int streams(ServerLevel level) {
        return ChemCloudsBase.streams(level);
    }

    /** The game's side of {@link ChemCloudsBase}: each method one thing the old ChemClouds did in the game. */
    public static final class Reads implements ChemShots {
        // one of NTM's mists of each gas a level, never in the world: what its tick does to one in it is the rule
        private static final Map<ServerLevel, MistEntity[]> MISTS = new WeakHashMap<>();

        @Override public boolean on() {
            // NTM's gas switch is core's (ChemCloudsBase)
            return SmokeClouds.enabled(acup.gunfeel.gas.GasKind.PHOSGENE.smoke());
        }

        @Override public boolean feed(Object level, int id, double x, double y, double z, double dx, double dy, double dz, float scale) {
            return SmokeClouds.feed((ServerLevel) level, id, new Vec3(x, y, z), new Vec3(dx, dy, dz), scale);
        }

        @Override public @Nullable Object ready(Object level, NtmGas gas) {
            NTMFluidProperty prop = property(gas);
            if (prop == null) return null;
            return mist((ServerLevel) level, gas) == null ? null : prop;
        }

        @Override public float radPerMB(Object props) {
            NTMFluidProperty prop = (NTMFluidProperty) props;
            if (!prop.hasTrait(RadiationReleaseTrait.class)) return Float.NaN;
            RadiationReleaseTrait vent = prop.getTrait(RadiationReleaseTrait.class);
            //? if >=26 {
            return vent.perMb();
            //?} else {
            /*return vent.getRadPerMB();
            *///?}
        }

        @Override public void contaminate(Object level, int x, int y, int z, float amount) {
            RadiationSystemNT.incrementRad((ServerLevel) level, new BlockPos(x, y, z), amount, 5120.0);
        }

        @Override public void mistAffect(Object level, NtmGas gas, Object props, Body b, float intensity) {
            LivingEntity e = (LivingEntity) EntityBody.entity(b);
            MistEntity mist = MISTS.get(level)[gas.ordinal()];
            mist.setPos(e.getX(), e.getY(), e.getZ());
            //? if >=26 {
            ((MistCloudAccess) ((MistAccess) mist).gunfeel$memo().get(mist.getFluid())).gunfeel$contact().touch(mist, (ServerLevel) level, e, intensity);
            //?} else {
            /*((MistAccess) mist).gunfeel$affect((ServerLevel) level, e, (NTMFluidProperty) props, intensity);
            *///?}
        }

        @Override public void forget(Object level) {
            MISTS.remove(level);
        }

        private static NTMFluidProperty property(NtmGas gas) {
            Fluid f = fluid(gas);
            return f == null ? null : NTMFluidProperties.get(f);
        }

        private static Fluid fluid(NtmGas gas) {
            return BuiltInRegistries.FLUID.getOptional(Identifier.fromNamespaceAndPath("hbm", gas.fluid)).orElse(null);
        }

        private static MistEntity mist(ServerLevel level, NtmGas gas) {
            MistEntity[] m = MISTS.computeIfAbsent(level, l -> new MistEntity[NtmGas.values().length]);
            if (m[gas.ordinal()] == null) {
                Fluid f = fluid(gas);
                if (f == null) return null;
                m[gas.ordinal()] = new MistEntity(level).setType(f);
            }
            return m[gas.ordinal()];
        }
    }
}
