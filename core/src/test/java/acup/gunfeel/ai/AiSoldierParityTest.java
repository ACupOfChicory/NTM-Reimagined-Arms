package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import acup.gunfeel.ai.AiThoughtsBase.Why;

class AiSoldierParityTest {
    static final EnumMap<Why,Long> reasons=new EnumMap<>(Why.class);
    static final EnumMap<AiSoldierBase.Mode,Long> modes=new EnumMap<>(AiSoldierBase.Mode.class);
    static final Map<String,Long> coverage=new TreeMap<>();
    static void journal(List<String> a,List<String> b,String at){
        for(int i=0;i<Math.max(a.size(),b.size());i++){
            String x=i<a.size()?a.get(i):"<end>",y=i<b.size()?b.get(i):"<end>";
            assertEquals(x,y,at+" call "+i+" before="+a.subList(Math.max(0,i-3),Math.min(i,a.size())));
        }
    }

    @Test void twoThousandHistories() throws Exception {
        int histories=Integer.getInteger("soldier.histories",2000);
        for(int h=0;h<histories;h++)try(var old=new SoldierFixture(true,1+h%5,h);var now=new SoldierFixture(false,1+h%5,h)){
            for(int t=0;t<200;t++){
                old.prepare(h,t);now.prepare(h,t);
                for(var f:List.of(old,now)){
                    SoldierFixture.current=f;
                    if(t%47==0)f.s.sleep(f.bots.get(0),f.tick);else f.s.tick(f.bots.get(0),f.tick);
                }
                String at=h+":"+t;
                journal(old.journal,now.journal,at);
                assertEquals(old.snapshot(),now.snapshot(),"state "+at);
                reasons.merge(now.s.why,1L,Long::sum);modes.merge(now.s.mode,1L,Long::sum);
            }
            now.coverage.forEach((k,v)->coverage.merge(k,v,Long::sum));
            if((h+1)%250==0)System.out.println("Проверено историй: "+(h+1));
        }
        for(int k=0;k<128;k++)try(var old=new SoldierFixture(true,1+k%5,k);var now=new SoldierFixture(false,1+k%5,k)){
            for(var f:List.of(old,now)){
                f.prepare(3,50);f.scenario=24;f.populated=true;f.arrived=(k&1)!=0;f.lying=false;f.fresh=false;f.pinned=(k&2)!=0;
                f.s.lastCombat=f.tick;f.s.answerUntil=0;f.s.nextExposedCheck=f.tick+100;f.s.nextBetter=f.tick+100;
                f.s.mode=AiSoldierBase.Mode.values()[k%7];f.s.peekSince=f.tick-90;f.s.burstUntil=f.tick-2;
                f.s.spot=new CoverQuery.Spot(acup.gunfeel.PosLong.block(1,4,1),1,2,true,acup.gunfeel.PosLong.block((k&4)!=0?1:2,4,1));
                var b=f.bots.get(0);b.gunner.reload=(k&8)!=0;b.gunner.loaded=(k&16)!=0?0:(k&32)!=0?2:25;
                var c=b.memory.contacts().get(0);c.state=TargetMemory.State.VISIBLE;
                SoldierFixture.current=f;
                if(f.s instanceof OldSoldier os)os.combat(b,f.level,c,f.tick);else f.s.combat(b,f.level,c,f.tick);
            }
            journal(old.journal,now.journal,"combat "+k);assertEquals(old.snapshot(),now.snapshot(),"combat state "+k);
            reasons.merge(now.s.why,1L,Long::sum);modes.merge(now.s.mode,1L,Long::sum);
            now.coverage.forEach((a,b)->coverage.merge(a,b,Long::sum));
        }
        System.out.println("Солдат: "+histories+" историй × 200 тиков; Why="+reasons+"; режимы="+modes);
        System.out.println("Нулевые Why="+Arrays.stream(Why.values()).filter(w->!reasons.containsKey(w)).toList());
        System.out.println("Нулевые режимы="+Arrays.stream(AiSoldierBase.Mode.values()).filter(w->!modes.containsKey(w)).toList());
        System.out.println("Ветки combat/decide/coverCycle="+coverage);
        for(String method:List.of("combat","decide","coverCycle"))System.out.println("Нулевые Why "+method+"="+Arrays.stream(Why.values()).filter(w->coverage.keySet().stream().noneMatch(k->k.startsWith(method+":"+w+":"))).toList());
        AiSkill.override=null;
    }

    @Test void bodyAllCombinations() throws Exception {
        int combinations=0,asked=0;
        for(int mask=0;mask<16;mask++)for(byte stance=-1;stance<=2;stance++)try(var old=new SoldierFixture(true,1,5);var now=new SoldierFixture(false,1,5)){
            boolean box=(mask&15)==0&&stance==Stance.CROUCH;
            for(var f:List.of(old,now)){
                f.prepare(0,1);f.lying=(mask&1)!=0;f.s.crouch=(mask&2)!=0;f.stooping=(mask&4)!=0;f.dash=(byte)((mask&8)!=0?AiPoseBase.SLIDE:0);f.bots.get(0).mob.stance=stance;
                SoldierFixture.current=f;f.s.body(f.bots.get(0),f.tick);
                assertEquals(box?1:0,f.journal.stream().filter(x->x.startsWith("stanceBox")).count(),"box "+mask+":"+stance);
                assertEquals(box?1:0,f.journal.stream().filter(x->x.startsWith("world.free")).count(),"free "+mask+":"+stance);
            }
            assertEquals(old.journal,now.journal,"body journal "+mask+":"+stance);
            assertEquals(old.snapshot(),now.snapshot(),"body state "+mask+":"+stance);
            combinations++;if(box)asked++;
        }
        System.out.println("body: "+combinations+" комбинации; stanceBox/free по одному в "+asked+" комбинации");
    }

    @Test void ladderSelectionOrder() throws Exception {
        for(int k=0;k<8;k++)try(var old=new SoldierFixture(true,5,7);var now=new SoldierFixture(false,5,7)){
            boolean a=false,b=false;
            for(var f:List.of(old,now)){
                f.prepare(0,1);f.scenario=(k&4)==0?0:27;f.climb=false;
                for(int i=0;i<5;i++){f.bots.get(i).mob.climbing=(k&1)!=0&&i>1;f.bots.get(i).mob.alive=i!=2;}
                f.bots.get(0).mob.climbing=(k&2)!=0;
                SoldierFixture.current=f;boolean result=f.s.byLadder(f.bots.get(0));if(f==old)a=result;else b=result;
            }
            assertEquals(a,b);assertEquals((k&2)!=0||((k&1)!=0&&(k&4)==0),b);
            journal(old.journal,now.journal,"ladder "+k);
        }
        System.out.println("byLadder: 8 вариантов, отбор всех кандидатов перед AiTeams.own");
    }
}
