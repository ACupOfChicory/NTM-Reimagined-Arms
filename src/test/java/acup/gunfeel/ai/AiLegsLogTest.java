package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import org.junit.jupiter.api.Test;

/** The AI check's legs' record (AiLegsLogBase, in src/checks: the jar has no checks), out of TerrainMapContract as it was. */
class AiLegsLogTest {
    static final int SCENES = 2000;

    @Test public void legsLogKeepsFormattingAndLazyOpen() throws ReflectiveOperationException {
        String property=System.getProperty(AiLegsLogBase.PROPERTY);
        try {
            System.clearProperty(AiLegsLogBase.PROPERTY);
            var disabled=new AiLegsLogBase();assertFalse(disabled.open());
            System.setProperty(AiLegsLogBase.PROPERTY,"этот-файл-не-должен-создаваться");
            assertFalse(disabled.open()); // После первого открытия свойство больше не читается.
        } finally {
            if(property==null)System.clearProperty(AiLegsLogBase.PROPERTY);else System.setProperty(AiLegsLogBase.PROPERTY,property);
        }
        var log=new AiLegsLogBase();var text=new java.io.StringWriter();
        var out=AiLegsLogBase.class.getDeclaredField("out");out.setAccessible(true);out.set(log,new java.io.PrintWriter(text));
        var expected=new StringBuilder();Random r=new Random(0x4d310006L);int fight=0;
        for(int i=0;i<SCENES;i++) {
            if(i%37==0){log.begin();fight++;}
            long tick=r.nextLong(),leanTick=r.nextLong(),actionTick=r.nextLong();int id=r.nextInt(),ticks=r.nextInt(300);
            double x=r.nextDouble()*1e5-5e4,z=r.nextDouble()*1e5-5e4,spot=r.nextDouble()*300-1;float yaw=r.nextFloat()*720-360;
            byte stance=(byte)(i%3),lean=(byte)(i%3-1),prev=(byte)(i%5-2),arms=(byte)(i%4),action=(byte)(i%7);
            String mode="mode"+i,why="why"+i,stage="stage"+i;
            // Дословная строка printf из AiLegsLog c6ab042.
            expected.append(String.format(Locale.ROOT,"%d\t%d\t%d\t%.4f\t%.4f\t%.2f\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%d\t%s\t%.2f\t%s\t%s%n",
                    fight,tick,id,x,z,yaw,stance,lean,prev,leanTick,arms,action,actionTick,ticks,mode,spot,why,stage));
            log.row(tick,id,x,z,yaw,stance,lean,prev,leanTick,arms,action,actionTick,ticks,mode,spot,why,stage);
        }
        log.flush();assertEquals(expected.toString(),text.toString());
    }
}
