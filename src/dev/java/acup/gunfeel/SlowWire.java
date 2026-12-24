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
 * channel, so both ways; its state is that channel's thread's. Next to the game's own handler (put): nearer the wire
 * a packet is bytes, in a game's own server too.
 */
final class SlowWire extends ChannelDuplexHandler {
    private static final long MS = 1_000_000L;

    /** there and back, ms; each way's swing, ms: plus or minus, another every tenth of a second */
    volatile int ping, swing;
    volatile boolean halts;
    /** the poses the client sent */
    volatile int poses;

    /** what the client makes of each hit it reports: false ones; null: nothing */
    volatile java.util.function.Function<HitReport.Claim, java.util.List<HitReport.Claim>> lie;
    /** the hit reports counted: of bullets from this id on */
    volatile int from = Integer.MAX_VALUE;
    /** hits sent, hits that got to the server */
    volatile int hitsSent, hitsCame;
    /** when each bullet was fired (the server's thread), ns; how long after the server had word of its hit or its end, ms */
    final java.util.Map<Integer, Long> fired = new java.util.concurrent.ConcurrentHashMap<>();
    final java.util.Map<Integer, Integer> answered = new java.util.concurrent.ConcurrentHashMap<>();

    static void put(io.netty.channel.ChannelPipeline line, SlowWire wire) {
        line.addBefore("packet_handler", "honest_stand_wire", wire);
    }

    /** a bullet's word, ns: its client sent it, the server got it */
    record Word(long sent, long came) {
    }

    private final java.util.Map<Integer, Long> sent = new java.util.concurrent.ConcurrentHashMap<>();
    final java.util.Map<Integer, Word> words = new java.util.concurrent.ConcurrentHashMap<>();

    // it hit, or its way is over
    private static boolean word(HitReport.Entry e) {
        return !e.claims().isEmpty() || e.tested() == Float.POSITIVE_INFINITY;
    }

    void count() {
        from = Integer.MAX_VALUE;
        hitsSent = hitsCame = 0;
        fired.clear();
        answered.clear();
        sent.clear();
        words.clear();
    }

    // the client's own packet, or the false one it is made into
    private Object said(Object packet) {
        if (!(packet instanceof ServerboundCustomPayloadPacket p) || !(p.payload() instanceof HitReportPayload r)) return packet;
        for (var e : r.entries()) if (e.bullet() >= from) {
            hitsSent += e.claims().size();
            if (word(e)) sent.putIfAbsent(e.bullet(), System.nanoTime());
        }
        var l = lie;
        return l == null ? packet : new ServerboundCustomPayloadPacket(new HitReportPayload(r.entries().stream()
                .map(e -> new HitReport.Entry(e.bullet(), e.tested(), e.claims().stream().flatMap(c -> l.apply(c).stream()).toList())).toList()));
    }

    private void came(Object packet) {
        if (!(packet instanceof ServerboundCustomPayloadPacket p) || !(p.payload() instanceof HitReportPayload r)) return;
        for (var e : r.entries()) {
            Long at = fired.get(e.bullet());
            if (e.bullet() < from || at == null) continue;
            hitsCame += e.claims().size();
            if (!word(e)) continue;
            long now = System.nanoTime();
            answered.putIfAbsent(e.bullet(), (int) ((now - at) / MS));
            words.putIfAbsent(e.bullet(), new Word(sent.getOrDefault(e.bullet(), now), now));
        }
    }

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
        Object said = said(packet);
        out.put(ctx, () -> {
            came(said);
            ctx.writeAndFlush(said, promise);
        });
    }
}
