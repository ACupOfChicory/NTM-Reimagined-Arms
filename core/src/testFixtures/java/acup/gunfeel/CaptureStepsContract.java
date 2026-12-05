package acup.gunfeel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

// Both loops run the same fake game, worker and two clocks. Clock reads themselves belong to the journal.
public abstract class CaptureStepsContract {
    static final long SEED=0x4b310009L;
    static final class Clock implements CaptureSteps.Time {
        final List<String> log;long gun,system=6_000_000_000L;final long advance;
        Clock(List<String> log,long advance){this.log=log;this.advance=advance;}
        public long nanos(){log.add("gun "+gun);long at=gun;gun+=advance;return at;}
        public long systemNanos(){log.add("system "+system);long at=system;system+=advance;return at;}
        public long uptime(){log.add("uptime");return 123456;}
    }
    static final class Work implements Future<Object> {
        final Pieces owner;final int stage;int polls;
        Work(Pieces owner,int stage){this.owner=owner;this.stage=stage;}
        public boolean isDone(){owner.log.add("done "+stage);return ++polls>owner.waits;}
        public Object get(){owner.event(stage,"get "+stage);return null;}
        public Object get(long timeout,TimeUnit unit){return get();}
        public boolean cancel(boolean interrupt){owner.log.add("cancel "+stage+" "+interrupt);return true;}
        public boolean isCancelled(){return false;}
    }
    static final class Pieces implements CaptureSteps.Pieces {
        final List<String> log;final Clock clock;final int fail,waits,blocks;final boolean rendered,extract;
        int resolves,emits;
        Pieces(List<String> log,Clock clock,int scenario){
            this.log=log;this.clock=clock;fail=scenario%13-1;waits=scenario%3;blocks=1+scenario%5;
            rendered=scenario%7!=0;extract=scenario%11!=0;
        }
        void event(int stage,String name){log.add(name);clock.gun+=11_000;clock.system+=17_000;if(stage==fail){log.add("throws "+stage);throw new IllegalStateException("stage "+stage);}}
        public boolean rendered(){log.add("rendered");return rendered;}
        public void blocks(Object level){event(0,"blocks");}
        public boolean extract(Object level){event(1,"extract");return extract;}
        public Future<?> submit(){log.add("submit");return new Work(this,2);}
        public boolean resolve(){event(3,"resolve");return ++resolves>waits;}
        public Future<?> prepare(){log.add("prepare");return new Work(this,4);}
        public boolean emit(){event(5,"emit");return ++emits>waits;}
        public int blockCount(){log.add("count");return blocks;}
        public void quad(Object level,int index){event(6,"quad "+index);}
        public Future<?> cells(){log.add("cells");return new Work(this,7);}
        public Map<String,long[]> out(){log.add("out");return Map.of("shape",new long[]{42});}
    }
    static final class Host implements CaptureSteps.Host {
        final List<String> log;final Clock clock;final int scenario;boolean present=true;int valid;
        Host(List<String> log,Clock clock,int scenario){this.log=log;this.clock=clock;this.scenario=scenario;}
        public boolean valid(Object level,Object core,Object state){
            log.add("valid "+core+" "+state);valid++;
            return present && (scenario%17!=0 || valid!=3);
        }
        public CaptureSteps.Capture create(Object state,Object core){
            log.add("create "+core);return new CaptureSteps.Capture(state,core,new Pieces(log,clock,scenario));
        }
        CaptureStepsReference.Capture createOld(Object state,Object core){
            log.add("create "+core);return new CaptureStepsReference.Capture(state,core,new Pieces(log,clock,scenario));
        }
        public void lastQuads(CaptureSteps.Pieces pieces){log.add("lastQuads");}
        public void publish(Map<String,long[]> made){log.add("publish "+made.get("shape")[0]);if(scenario%23==0)throw new IllegalStateException("publication");}
    }
    static final class OldHost implements CaptureStepsReference.Host {
        final Host host;OldHost(Host host){this.host=host;}
        public boolean valid(Object level,Object core,Object state){return host.valid(level,core,state);}
        public CaptureStepsReference.Capture create(Object state,Object core){return host.createOld(state,core);}
        public void lastQuads(CaptureSteps.Pieces pieces){host.lastQuads(pieces);}
        public void publish(Map<String,long[]> made){host.publish(made);}
    }
    static Object read(Class<?> type,String name){try{Field f=type.getDeclaredField(name);f.setAccessible(true);return f.get(null);}catch(Exception e){throw new AssertionError(e);}}
    static void set(Class<?> type,String name,Object value){try{Field f=type.getDeclaredField(name);f.setAccessible(true);f.set(null,value);}catch(Exception e){throw new AssertionError(e);}}
    static void reset(boolean old){
        Class<?> type=old?CaptureStepsReference.class:CaptureSteps.class;
        if(old)CaptureStepsReference.forget();else CaptureSteps.forget();
        set(type,"observed",null);set(type,"lastReport",0L);set(type,"captureFramePeak",0L);set(type,"peakFrame","");set(type,"capturesCompleted",0);set(type,"lastSlowest",new long[0]);set(type,"sink",null);
    }
    static List<String> run(boolean old,int scenario,long advance){
        reset(old);List<String> log=new ArrayList<>();Clock clock=new Clock(log,advance);Host host=new Host(log,clock,scenario);OldHost oldHost=new OldHost(host);
        Class<?> type=old?CaptureStepsReference.class:CaptureSteps.class;
        set(type,"time",clock);Object level=new Object();
        if(old)CaptureStepsReference.world(level);else CaptureSteps.world(level);
        if(old){CaptureStepsReference.LAST_SEEN.put("seen","previous");CaptureStepsReference.CAPTURED.put("known","previous");}
        else{CaptureSteps.LAST_SEEN.put("seen","previous");CaptureSteps.CAPTURED.put("known","previous");}
        if(scenario%2==0){
            java.util.function.Consumer<Map<String,long[]>> sink=made->{log.add("sink "+made.get("shape")[0]);if(scenario%29==0)throw new IllegalStateException("sink");};
            set(type,"sink",sink);
        }
        for(String core:List.of("machine","next")){
            if(old){CaptureStepsReference.QUEUED.add(core);CaptureStepsReference.QUEUE.add(new CaptureStepsReference.Candidate(core,"state"));}
            else{CaptureSteps.QUEUED.add(core);CaptureSteps.QUEUE.add(new CaptureSteps.Candidate(core,"state"));}
        }
        for(int frame=0;frame<90;frame++){
            log.add("frame "+frame);
            if(scenario%19==0 && frame==3){level=new Object();if(old)CaptureStepsReference.world(level);else CaptureSteps.world(level);log.add("world changed");}
            if(scenario%5==0 && frame==4){host.present=false;log.add("machine disappeared");}
            if(old)CaptureStepsReference.frame(level,oldHost);else CaptureSteps.frame(level,host);
            Object active=read(type,"active");
            String where=active==null?"none":old?((CaptureStepsReference.Capture)active).where():((CaptureSteps.Capture)active).where();
            boolean publish=active!=null && (old?((CaptureStepsReference.Capture)active).publishNow:((CaptureSteps.Capture)active).publishNow);
            log.add("state "+where+" publishNow="+publish+" count="+read(type,"capturesCompleted")+" captured="+read(type,"CAPTURED")+" seen="+read(type,"LAST_SEEN")+" queued="+read(type,"QUEUED"));
            log.add("slowest "+Arrays.toString((long[])read(type,"lastSlowest")));
            if(active!=null){
                var costs=old?((CaptureStepsReference.Capture)active).slowest:((CaptureSteps.Capture)active).slowest;
                var pieces=old?((CaptureStepsReference.Capture)active).frameLog:((CaptureSteps.Capture)active).frameLog;
                log.add("active slowest "+Arrays.toString(costs)+" pieces "+pieces);
            }
            log.add("peak "+read(type,"captureFramePeak")+" "+read(type,"peakFrame"));
            if(active==null && ((Collection<?>)read(type,"QUEUE")).isEmpty())break;
        }
        reset(old);return log;
    }
    @Test public void oldAndNewFramesHaveTheSameCallsReadsAndPublication(){
        var previous=CaptureSteps.time;
        try{
            Random random=new Random(SEED);
            Set<String> coverage=new HashSet<>();boolean deferred=false,cancelled=false;
            for(int scene=0;scene<2000;scene++){
                long advance=new long[]{1,5000,200000,600000,800000}[random.nextInt(5)];
                var expected=run(true,scene,advance);
                assertEquals(expected,run(false,scene,advance),"capture seed="+SEED+" scene="+scene+" clock step="+advance);
                boolean piece=false;
                for(String event:expected){
                    coverage.add(event);
                    if(event.startsWith("frame "))piece=false;
                    if(event.equals("extract"))assertFalse(piece,"extract starts its own frame");
                    if(event.equals("blocks") || event.equals("extract") || event.equals("resolve") || event.equals("emit") || event.startsWith("quad ") || event.startsWith("get "))piece=true;
                    if(event.contains("publishNow=true"))deferred=true;
                    if(event.startsWith("cancel "))cancelled=true;
                }
            }
            for(int stage=0;stage<8;stage++)assertTrue(coverage.contains("throws "+stage),"exception stage "+stage);
            assertTrue(coverage.contains("world changed"));assertTrue(coverage.contains("machine disappeared"));assertTrue(coverage.contains("sink 42"));assertTrue(coverage.contains("publish 42"));
            assertTrue(deferred,"publication deferred by the 500000 ns threshold");assertTrue(cancelled,"unfinished worker cancelled");
        }finally{CaptureSteps.forget();CaptureSteps.time=previous;CaptureSteps.sink=null;}
    }
}
