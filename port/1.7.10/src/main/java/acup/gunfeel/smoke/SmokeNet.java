package acup.gunfeel.smoke;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import net.minecraft.entity.player.EntityPlayerMP;

/** The smoke's network (26.2: SmokeNet): a grid packed and read. */
// STUB (the smoke's server part): the events to the players watching a chunk, the checks and the answer to a resync come
// with that part, which takes this file's place.
public final class SmokeNet {
    private SmokeNet() {
    }

    /** A client asked for a cloud's grid. */
    public static void resync(EntityPlayerMP player, SmokePayloads.Resync p) {
    }

    public static byte[] encode(SmokeGrid g) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
            g.write(out);
        }
        return bytes.toByteArray();
    }

    public static void decode(SmokeGrid g, byte[] data) throws IOException {
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)))) {
            g.read(in);
        }
    }
}
