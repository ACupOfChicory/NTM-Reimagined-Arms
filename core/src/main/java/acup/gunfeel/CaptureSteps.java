package acup.gunfeel;

import java.util.*;
import java.util.concurrent.Future;

// The machine capture queue and its frame budget. The version supplies only the pieces that touch the game.
class CaptureSteps {
    static final Map<Object,Object> CAPTURED=new HashMap<>();
    static final Map<Object,Object> LAST_SEEN=new HashMap<>();
    record Candidate(Object pos,Object state) {}
    static final ArrayDeque<Candidate> QUEUE=new ArrayDeque<>();
    static final Set<Object> QUEUED=new HashSet<>();
    private static Object observed;
    private static Capture active;
    static long captureFramePeak;
    // the pieces the longest frame ran (stage and milliseconds): what is left of its time is around them
    static volatile String peakFrame="";
    static int capturesCompleted;
    // takes what is captured instead of the game's own table (ShapesStand: neither kept there nor written)
    static java.util.function.@org.jspecify.annotations.Nullable Consumer<Map<String,long[]>> sink;
    // the last machine's longest piece of each stage (nanoseconds, Capture.STAGES) and of its blocks' faces
    // (ShapesStand's report: written out there, not in the frame)
    static volatile long[] lastSlowest=new long[0];
    private static long lastReport;

    interface Time {
        long nanos();
        long systemNanos();
        long uptime();
    }
    private static final class RealTime implements Time {
        public long nanos(){return GunClock.nanos();}
        public long systemNanos(){return System.nanoTime();}
        public long uptime(){return java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime();}
    }
    static Time time=new RealTime();
    interface Host {
        boolean valid(Object level,Object core,Object state);
        Capture create(Object state,Object core);
        void lastQuads(Pieces pieces);
        void publish(Map<String,long[]> made);
    }
    interface Pieces {
        boolean rendered();
        void blocks(Object level) throws Exception;
        boolean extract(Object level) throws Exception;
        Future<?> submit();
        boolean resolve() throws Exception;
        Future<?> prepare();
        boolean emit() throws Exception;
        int blockCount();
        void quad(Object level,int index) throws Exception;
        Future<?> cells();
        Map<String,long[]> out();
    }

    static String describe(long[] slowest) {
        StringBuilder b=new StringBuilder();
        for(int i=0;i<slowest.length;i++)if(slowest[i]>0)b.append(b.length()==0?"":", ").append(Capture.STAGES[i]).append(' ')
                .append(String.format(java.util.Locale.ROOT,"%.2f",slowest[i]/1e6));
        return b.toString();
    }
    public static void forget() {
        CAPTURED.clear();LAST_SEEN.clear();QUEUE.clear();QUEUED.clear();if(active!=null)active.cancel();active=null;
    }
    static void world(Object level) {
        if(observed!=level){forget();observed=level;}
    }
    static void frame(Object level,Host host) {
        long start=time.systemNanos(),deadline=time.nanos()+1_250_000L;
        Capture ran=null;
        try {
            if(active==null) {
                Candidate next=QUEUE.pollFirst();if(next==null)return;
                // a core with no block entity (the vending machine) has no renderer: its blocks' models alone
                if(!host.valid(level,next.pos(),next.state())){QUEUED.remove(next.pos());return;}
                active=host.create(next.state(),next.pos());
            }
            if(!host.valid(level,active.core,active.state)){QUEUED.remove(active.core);active.cancel();active=null;return;}
            ran=active;
            if(!active.step(level,deadline))return;
            // published in a frame of its own when this one is spent
            if(!active.publishNow && time.nanos()>deadline-500_000L){active.publishNow=true;return;}
            lastSlowest=active.slowest.clone();host.lastQuads(active.pieces);
            var made=active.pieces.out();
            // Publication is whole, and only while the machine remains in its captured state.
            if(host.valid(level,active.core,active.state) && sink!=null) {
                sink.accept(made);
                CAPTURED.put(active.core,active.state);capturesCompleted++;
            } else if(host.valid(level,active.core,active.state)) {
                // into the table on the worker: putShapes and the file copy the whole table
                host.publish(made);
                CAPTURED.put(active.core,active.state);capturesCompleted++;
            }
            QUEUED.remove(active.core);active=null;
        } catch(Throwable e) {
            ModLog.LOGGER.warn("Could not capture incremental bullet shapes",e);
            if(active!=null){QUEUED.remove(active.core);active.cancel();active=null;}
        } finally {
            long cost=time.systemNanos()-start;
            if(cost>captureFramePeak){captureFramePeak=cost;peakFrame=(ran==null?"":ran.frameLog.toString())+String.format(java.util.Locale.ROOT,"; на %.3f с от запуска JVM",time.uptime()/1e3);}
            if(time.systemNanos()-lastReport>5_000_000_000L && (capturesCompleted>0 || active!=null)) {
                ModLog.LOGGER.info("Bullet shape capture: completed={}, queued={}, active={}, peak render work={} ms",
                        capturesCompleted,QUEUE.size(),active==null?"no":active.where(),captureFramePeak/1e6);
                lastReport=time.systemNanos();
            }
        }
    }

    // One machine taken a little each frame, no frame given more than its budget: on the game's thread only what needs
    // the world or the game's textures, a piece at a time (its blocks; its renderer's state; the textures it draws with,
    // one a piece; the parts posing a shared model, one a piece; its blocks' model faces, one block a piece); on the
    // worker the renderer's submit, its texture files and the rest of its parts, then the triangles, cells and faces. A piece of a
    // stage starts only when the longest one of that stage so far still fits before the deadline (the first piece of a
    // frame always), and the renderer's state starts a frame.
    static final class Capture {
        private static final int BLOCKS=0,EXTRACT=1,SUBMIT=2,RESOLVE=3,PREPARE=4,EMIT=5,QUADS=6,WORK=7,DONE=8;
        static final String[] STAGES={"blocks","extract","submit","resolve","prepare","emit","quads","work"};
        final Object core,state;
        final Pieces pieces;
        private int stage=BLOCKS,quadsOf;
        private Future<?> work;
        final long[] slowest=new long[DONE];
        boolean publishNow;
        final StringBuilder frameLog=new StringBuilder();
        Capture(Object state,Object core,Pieces pieces) {
            this.core=core;this.state=state;this.pieces=pieces;
        }
        // works on until `deadline` (GunClock); true: done, `out` holds its cells
        boolean step(Object level,long deadline) throws Exception {
            boolean first=true;
            frameLog.setLength(0);
            while(stage!=DONE) {
                long t0=time.nanos();
                // a stage not met yet in this machine has no known cost: it starts a frame of its own
                if(!first && (slowest[stage]==0 || t0+slowest[stage]>deadline || stage==EXTRACT))return false;
                first=false;
                int was=stage;
                try{if(!piece(level,deadline))return false;}
                finally{
                    long t=time.nanos()-t0;if(t>slowest[was])slowest[was]=t;
                    frameLog.append(frameLog.length()==0?"":", ").append(STAGES[was]).append(' ').append(t/10_000/100.0);
                }
            }
            return true;
        }
        // one piece of the stage; false: no more this frame
        private boolean piece(Object level,long deadline) throws Exception {
            switch(stage) {
                case BLOCKS -> {
                    pieces.blocks(level);
                    stage=pieces.rendered()?EXTRACT:QUADS;
                }
                case EXTRACT -> {
                    if(!pieces.extract(level))stage=QUADS;
                    else{work=pieces.submit();stage=SUBMIT;}
                    // the renderer's state took its share
                    return false;
                }
                case SUBMIT -> {
                    if(!work.isDone())return false;
                    work.get();work=null;stage=RESOLVE;
                }
                case RESOLVE -> {
                    if(pieces.resolve()){work=pieces.prepare();stage=PREPARE;}
                }
                case PREPARE -> {
                    if(!work.isDone())return false;
                    work.get();work=null;stage=EMIT;
                }
                case EMIT -> {
                    // the parts that pose a shared model, one a piece; the triangles are taken up on the worker (cells)
                    if(!pieces.emit())break;
                    stage=QUADS;
                }
                case QUADS -> {
                    // a block's model faces, one block a piece; their triangles are made on the worker (cells)
                    if(quadsOf<pieces.blockCount()) {
                        pieces.quad(level,quadsOf++);
                        break;
                    }
                    work=pieces.cells();stage=WORK;
                }
                case WORK -> {
                    if(!work.isDone())return false;
                    work.get();work=null;stage=DONE;
                }
                default -> throw new IllegalStateException("stage "+stage);
            }
            return true;
        }
        // the stage it is at, for the log
        String where() {
            return stage==DONE?"done":STAGES[stage]+(stage==QUADS?" "+quadsOf+"/"+pieces.blockCount():"")+(work!=null?" (worker)":"");
        }
        // the machine left unfinished
        void cancel() {
            if(work!=null)work.cancel(false);
        }
    }
}
