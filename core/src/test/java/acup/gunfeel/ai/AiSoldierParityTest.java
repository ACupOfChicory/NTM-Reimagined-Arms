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

    @Test void everyDecisionDirectly() throws Exception {
        String[] methods=("downFor downShield downWhy note sits grenade dodge hit blindFire fallBack breakContact crossing moveFiring moveFiringNear coverFire flank suppress hold kneels shelter fights fought yields search toldAim alert lookOut investigate ordered wayUpStuck offLadderIdle idle sentry combat decide coverCycle").split(" ");
        EnumMap<Why,Long> total=new EnumMap<>(Why.class);
        for(String method:methods){
            EnumMap<Why,Long> seen=new EnumMap<>(Why.class);
            for(int k=0;k<2000;k++)try(var old=new SoldierFixture(true,1+k%5,k);var now=new SoldierFixture(false,1+k%5,k)){
                for(var f:List.of(old,now))directState(f,method,k);
                int yields=AiSoldierBase.sweepYields,shots=AiSoldierBase.suppressShots,holds=AiSoldierBase.suppressHolds;
                SoldierFixture.current=old;Object a=direct(old,method,k);
                int oldYields=AiSoldierBase.sweepYields,oldShots=AiSoldierBase.suppressShots,oldHolds=AiSoldierBase.suppressHolds;
                AiSoldierBase.sweepYields=yields;AiSoldierBase.suppressShots=shots;AiSoldierBase.suppressHolds=holds;
                SoldierFixture.current=now;Object b=direct(now,method,k);
                String at=method+":"+k;
                assertEquals(old.encode(a),now.encode(b),"result "+at);
                journal(old.journal,now.journal,at);assertEquals(old.snapshot(),now.snapshot(),"state "+at);
                assertEquals(oldYields,AiSoldierBase.sweepYields,at);assertEquals(oldShots,AiSoldierBase.suppressShots,at);assertEquals(oldHolds,AiSoldierBase.suppressHolds,at);
                seen.merge(now.s.why,1L,Long::sum);total.merge(now.s.why,1L,Long::sum);
            }
            System.out.println("Прямой метод "+method+": 2000; Why="+seen);
        }
        System.out.println("Прямые методы, Why="+total);
        System.out.println("Не достигнутые Why прямых методов="+Arrays.stream(Why.values()).filter(w->!total.containsKey(w)).toList());
        AiSkill.override=null;
    }

    static void directState(SoldierFixture f,String method,int k){
        f.prepare(k,1+k%199);f.recording=false;
        Random r=new Random(k*31L+method.hashCode());var s=f.s;var b=f.bots.get(0);
        f.scenario=r.nextInt(28);f.populated=r.nextBoolean();f.arrived=r.nextBoolean();f.failed=r.nextInt(8)==0;
        f.lying=r.nextInt(8)==0;f.pinned=r.nextBoolean();f.ground=r.nextBoolean();f.climb=r.nextBoolean();f.water=r.nextInt(8)==0;
        s.mode=AiSoldierBase.Mode.values()[r.nextInt(7)];s.modeSince=f.tick-r.nextInt(200);s.why=Why.IDLE;
        s.spot=r.nextBoolean()?null:new CoverQuery.Spot(acup.gunfeel.PosLong.block(1,4,1),1,r.nextBoolean()?1:2,true,acup.gunfeel.PosLong.block(r.nextBoolean()?1:2,4,1));
        s.nextQuery=f.tick+r.nextInt(41)-20;s.nextSearchPick=f.tick+r.nextInt(21)-10;s.nextBetter=f.tick+r.nextInt(101)-50;
        s.lastCombat=f.tick-r.nextInt(250);s.burstUntil=r.nextBoolean()?0:f.tick+r.nextInt(61)-30;s.hideUntil=f.tick+r.nextInt(61)-30;
        s.lookAgain=f.tick+r.nextInt(61)-30;s.peekSince=f.tick-r.nextInt(100);s.peekThere=r.nextBoolean()?0:f.tick-r.nextInt(100);
        s.suppressing=r.nextBoolean();s.suppressSince=f.tick-r.nextInt(130);s.nextSuppress=f.tick+r.nextInt(21)-10;
        s.nextBack=f.tick+r.nextInt(21)-10;s.nextFlank=f.tick+r.nextInt(21)-10;s.nextTry=f.tick+r.nextInt(21)-10;
        s.throwUntil=f.tick-r.nextInt(80);s.downHeight=r.nextDouble()*2;s.downLying=r.nextBoolean();s.downGrenade=r.nextBoolean()?99:-1;
        s.dodgeFrom=r.nextBoolean()?f.danger.burst():null;s.refugeFrom=r.nextBoolean()?f.danger.burst():new SoldierFixture.Vector(10,4,10);
        s.dodgeCell=r.nextBoolean()?Long.MIN_VALUE:acup.gunfeel.PosLong.block(12,4,12);s.nextRefuge=f.tick+r.nextInt(21)-10;
        s.sentryLast=r.nextBoolean()?f.tick-1:f.tick-5;s.sentryRest=f.tick+r.nextInt(81)-40;s.sentryFrom=f.tick-1;
        s.sentryYaw=r.nextFloat()*10;s.sentryTo=r.nextFloat()*120-60;s.sentryBase=0;b.mob.head=s.sentryYaw;
        s.yieldsAt=f.tick-1;s.stuckX=r.nextBoolean()?Double.NaN:b.mob.x;s.stuckZ=b.mob.z;s.stuckSince=f.tick-r.nextInt(150);
        s.yieldUntil=f.tick+r.nextInt(81)-40;s.yieldCell=acup.gunfeel.PosLong.block(0,4,0);
        s.checkNoise=r.nextBoolean()?f.tick:Long.MIN_VALUE;s.climbWay=r.nextInt(3)-1;
        b.mover.goal=r.nextBoolean()?Long.MIN_VALUE:acup.gunfeel.PosLong.block(1,4,1);
        b.gunner.loaded=new int[]{0,2,12,25,30}[r.nextInt(5)];b.gunner.reload=r.nextBoolean();b.grenades=r.nextInt(4);
        b.confidence.set(r.nextFloat(),f.tick);
        b.memory.contacts().clear();var c=new TargetMemory.Contact(99);c.state=TargetMemory.State.values()[1+r.nextInt(3)];
        c.x=c.lostX=r.nextInt(50)+1;c.y=c.lostY=4;c.z=c.lostZ=r.nextInt(20);c.lostTick=f.tick-r.nextInt(1500);c.parts=r.nextInt(8);c.vx=r.nextBoolean()?0:0.1;c.mateDown=r.nextBoolean()?f.tick-r.nextInt(200):Long.MIN_VALUE;
        c.glimpseX=c.x;c.glimpseZ=c.z;b.memory.contacts().add(c);b.fought=r.nextBoolean()?c:null;
        b.memory.heard(10,4,7,f.tick,r.nextBoolean(),r.nextBoolean());
        if(method.equals("grenade")){f.scenario=2;f.arrived=true;f.lying=false;f.water=false;b.gunner.reload=false;s.mode=AiSoldierBase.Mode.COVER;s.nextTry=0;s.spot=new CoverQuery.Spot(acup.gunfeel.PosLong.block(1,4,1),1,1,true,acup.gunfeel.PosLong.block(1,4,1));}
        if(method.equals("dodge")){f.scenario=k%2==0?17:22;AiGrenadesBase.joined(f.level,f.enemy.body);}
        if(method.equals("flank")){f.scenario=0;f.lying=false;b.confidence.set(0.5F,f.tick);}
        if(method.equals("suppress")||method.equals("lookOut")||method.equals("coverCycle"))s.spot=new CoverQuery.Spot(acup.gunfeel.PosLong.block(1,4,1),1,1,true,acup.gunfeel.PosLong.block(k%2==0?1:2,4,1));
        if(method.equals("blindFire")){f.lying=false;f.pinned=true;b.gunner.reload=false;}
        f.journal.clear();f.recording=true;
    }

    static Object direct(SoldierFixture f,String name,int k){
        var s=f.s;var b=f.bots.get(0);var c=b.memory.contacts().get(0);var n=b.memory.noise();var at=new SoldierFixture.Vector(c.x,c.y,c.z);long cell=acup.gunfeel.PosLong.block(8,4,8),t=f.tick;
        switch(name){
            case "downFor":return s.downFor(f.enemy);case "downShield":return s.downShield(b,t);case "downWhy":return s.downWhy(b,t);
            case "note":s.note(b,t,"direct");break;case "sits":return s instanceof OldSoldier?OldSoldier.sits(c):AiSoldierBase.sits(c);
            case "grenade":return s.grenade(b,f.level,at,t,k%2==0);case "dodge":return s.dodge(b,f.level,t);case "hit":s.hit(b,f.level,n,t);break;
            case "blindFire":return s.blindFire(b,f.level,at,k%2==0,t);case "fallBack":return s.fallBack(b,f.level,f.map,c,at,t);
            case "breakContact":return s.breakContact(b,f.level,c,t);case "crossing":s.crossing(b,cell,1.2,at,t,"direct");break;
            case "moveFiring":s.moveFiring(b,cell,1.2,at,t,"direct",Why.CROSS);break;case "moveFiringNear":s.moveFiring(b,cell,1.2,k%2==0?at:null,t,"direct",Why.CROSS,0.3);break;
            case "coverFire":s.coverFire(b,at,t,k%2==0);break;case "flank":return s.flank(b,f.level,c,t);case "suppress":s.suppress(b,c,t,k%2==0?at:null);break;
            case "hold":s.hold(b,f.level,c,t);break;case "kneels":return s.kneels(b,f.level,at);case "shelter":s.shelter(b,k%2==0?cell:Long.MIN_VALUE,k%3==0?null:c,t);break;
            case "fights":return s instanceof OldSoldier?OldSoldier.fights(b,c.id,b.brain):AiSoldierBase.fights(b,c.id,b.brain);
            case "fought":return s.fought(b,f.level,t);case "yields":return s.yields(b,f.level,cell,t);case "search":s.search(b,f.level,c,t);break;
            case "toldAim":return s.toldAim(b,f.level,c,t);case "alert":s.alert(b,f.level,n,t);break;case "lookOut":s.lookOut(b,t);break;
            case "investigate":s.investigate(b,f.level,n,at,t);break;case "ordered":return s.ordered(b,f.level,t);case "wayUpStuck":return s.wayUpStuck();
            case "offLadderIdle":return s.offLadderIdle(b,t);case "idle":s.idle(b,t);break;case "sentry":return s.sentry(b,t);
            case "combat":s.combat(b,f.level,c,t);break;case "decide":s.decide(b,t);break;case "coverCycle":s.coverCycle(b,c,t);break;
            default:throw new AssertionError(name);
        }
        return null;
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
