package acup.gunfeel;

import java.util.*;

// The frame loop and state machine from 18dedc9. World operations alone are contract Pieces.
final class CaptureStepsReference {
    static final Map<Object,Object> CAPTURED=new HashMap<>(),LAST_SEEN=new HashMap<>();
    record Candidate(Object pos,Object state) {}
    static final ArrayDeque<Candidate> QUEUE=new ArrayDeque<>();
    static final Set<Object> QUEUED=new HashSet<>();
    private static Object observed;
    private static Capture active;
    static long captureFramePeak;
    static String peakFrame="";
    static int capturesCompleted;
    static java.util.function.Consumer<Map<String,long[]>> sink;
    static long[] lastSlowest=new long[0];
    private static long lastReport;
    static CaptureSteps.Time time;
    interface Host {
        boolean valid(Object level,Object core,Object state);
        Capture create(Object state,Object core);
        void lastQuads(CaptureSteps.Pieces pieces);
        void publish(Map<String,long[]> made);
    }
    static void forget(){CAPTURED.clear();LAST_SEEN.clear();QUEUE.clear();QUEUED.clear();if(active!=null)active.cancel();active=null;}
    static void world(Object level){if(observed!=level){forget();observed=level;}}
    static void frame(Object level,Host host){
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
            // Публикация только целиком и только если машина всё ещё в захваченном состоянии.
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
            MeshShapesReference.LOG.warn("Could not capture incremental bullet shapes",e);
            if(active!=null){QUEUED.remove(active.core);active.cancel();active=null;}
        } finally {
            long cost=time.systemNanos()-start;
            if(cost>captureFramePeak){captureFramePeak=cost;peakFrame=(ran==null?"":ran.frameLog.toString())+String.format(java.util.Locale.ROOT,"; на %.3f с от запуска JVM",time.uptime()/1e3);}
            if(time.systemNanos()-lastReport>5_000_000_000L && (capturesCompleted>0 || active!=null)) {
                MeshShapesReference.LOG.info("Bullet shape capture: completed={}, queued={}, active={}, peak render work={} ms",
                        capturesCompleted,QUEUE.size(),active==null?"no":active.where(),captureFramePeak/1e6);
                lastReport=time.systemNanos();
            }
        }
    }
    static final class Capture {
        private static final int BLOCKS=0,EXTRACT=1,SUBMIT=2,RESOLVE=3,PREPARE=4,EMIT=5,QUADS=6,WORK=7,DONE=8;
        static final String[] STAGES={"blocks","extract","submit","resolve","prepare","emit","quads","work"};
        final Object core,state;
        final CaptureSteps.Pieces pieces;
        private int stage=BLOCKS,quadsOf;
        private java.util.concurrent.Future<?> work;
        final long[] slowest=new long[DONE];
        boolean publishNow;
        final StringBuilder frameLog=new StringBuilder();
        Capture(Object state,Object core,CaptureSteps.Pieces pieces){this.state=state;this.core=core;this.pieces=pieces;}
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
                    boolean staged=pieces.extract(level);
                    if(!staged)stage=QUADS;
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
