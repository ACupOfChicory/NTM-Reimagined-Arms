package acup.gunfeel.smoke;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import cpw.mods.fml.common.event.FMLServerStartingEvent;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.Entity;
import net.minecraft.util.ChatComponentText;
import net.minecraft.util.ChunkCoordinates;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.util.Vec3;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

/**
 * Server, the operator's hand tool (operators only); clouds in play come from the GL-54's smoke and gas grenades (26.2:
 * SmokeCommand):
 * <pre>
 * /gunsmoke                         a cloud where the player looks (the cell in front of the block hit), fanned along the look
 * /gunsmoke at x y z [count] [step] count clouds from x y z, step blocks apart along x
 * /gunsmoke kind name               the same of another kind (smoke, chlorine, phosgene, mustard, acid)
 * /gunsmoke clear                   every cloud of the level gone
 * /gunsmoke info                    clouds and the server's time on them
 * </pre>
 */
public final class SmokeCommand extends CommandBase {
    private static final double REACH = 64, MISS = 16, BACK = 0.3;

    /** In the server's start (FMLServerStartingEvent). */
    public static void register(FMLServerStartingEvent e) {
        e.registerServerCommand(new SmokeCommand());
    }

    @Override
    public String getCommandName() {
        return "gunsmoke";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/gunsmoke [clear|info|at <x> <y> <z> [count] [step]|kind <name>]";
    }

    /** operators only (26.2: game masters) */
    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        String sub = args.length == 0 ? "" : args[0];
        switch (sub) {
            case "" -> look(sender, SmokeKind.SMOKE);
            case "clear" -> clear(sender);
            case "info" -> info(sender);
            case "at" -> at(sender, args);
            case "kind" -> {
                SmokeKind k = args.length < 2 ? null : SmokeKind.byName(args[1]);
                look(sender, k == null ? SmokeKind.SMOKE : k);
            }
            default -> throw new WrongUsageException(getCommandUsage(sender));
        }
    }

    @Override
    public List<String> addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) return getListOfStringsMatchingLastWord(args, "clear", "info", "at", "kind");
        return null;
    }

    private static WorldServer level(ICommandSender sender) {
        World w = sender.getEntityWorld();
        if (!(w instanceof WorldServer level)) throw new CommandException("No level here");
        return level;
    }

    // the server's key turns smoke off: say so, rather than blaming the spot
    private static boolean off(ICommandSender sender) {
        if (SmokeClouds.enabled()) return false;
        throw new CommandException("Smoke is off on this server (smoke = false in config/ntm-gunfeel-server.properties)");
    }

    // the eyes and the look of an entity; of anything else (a command block) its place, looking south
    private static Vec3 eye(ICommandSender sender) {
        if (sender instanceof Entity e) return Vec3.createVectorHelper(e.posX, e.posY + e.getEyeHeight(), e.posZ);
        ChunkCoordinates c = sender.getPlayerCoordinates();
        return Vec3.createVectorHelper(c.posX + 0.5, c.posY + 0.5, c.posZ + 0.5);
    }

    private static Vec3 look(ICommandSender sender) {
        return sender instanceof Entity e ? e.getLookVec() : Vec3.createVectorHelper(0, 0, 1);
    }

    private static void look(ICommandSender sender, SmokeKind kind) {
        if (off(sender)) return;
        WorldServer level = level(sender);
        Vec3 eye = eye(sender), dir = look(sender);
        Vec3 far = eye.addVector(dir.xCoord * REACH, dir.yCoord * REACH, dir.zCoord * REACH);
        // liquids stop the look too (26.2: ClipContext.Fluid.ANY); the copies: rayTraceBlocks moves its first point
        MovingObjectPosition hit = level.rayTraceBlocks(Vec3.createVectorHelper(eye.xCoord, eye.yCoord, eye.zCoord), far, true);
        Vec3 at = hit == null || hit.typeOfHit != MovingObjectPosition.MovingObjectType.BLOCK
                ? eye.addVector(dir.xCoord * MISS, dir.yCoord * MISS, dir.zCoord * MISS)
                : hit.hitVec.addVector(-dir.xCoord * BACK, -dir.yCoord * BACK, -dir.zCoord * BACK);
        int id = SmokeClouds.spawn(level, at, dir, kind, 1F);
        if (id < 0) throw new CommandException("No smoke: the point is shut in");
        sender.addChatMessage(new ChatComponentText("Smoke cloud " + id + " at " + String.format(Locale.ROOT, "%.1f %.1f %.1f", at.xCoord, at.yCoord, at.zCoord)));
    }

    private static void at(ICommandSender sender, String[] args) {
        if (args.length < 4 || args.length > 6) throw new WrongUsageException("/gunsmoke at <x> <y> <z> [count] [step]");
        if (off(sender)) return;
        WorldServer level = level(sender);
        Vec3 here = eye(sender);
        double x = func_110666_a(sender, here.xCoord, args[1]), y = func_110666_a(sender, here.yCoord, args[2]), z = func_110666_a(sender, here.zCoord, args[3]);
        int count = args.length > 4 ? parseIntBounded(sender, args[4], 1, SmokeClouds.LIMIT) : 1;
        float step = args.length > 5 ? (float) parseDoubleBounded(sender, args[5], 0, 64) : args.length > 4 ? 12F : 0F;
        Vec3 dir = look(sender);
        int made = 0;
        for (int i = 0; i < count; i++)
            if (SmokeClouds.spawn(level, x + i * step, y, z, dir.xCoord, dir.yCoord, dir.zCoord, SmokeKind.SMOKE, 1F) >= 0) made++;
        sender.addChatMessage(new ChatComponentText(made + " smoke clouds"));
    }

    private static void clear(ICommandSender sender) {
        WorldServer level = level(sender);
        SmokeClouds all = SmokeClouds.get(level);
        int n = 0;
        if (all != null) for (SmokeClouds.Cloud cloud : new ArrayList<>(all.clouds())) {
            all.remove(cloud.id);
            SmokeNet.ended(level, cloud);
            n++;
        }
        sender.addChatMessage(new ChatComponentText(n + " smoke clouds cleared"));
    }

    private static void info(ICommandSender sender) {
        SmokeClouds all = SmokeClouds.get(level(sender));
        int n = all == null ? 0 : all.clouds().size();
        sender.addChatMessage(new ChatComponentText(n + " smoke clouds; server " + SmokeClouds.serverCost()));
    }
}
