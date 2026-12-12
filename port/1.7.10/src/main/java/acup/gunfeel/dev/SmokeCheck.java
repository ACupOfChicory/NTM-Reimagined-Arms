package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import acup.gunfeel.CoreServices;
import acup.gunfeel.EntityBody;
import acup.gunfeel.ReaimTimes;
import acup.gunfeel.host.BodyControl;
import acup.gunfeel.smoke.SmokeClouds;
import acup.gunfeel.smoke.SmokeKind;
import acup.gunfeel.smoke.SmokeMask;
import acup.gunfeel.smoke.SmokeSightBase;
import cpw.mods.fml.relauncher.ReflectionHelper;
import net.minecraft.block.Block;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

/**
 * The smoke's server in a running server: what closes a cell to smoke, a cloud let out over the spawn, stepped, stirred
 * by a bullet's path and cleared. Up at y 200 over the spawn, the blocks it sets put back after.
 */
public final class SmokeCheck {
    private static final Logger LOG = LogManager.getLogger("SmokeCheck");
    private static final int Y = 200;

    private final WorldServer level;
    private final int x0, z0;
    private final List<String> wrong = new ArrayList<>();

    private SmokeCheck(WorldServer level) {
        this.level = level;
        x0 = level.getSpawnPoint().posX;
        z0 = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) {
        SmokeCheck c = new SmokeCheck(server.worldServerForDimension(0));
        try {
            c.mask();
            c.cloud();
            c.sight();
            c.command(server);
        } finally {
            c.clearBlocks();
        }
        if (!c.wrong.isEmpty()) throw new AssertionError(c.wrong.size() + " wrong:\n" + String.join("\n", c.wrong));
    }

    private void is(String what, Object want, Object got) {
        if (!want.equals(got)) wrong.add(what + ": want " + want + ", got " + got);
        else LOG.info("{}: {}", what, got);
    }

    private boolean closedWith(Block b, int meta) {
        level.setBlock(x0, Y, z0, b, meta, 2);
        return SmokeMask.closed(level, x0, Y, z0);
    }

    private void mask() {
        is("air", false, closedWith(Blocks.air, 0));
        is("stone", true, closedWith(Blocks.stone, 0));
        is("water", true, closedWith(Blocks.water, 0));
        is("glass pane", true, closedWith(Blocks.glass_pane, 0));
        is("iron bars", false, closedWith(Blocks.iron_bars, 0));
        is("wall", true, closedWith(Blocks.cobblestone_wall, 0));
        is("torch", false, closedWith(Blocks.torch, 5));
        is("trapdoor shut", true, closedWith(Blocks.trapdoor, 0));
        is("trapdoor open", false, closedWith(Blocks.trapdoor, 4));
        // a door: its lower half says whether it is open, the upper asks the lower
        level.setBlock(x0, Y + 1, z0, Blocks.wooden_door, 8, 2);
        is("door shut", true, closedWith(Blocks.wooden_door, 0));
        is("door shut, upper", true, SmokeMask.closed(level, x0, Y + 1, z0));
        is("door open", false, closedWith(Blocks.wooden_door, 4));
        is("door open, upper", false, SmokeMask.closed(level, x0, Y + 1, z0));
        clearBlocks();
        is("below the world", true, SmokeMask.closed(level, x0, -1, z0));
        is("above the world", false, SmokeMask.closed(level, x0, 300, z0));
        is("chunk not loaded", true, SmokeMask.closed(level, x0 + 1_000_000, Y, z0));
    }

    private void cloud() {
        is("smoke on", true, SmokeClouds.enabled());
        double x = x0 + 0.5, y = Y + 0.5, z = z0 + 0.5;
        int id = SmokeClouds.spawn(level, x, y, z, 1, 0, 0, SmokeKind.SMOKE, 1F);
        is("spawned", true, id >= 0);
        SmokeClouds all = SmokeClouds.get(level);
        SmokeClouds.Cloud c = all == null ? null : all.cloud(id);
        is("kept", true, c != null);
        if (c == null) return;
        is("origin", x0 + " " + Y + " " + z0, c.originX + " " + c.originY + " " + c.originZ);
        long now = level.getTotalWorldTime();
        // the level's tick steps a cloud up to its age at the game time: here, inside one tick, the time is moved on by hand
        for (int k = 1; k <= 40; k++) all.tick(now + k, 1);
        is("stepped", 40, c.grid.age());
        float depth = all.opticalDepth(x - 10, y, z, x + 10, y, z);
        is("smoke across", true, depth > 0F);
        LOG.info("optical depth across: {}", depth);
        int stirred = SmokeClouds.stir(level, new SmokeClouds.Stir(0, false, x - 10, y, z, x + 10, y, z, 0F, 0.5F), k -> true);
        is("stirred", 1, stirred);
        int n = 0;
        for (SmokeClouds.Cloud gone : new ArrayList<>(all.clouds())) {
            all.remove(gone.id);
            n++;
        }
        is("cleared", 1, n);
        is("none left", true, all.isEmpty());
    }

    // a mob loses its target behind thick smoke: the game's own look (NTM's and the game's mobs) and the AI's ray
    private void sight() {
        EntityZombie looker = zombie(x0 - 9.5), target = zombie(x0 + 10.5);
        is("a zombie sees another through clear air", true, looker.canEntityBeSeen(target));
        is("so does the AI", true, aiSees(looker, target));
        double ex = looker.posX, ey = looker.posY + looker.getEyeHeight(), ez = looker.posZ;
        long now = level.getTotalWorldTime() + 40;
        float depth = 0F;
        for (int i = 0; i < 12 && depth <= 4F; i++) {
            SmokeClouds.spawn(level, x0 + 0.5, ey, ez, 1, 0, 0, SmokeKind.SMOKE, 1F);
            SmokeClouds all = SmokeClouds.get(level);
            for (int k = 1; k <= 5; k++) all.tick(++now, 1);
            depth = all.opticalDepth(ex, ey, ez, target.posX, ey, target.posZ);
        }
        is("thick enough to hide behind", true, depth > 4F);
        is("a zombie sees another through it: smokeBlocksMobSight is off by default", true, looker.canEntityBeSeen(target));
        hideBehindSmoke(true);
        try {
            is("a zombie sees another through it with the setting on", false, looker.canEntityBeSeen(target));
            is("does the AI", false, aiSees(looker, target));
        } finally {
            hideBehindSmoke(false);
        }
        SmokeClouds all = SmokeClouds.get(level);
        for (SmokeClouds.Cloud gone : new ArrayList<>(all.clouds())) all.remove(gone.id);
    }

    /** smokeBlocksMobSight as if the server's file had it; the numbers already read are read again */
    private static void hideBehindSmoke(boolean on) {
        Map<String, String> file = ReflectionHelper.getPrivateValue(ReaimTimes.class, null, "VALUES");
        if (on) file.put(SmokeSightBase.KEY, "true");
        else file.remove(SmokeSightBase.KEY);
        Map<String, Float> read = ReflectionHelper.getPrivateValue(ReaimTimes.class, null, "NUMBERS");
        read.clear();
    }

    private EntityZombie zombie(double x) {
        EntityZombie m = new EntityZombie(level);
        m.setLocationAndAngles(x, Y, z0 + 0.5, 0F, 0F);
        return m;
    }

    private static boolean aiSees(EntityZombie from, EntityZombie to) {
        return CoreServices.load(BodyControl.class, BodyControl.MISSING).sees(EntityBody.of(from), EntityBody.of(to));
    }

    // the operator's command, as the server's console types it
    private void command(MinecraftServer server) {
        var commands = server.getCommandManager();
        is("/gunsmoke at", 1, commands.executeCommand(server, "gunsmoke at " + x0 + " " + Y + " " + z0 + " 2 12"));
        SmokeClouds all = SmokeClouds.get(level);
        is("two clouds from the command", 2, all == null ? 0 : all.clouds().size());
        is("/gunsmoke info", 1, commands.executeCommand(server, "gunsmoke info"));
        is("/gunsmoke clear", 1, commands.executeCommand(server, "gunsmoke clear"));
        is("none left after clear", true, all == null || all.isEmpty());
    }

    private void clearBlocks() {
        level.setBlock(x0, Y + 1, z0, Blocks.air, 0, 2);
        level.setBlock(x0, Y, z0, Blocks.air, 0, 2);
    }
}
