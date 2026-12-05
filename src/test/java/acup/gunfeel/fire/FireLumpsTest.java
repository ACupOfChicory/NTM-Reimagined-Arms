package acup.gunfeel.fire;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * The lumps' news to the client comes as it went (FireLumpsPayload); a changed block takes the fire on it and in it, not
 * the fire beside it (FireFuel.dropOn, FireCubes.killOver).
 */
class FireLumpsTest {
    @Test
    void payloadComesAsItWent() {
        var events = List.of(new FireLumpsPayload.Event(FireLumpsPayload.BORN, 7, (byte) 0, 1.5, 64.25, -3.75, 0.1F, -0.2F, 0.3F, (byte) -1),
                new FireLumpsPayload.Event(FireLumpsPayload.LANDED, 7, (byte) 0, 2.5, 64.0, -3.0, 0F, 0F, 0F, (byte) 1),
                new FireLumpsPayload.Event(FireLumpsPayload.BORN, 9, (byte) 1, -10.0, 70.5, 4.0, 0F, 0F, 0F, (byte) 4), FireLumpsPayload.Event.gone(3));
        RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        FireLumpsPayload.CODEC.encode(b, new FireLumpsPayload(events));
        assertEquals(events, FireLumpsPayload.CODEC.decode(b).events());
    }

    @Test
    void aChangedBlockTakesItsFireOnly() {
        FireFuel f = new FireFuel();
        int c = FireFuel.PER_BLOCK;
        // cells on the block (0, 63, 0)'s top, in a slab on (1, 64, 0) and on its neighbour (2, 63, 0)'s top
        int on = f.touch(3, 3, 64.0, FireCubes.FIRE), slab = f.touch(c + 2, 1, 64.5, FireCubes.FIRE), beside = f.touch(2 * c + 4, 4, 64.0, FireCubes.FIRE);
        f.fuel[on] = f.fuel[slab] = f.fuel[beside] = 1F;
        long onKey = f.key[on], slabKey = f.key[slab], besideKey = f.key[beside];
        assertEquals(2, f.dropOn(new LongOpenHashSet(new long[] {BlockPos.asLong(0, 63, 0), BlockPos.asLong(1, 64, 0)})));
        assertEquals(-1, f.find(onKey));
        assertEquals(-1, f.find(slabKey));
        assertEquals(0, f.find(besideKey));

        FireCubes q = new FireCubes(16);
        // risen off the block (0, 63, 0)'s top; on the face of a wall (5, 64, 0) a twentieth out; risen off its neighbour
        q.spawn(0.5, 65.2, 0.5, 0F, 1F, 0F, 1F, 64.0, FireCubes.FIRE, 0F, 1F, 0F, 0F);
        q.spawn(4.95, 64.5, 0.5, 0F, 0F, 0F, 1F, 63.0, FireCubes.FIRE, 0F, 1F, 0F, 0F);
        q.spawn(2.5, 65.2, 0.5, 0F, 1F, 0F, 1F, 64.0, FireCubes.FIRE, 0F, 1F, 0F, 0F);
        assertEquals(2, q.killOver(new LongOpenHashSet(new long[] {BlockPos.asLong(0, 63, 0), BlockPos.asLong(5, 64, 0)})));
        assertEquals(1, q.count);
        assertEquals(2.5, q.ax + q.x[0], 1e-4);
    }
}
