package acup.gunfeel;

import acup.gunfeel.ai.Stance;
import acup.gunfeel.mixins.early.EntitySize;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.AxisAlignedBB;
import net.minecraftforge.event.entity.player.PlayerEvent;

/**
 * What 26.2's game does with a pose and 1.7.10's does not know: the box and the eyes of a stance ({@link Stance}), a
 * player kept low while there is no room to stand up, and the clients told of it. Standing up from under a low ceiling
 * waits for room, on the server and on the player's own client by the same rule and from the same place.
 *
 * <p>A player's eyes go by Forge's eyeHeight, which the game's own rays, NTM's shots and its water and block checks
 * read. yOffset stays: the movement packets and the box are counted from it.
 */
public final class Stances {
    /** how much lower a lying player's eyes are */
    public static final float DOWN = 1.62F - Stance.PRONE_EYE;

    /** server -> client: an entity the player sees took the stance; the player's own body its client keeps itself */
    static final Net.Kind<Took> KIND = Net.toClient("stance", (p, out) -> {
        out.writeVarIntToBuffer(p.id);
        out.writeByte(p.stance);
    }, in -> new Took(in.readVarIntFromBuffer(), in.readByte()), p -> Client.took(p));

    record Took(int id, byte stance) {
    }

    private Stances() {
    }

    /** The entity's box and eyes are this stance's now; on the server those who see it are told. */
    public static void take(EntityLivingBase e, byte s) {
        EntityBody b = (EntityBody) EntityBody.of(e);
        byte was = b.kept();
        if (was == s) return;
        float from = b.height(was), to = b.height(s);
        // asleep or dead the game has given it another box, which stays
        boolean ours = Math.abs(e.height - from) < 1E-3F;
        b.stance(s);
        if (ours) ((EntitySize) e).gunfeel$setSize(e.width, to);
        if (e instanceof EntityPlayer p) p.eyeHeight += (was == Stance.PRONE ? DOWN : 0F) - (s == Stance.PRONE ? DOWN : 0F);
        if (!e.worldObj.isRemote) KIND.tracking(e, new Took(e.getEntityId(), s));
    }

    // ---- a player's (26.2: Player.setForcedPose and updatePlayerPose)

    /** the player is to lie, whatever it does */
    public static boolean forced(EntityPlayer p) {
        return ((EntityBody) EntityBody.of(p)).forced;
    }

    /** The player is to lie or no longer to; it gets up at once if there is room, else once there is. */
    public static void force(EntityPlayer p, boolean lie) {
        EntityBody b = (EntityBody) EntityBody.of(p);
        b.forced = lie;
        if (lie) b.getsUp = true;
        tick(p);
    }

    /** Standing now, room or not: another world. */
    public static void stand(EntityPlayer p) {
        EntityBody b = (EntityBody) EntityBody.of(p);
        b.forced = b.getsUp = false;
        take(p, Stance.STAND);
    }

    /** Each tick of a player by the side that moves it (the server; on a client its own player only). */
    public static void tick(EntityPlayer p) {
        EntityBody b = (EntityBody) EntityBody.of(p);
        // lying by force() only: another player's stance on a client is the server's to end
        if (!b.getsUp) return;
        if (b.forced) {
            take(p, Stance.PRONE);
        } else if (!p.isEntityAlive() || p.isPlayerSleeping() || room(p)) {
            b.getsUp = false;
            take(p, Stance.STAND);
        }
    }

    /** nothing of the level is in the way of the player's standing box */
    private static boolean room(EntityPlayer p) {
        double[] t = new double[6];
        EntityBody.of(p).typeBox(t);
        double e = 1E-7;
        return p.worldObj.func_147461_a(AxisAlignedBB.getBoundingBox(t[0] + e, t[1] + e, t[2] + e, t[3] - e, t[4] - e, t[5] - e)).isEmpty();
    }

    public static final class Events {
        // after the packets that make the entity on the player's client
        @SubscribeEvent
        public void seen(PlayerEvent.StartTracking e) {
            if (!(e.target instanceof EntityLivingBase seen) || !(e.entityPlayer instanceof EntityPlayerMP player)) return;
            byte s = ((EntityBody) EntityBody.of(seen)).kept();
            if (s != Stance.STAND) KIND.to(player, new Took(seen.getEntityId(), s));
        }
    }

    // the client's classes, loaded with its first packet
    private static final class Client {
        static void took(Took p) {
            Minecraft mc = Minecraft.getMinecraft();
            Entity e = mc.theWorld == null ? null : mc.theWorld.getEntityByID(p.id);
            if (e instanceof EntityLivingBase l && e != mc.thePlayer && p.stance >= Stance.STAND && p.stance <= Stance.PRONE) take(l, p.stance);
        }
    }
}
