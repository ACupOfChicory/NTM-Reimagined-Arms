package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.hbm.inventory.fluid.Fluids;

import acup.gunfeel.CoreServices;
import acup.gunfeel.gas.ChemClouds;
import acup.gunfeel.gas.GasAttach;
import acup.gunfeel.gas.GasKind;
import acup.gunfeel.gas.GasServer;
import acup.gunfeel.gas.GasState;
import acup.gunfeel.gas.NtmGas;
import acup.gunfeel.gas.WpSmoke;
import acup.gunfeel.host.ChemShots;
import acup.gunfeel.host.GasBodies;
import acup.gunfeel.host.GasGround;
import acup.gunfeel.smoke.SmokeClouds;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/**
 * The gases' server in a running server: the ports wired, a pig in a chlorine cloud takes a dose, the dose saved with it
 * and read back, NTM's fluids and mists found, white phosphorus's smoke let out. Up at y 200 over the spawn.
 */
public final class GasCheck {
    private static final Logger LOG = LogManager.getLogger("GasCheck");
    private static final int Y = 200;

    private final WorldServer level;
    private final int x0, z0;
    private final List<String> wrong = new ArrayList<>();

    private GasCheck(WorldServer level) {
        this.level = level;
        x0 = level.getSpawnPoint().posX;
        z0 = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) {
        GasCheck c = new GasCheck(server.worldServerForDimension(0));
        c.ports();
        c.dose();
        c.ntm();
        SmokeClouds all = SmokeClouds.get(c.level);
        if (all != null) for (SmokeClouds.Cloud cloud : new ArrayList<>(all.clouds())) all.remove(cloud.id);
        if (!c.wrong.isEmpty()) throw new AssertionError(c.wrong.size() + " wrong:\n" + String.join("\n", c.wrong));
    }

    private void is(String what, Object want, Object got) {
        if (!want.equals(got)) wrong.add(what + ": want " + want + ", got " + got);
        else LOG.info("{}: {}", what, got);
    }

    private void ports() {
        is("GasGround", "Reads", CoreServices.load(GasGround.class, GasGround.MISSING).getClass().getSimpleName());
        is("GasBodies", "Reads", CoreServices.load(GasBodies.class, GasBodies.MISSING).getClass().getSimpleName());
        is("ChemShots", "Reads", CoreServices.load(ChemShots.class, ChemShots.MISSING).getClass().getSimpleName());
    }

    private void dose() {
        double x = x0 + 0.5, z = z0 + 0.5;
        EntityPig pig = new EntityPig(level);
        pig.setLocationAndAngles(x, Y, z, 0F, 0F);
        is("pig in", true, level.spawnEntityInWorld(pig));
        is("no state at first", true, GasAttach.existing(pig) == null);
        int id = SmokeClouds.spawn(level, x, Y + 0.5, z, 1, 0, 0, GasKind.CHLORINE.smoke(), 1F);
        is("chlorine let out", true, id >= 0);
        SmokeClouds all = SmokeClouds.get(level);
        long now = level.getTotalWorldTime();
        for (int k = 1; k <= 20; k++) all.tick(now + k, 1);
        for (int k = 0; k < 5; k++) GasServer.tick(level);
        GasState s = GasAttach.existing(pig);
        is("a state", true, s != null);
        float d = s == null ? 0F : s.dose[GasKind.CHLORINE.ordinal()];
        is("a chlorine dose", true, d > 0F);
        LOG.info("chlorine dose: {}", d);
        // saved with the pig and read back into another
        NBTTagCompound tag = new NBTTagCompound();
        pig.writeToNBT(tag);
        EntityPig again = new EntityPig(level);
        again.readFromNBT(tag);
        GasState back = GasAttach.existing(again);
        is("read back", true, back != null);
        is("the dose read back", d, back == null ? -1F : back.dose[GasKind.CHLORINE.ordinal()]);
        pig.setDead();
    }

    private void ntm() {
        is("chlorine's cloud", GasKind.CHLORINE.smoke(), ChemClouds.kindOf(Fluids.CHLORINE));
        is("mustard's cloud", GasKind.MUSTARD.smoke(), ChemClouds.kindOf(Fluids.MUSTARDGAS));
        is("water no cloud", true, ChemClouds.kindOf(Fluids.WATER) == null);
        ChemShots shots = CoreServices.load(ChemShots.class, ChemShots.MISSING);
        for (NtmGas g : NtmGas.values()) is(g.fluid + " ready", true, shots.ready(level, g) != null);
        is("steam vents no radiation", true, Float.isNaN(shots.radPerMB(shots.ready(level, NtmGas.STEAM))));
        // NTM's mist's tick on a pig, through MistAccess's invoker: hot steam scalds
        EntityPig pig = new EntityPig(level);
        pig.setLocationAndAngles(x0 + 0.5, Y, z0 + 0.5, 0F, 0F);
        level.spawnEntityInWorld(pig);
        float hp = pig.getHealth();
        shots.mistAffect(level, NtmGas.ULTRAHOT_STEAM, shots.ready(level, NtmGas.ULTRAHOT_STEAM), acup.gunfeel.EntityBody.of(pig), 1F);
        LOG.info("pig after the mist: {} of {}", pig.getHealth(), hp);
        is("the mist hurt", true, pig.getHealth() < hp);
        pig.setDead();
        // the phosgene creeper's blast: our cloud, not NTM's mist (MixinPhosgeneCreeper)
        com.hbm.entity.mob.EntityCreeperPhosgene creeper = new com.hbm.entity.mob.EntityCreeperPhosgene(level);
        creeper.setLocationAndAngles(x0 + 0.5, Y, z0 - 20.5, 0F, 0F);
        level.spawnEntityInWorld(creeper);
        SmokeClouds all = SmokeClouds.of(level);
        int before = all.clouds().size();
        creeper.func_146077_cc();
        boolean phosgene = false;
        for (SmokeClouds.Cloud c : all.clouds()) phosgene |= c.kind() == GasKind.PHOSGENE.smoke();
        is("the creeper's phosgene cloud", true, phosgene && all.clouds().size() > before);
        int mists = 0;
        for (Object o : level.loadedEntityList) if (o instanceof com.hbm.entity.effect.EntityMist m && !m.isDead) mists++;
        is("no NTM mist", 0, mists);
        is("white phosphorus mushroom", true, WpSmoke.mushroom(level, x0 + 0.5, Y + 0.5, z0 + 20.5, 1F));
    }
}
