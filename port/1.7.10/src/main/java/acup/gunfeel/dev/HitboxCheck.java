package acup.gunfeel.dev;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.mojang.authlib.GameProfile;

import acup.gunfeel.ModelBox;
import acup.gunfeel.ModelHits;
import acup.gunfeel.ModelPosePayload;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Vec3;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;

/**
 * The server's model hitboxes (ModelHits on core's ModelHitsBase) in a running server: a zombie with no pose is hit by
 * its box; with a pose of one head-high cube, a shot at the cube hits it and a shot at the legs misses, the box around
 * them or not; a pose from a player's packet (ModelPosePayload) is taken under ModelHits.uuid and refused under another.
 */
public final class HitboxCheck {
    private static final Logger LOG = LogManager.getLogger("HitboxCheck");
    private static final int Y = 220;

    private final WorldServer level;
    private final int x, z;
    private final List<String> wrong = new ArrayList<>();

    private HitboxCheck(WorldServer level) {
        this.level = level;
        x = level.getSpawnPoint().posX;
        z = level.getSpawnPoint().posZ;
    }

    public static void run(MinecraftServer server) {
        HitboxCheck c = new HitboxCheck(server.worldServerForDimension(0));
        c.kept();
        c.sent();
        c.report();
        c.mesh();
        for (String w : c.wrong) LOG.error("wrong: {}", w);
        if (!c.wrong.isEmpty()) throw new AssertionError(c.wrong.size() + " wrong");
    }

    private void is(String what, Object want, Object got) {
        if (!java.util.Objects.equals(want, got)) wrong.add(what + ": " + got + ", not " + want);
    }

    private EntityZombie zombie(double dx) {
        EntityZombie e = new EntityZombie(level);
        e.setPositionAndRotation(x + dx + 0.5, Y, z + 0.5, 0F, 0F);
        e.renderYawOffset = e.prevRenderYawOffset = 0F;
        e.rotationYawHead = 0F;
        level.spawnEntityInWorld(e);
        return e;
    }

    /** a cube 0.5 wide around the model's axis from 1.5 to 2.0 over the feet (the head of a zombie 1.95 tall) */
    private static List<ModelBox> head() {
        return List.of(new ModelBox("root/head", -0.25, 1.5, -0.25, 0.5, 0, 0, 0, 0.5, 0, 0, 0, 0.5));
    }

    // a shot from the west along x, at a height over the feet: where it meets the zombie's model or box, or null
    private Vec3 shot(EntityZombie e, double over) {
        double feet = e.posY - e.yOffset;
        Vec3 from = Vec3.createVectorHelper(e.posX - 3, feet + over, e.posZ), to = Vec3.createVectorHelper(e.posX + 3, feet + over, e.posZ);
        return ModelHits.clip(e, from, to, e.boundingBox).orElse(null);
    }

    private void kept() {
        EntityZombie e = zombie(0);
        try {
            is("enabled", true, ModelHits.enabled());
            Vec3 bare = shot(e, 0.5);
            is("no pose: the box is hit", true, bare != null && Math.abs(bare.xCoord - (e.posX - e.width / 2)) < 1e-6);
            ModelHits.put(level, e, e.renderYawOffset, head());
            is("a pose kept", true, ModelHits.hasPose(e));
            Vec3 head = shot(e, 1.75);
            is("the head is hit at its west side", true, head != null && Math.abs(head.xCoord - (e.posX - 0.25)) < 1e-6);
            is("the legs: no cube, a miss", null, shot(e, 0.5));
            is("over the cube: a miss", null, shot(e, 2.2));
            e.width = 1.5F;
            e.height = 3F;
            is("another size: the pose is not taken", true, shot(e, 0.5) != null);
        } finally {
            e.setDead();
        }
    }

    // the client's report of its hits: the most there may be goes as packets a client may send (32 767 bytes)
    private void report() {
        List<acup.gunfeel.HitReport.Entry> entries = new ArrayList<>();
        for (int i = 0; i < acup.gunfeel.HitReport.MAX_ENTRIES; i++) {
            List<acup.gunfeel.HitReport.Claim> claims = new ArrayList<>();
            for (int j = 0; j < acup.gunfeel.HitReport.MAX_CLAIMS; j++)
                claims.add(new acup.gunfeel.HitReport.Claim(Integer.MAX_VALUE, 1F, new acup.gunfeel.Vec3d(1e7, 255, -1e7), (byte) 1));
            entries.add(new acup.gunfeel.HitReport.Entry(Integer.MAX_VALUE, Float.POSITIVE_INFINITY, claims));
        }
        List<acup.gunfeel.HitReportPayload> packets = acup.gunfeel.HitReportPayload.of(entries);
        int bullets = 0, largest = 0;
        for (acup.gunfeel.HitReportPayload p : packets) {
            bullets += p.entries().size();
            largest = Math.max(largest, acup.gunfeel.HitReportPayload.size(p));
        }
        is("every bullet reported", acup.gunfeel.HitReport.MAX_ENTRIES, bullets);
        is("more than one packet", true, packets.size() > 1);
        is("a packet fits, " + largest + " bytes", true, largest <= 32_767 - 256);
    }

    // a mesh from a client: the largest fits a packet; one whose id is not its hash is refused, a true one kept
    private void mesh() {
        java.util.Random r = new java.util.Random(1710);
        float[] most = new float[acup.gunfeel.ModelMesh.MAX_TRIANGLES * 9];
        for (int i = 0; i < most.length; i++) most[i] = r.nextFloat();
        long id = new acup.gunfeel.ModelMesh(most).id();
        int size = acup.gunfeel.ModelMeshPayload.size(new acup.gunfeel.ModelMeshPayload(id, most));
        is("the largest mesh fits a packet, " + size + " bytes", true, size <= 32_767 - 256);
        float[] one = {0, 0, 0, 1, 0, 0, 0, 1, 0.5F};
        long oneId = new acup.gunfeel.ModelMesh(one).id();
        java.util.UUID player = java.util.UUID.randomUUID();
        is("a mesh under another id refused", false, new acup.gunfeel.ModelMeshPayload(oneId + 1, one).receive(player));
        is("a true mesh kept", true, new acup.gunfeel.ModelMeshPayload(oneId, one).receive(player) && acup.gunfeel.ModelMesh.get(oneId) != null);
    }

    private void sent() {
        EntityZombie e = zombie(4), other = zombie(8);
        FakePlayer p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "hitbox_check"));
        p.setPosition(x + 0.5, Y, z + 0.5);
        try {
            double feet = e.posY - e.yOffset;
            ModelHits.receive(p, new ModelPosePayload(e.getEntityId(), ModelHits.uuid(e), e.posX, feet, e.posZ, e.renderYawOffset, head()));
            is("a player's pose taken", true, ModelHits.hasPose(e));
            is("its legs missed", null, shot(e, 0.5));
            ModelHits.receive(p, new ModelPosePayload(other.getEntityId(), other.getUniqueID(), other.posX, other.posY, other.posZ,
                    other.renderYawOffset, head()));
            is("a pose under the mob's own UUID refused", false, ModelHits.hasPose(other));
        } finally {
            e.setDead();
            other.setDead();
        }
    }
}
