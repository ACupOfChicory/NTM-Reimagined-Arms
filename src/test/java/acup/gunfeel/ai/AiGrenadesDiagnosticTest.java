package acup.gunfeel.ai;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

class AiGrenadesDiagnosticTest {
    @Test void mismatchLineHasExactNumbersAndContextWithoutAWorld() {
        List<String> lines = new ArrayList<>();
        AiGrenadesAlike alike = new AiGrenadesAlike(lines::add);
        alike.share(0, -0.0);
        assertEquals(List.of("[grenades alike] differ: Input.SHARE level=none tick=none mob=none grenades=[] "
                + "new=-0x0.0p0/raw=8000000000000000 old=0x0.0p0/raw=0 ==false far=0x0.0p0/raw=0"), lines);
        assertEquals(1, alike.differ);
        assertEquals(1, alike.covered[AiGrenadesAlike.Input.SHARE.ordinal()]);
    }

    @Test void loggingStopsAtFiftyButCountingContinuesAcrossInputs() {
        List<String> lines = new ArrayList<>();
        AiGrenadesAlike alike = new AiGrenadesAlike(lines::add);
        alike.share(0, 0);
        assertTrue(lines.isEmpty());
        for (int i = 0; i < 49; i++) alike.share(0, -0.0);
        alike.planned(null, new AiGrenadesOld.Throw(0, 0, Vec3.ZERO, 1));
        alike.close();
        for (int i = 0; i < 7; i++) alike.share(0, -0.0);
        assertEquals(50, lines.size());
        assertTrue(lines.get(49).startsWith("[grenades alike] differ: Input.PLAN "));
        assertEquals(57, alike.differ);
        assertEquals(57, alike.covered[AiGrenadesAlike.Input.SHARE.ordinal()]);
        assertEquals(1, alike.covered[AiGrenadesAlike.Input.PLAN.ordinal()]);
        assertTrue(alike.info().endsWith("answers, 57 differ"));
    }

    @Test void vectorTokensShowIdentityEvenWhenCoordinatesMatch() {
        Vec3 a = new Vec3(-0.0, 1, 2), b = new Vec3(-0.0, 1, 2);
        String line = AiGrenadesAlike.answers(a, b);
        assertTrue(line.contains("new=Vec3@" + System.identityHashCode(a)));
        assertTrue(line.contains("old=Vec3@" + System.identityHashCode(b)));
        assertTrue(line.contains("-0x0.0p0/raw=8000000000000000"));
        assertTrue(line.endsWith("==false"));
        assertTrue(AiGrenadesAlike.answers(a, a).endsWith("==true"));
        assertTrue(AiGrenadesAlike.answers(List.of(a), List.of(b)).endsWith("[0]==false"));
        assertTrue(AiGrenadesAlike.answers(new AiGrenades.Danger(a, 12, true),
                new AiGrenadesOld.Danger(b, 12, true)).endsWith("burst==false"));
        assertNotEquals(AiGrenadesAlike.value(Double.longBitsToDouble(0x7ff8000000000001L)),
                AiGrenadesAlike.value(Double.longBitsToDouble(0x7ff8000000000002L)));
    }

    @Test void journalsShowBothListsAndFirstChangedOrMissingLine() {
        String changed = AiGrenadesAlike.journals(List.of("KNOW 1 2", "OTHER 1"), List.of("KNOW 1 2", "OTHER 3"));
        assertTrue(changed.startsWith("new=[KNOW 1 2, OTHER 1] old=[KNOW 1 2, OTHER 3]"));
        assertTrue(changed.endsWith("first=1 newLine=OTHER 1 oldLine=OTHER 3"));
        assertTrue(AiGrenadesAlike.journals(List.of("NOTE x"), List.of())
                .endsWith("first=0 newLine=NOTE x oldLine=<end>"));
        assertTrue(AiGrenadesAlike.journals(List.of(), List.of("NOTE x"))
                .endsWith("first=0 newLine=<end> oldLine=NOTE x"));
    }
}
