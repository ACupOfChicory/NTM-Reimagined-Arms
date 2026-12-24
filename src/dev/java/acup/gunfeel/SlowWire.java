package acup.gunfeel;

import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPromise;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;

/**
 * A slow connection between the client and its own server: each packet waits half the ping, more or less by the swing,
 * and none passes for half a second every five when it halts. In their order, as TCP keeps them. On the client's
 * channel, so both ways; its state is that channel's thread's.
 */
final class SlowWire extends ChannelDuplexHandler {
    private static final long MS = 1_000_000L;

    /** there and back, ms; each way's swing, ms: plus or minus, another every tenth of a second */
    volatile int ping, swing;
    volatile boolean halts;
    /** the poses the client sent */
    volatile int poses;

    private record Late(long due, Runnable pass) {
    }

    private final class Way {
        final int number;
        final ArrayDeque<Late> queue = new ArrayDeque<>();
        long last = Long.MIN_VALUE;
        boolean waits;

        Way(int number) {
            this.number = number;
        }

        void put(ChannelHandlerContext ctx, Runnable pass) {
            long now = System.nanoTime();
            if (queue.isEmpty() && ping == 0 && swing == 0 && !halts) {
                pass.run();
                return;
            }
            long due = now + Math.max(0, (long) ((ping / 2.0 + swing * noise(now / (100 * MS))) * MS));
            long inFive = Math.floorMod(due, 5000 * MS);
            if (halts && inFive < 500 * MS) due += 500 * MS - inFive;
            if (!queue.isEmpty()) due = Math.max(due, last);
            last = due;
            queue.add(new Late(due, pass));
            if (!waits) await(ctx, now);
        }

        private void await(ChannelHandlerContext ctx, long now) {
            waits = true;
            ctx.executor().schedule(() -> pass(ctx), Math.max(0, queue.peek().due - now), TimeUnit.NANOSECONDS);
        }

        private void pass(ChannelHandlerContext ctx) {
            waits = false;
            while (!queue.isEmpty() && queue.peek().due <= System.nanoTime()) queue.poll().pass.run();
            if (!queue.isEmpty() && !waits) await(ctx, System.nanoTime());
        }

        // -1 to 1, the same for one tenth of a second
        private double noise(long slot) {
            return new java.util.SplittableRandom(slot * 31 + number).nextDouble() * 2 - 1;
        }
    }

    private final Way in = new Way(1), out = new Way(2);

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object packet) {
        in.put(ctx, () -> ctx.fireChannelRead(packet));
    }

    @Override
    public void write(ChannelHandlerContext ctx, Object packet, ChannelPromise promise) {
        if (packet instanceof ServerboundCustomPayloadPacket p && p.payload() instanceof ModelPosePayload) poses++;
        // its flush has gone by before it
        out.put(ctx, () -> ctx.writeAndFlush(packet, promise));
    }
}
